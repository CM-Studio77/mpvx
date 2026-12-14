package com.cmstudio.player;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import com.sigpwned.chardet4j.Chardet;
import com.sigpwned.chardet4j.io.DecodedInputStreamReader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class SubtitleConverter {

    // Fixed: bounded daemon pool + explicit connect/read/write/call timeouts to avoid hangs and thread leaks.
    private static final ExecutorService EXECUTOR =
            Executors.newFixedThreadPool(4, r -> {
                Thread t = new Thread(r, "subtitle-converter");
                t.setDaemon(true);
                return t;
            });

    private volatile OkHttpClient okHttpClient;

    public List<Uri> convertSubtitles(Context context, List<Uri> uris) {
        if (uris == null || uris.isEmpty()) {
            return Collections.emptyList();
        }
        CountDownLatch countDownLatch = new CountDownLatch(uris.size());
        Uri[] results = new Uri[uris.size()];

        for (int i = 0; i < uris.size(); i++) {
            convertSubtitle(context, countDownLatch, results, i, uris.get(i));
        }

        try {
            // Fixed: bounded timeout so callers cannot deadlock if an external fetch stalls.
            if (!countDownLatch.await(15, TimeUnit.SECONDS)) {
                Log.w(Utils.TAG, "SubtitleConverter: timed out waiting for subtitle conversion");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            Log.w(Utils.TAG, "SubtitleConverter: interrupted", e);
        }

        for (int i = 0; i < results.length; i++) {
            if (results[i] == null) {
                results[i] = uris.get(i);
            }
        }

        return Arrays.asList(results);
    }

    private void convertSubtitle(Context context, CountDownLatch countDownLatch,
                                 Uri[] results, int positionOnResults, Uri sourceUri) {
        if (sourceUri == null) {
            results[positionOnResults] = null;
            countDownLatch.countDown();
            return;
        }
        String scheme = sourceUri.getScheme();
        if (scheme != null && (scheme.equals("http") || scheme.equals("https"))) {
            // picture subtitles aren't text; mpv, which shows them, reads the link itself
            if (context != null && PictureSubtitles.isPictureName(PictureSubtitles.name(context, sourceUri))) {
                results[positionOnResults] = sourceUri;
                countDownLatch.countDown();
                return;
            }
            convertSubtitleFromHttp(context, countDownLatch, results, positionOnResults, sourceUri);
            return;
        }

        // scoped storage can block a file:// path from another app; copy via the resolver
        if ("file".equals(scheme) && !canReadDirectly(sourceUri)) {
            // Fixed: run the ContentResolver copy off the calling thread via EXECUTOR with try/finally countdown.
            try {
                EXECUTOR.execute(() -> {
                    Uri resolved = sourceUri;
                    try {
                        if (context != null) {
                            final Uri copied = copyIntoCache(context, sourceUri);
                            if (copied != null) {
                                resolved = copied;
                            }
                        }
                    } catch (Throwable t) {
                        Log.w(Utils.TAG, "SubtitleConverter file copy error", t);
                    } finally {
                        results[positionOnResults] = resolved;
                        countDownLatch.countDown();
                    }
                });
            } catch (Throwable rejected) {
                results[positionOnResults] = sourceUri;
                countDownLatch.countDown();
            }
            return;
        }

        results[positionOnResults] = sourceUri;
        countDownLatch.countDown();
    }

    private static boolean canReadDirectly(final Uri uri) {
        final String path = uri.getPath();
        if (path == null) {
            return false;
        }
        try {
            return new File(path).canRead();
        } catch (Exception e) {
            return false;
        }
    }

    // copied under the file's own name, which the picker shows
    private Uri copyIntoCache(final Context context, final Uri sourceUri) {
        final String path = sourceUri.getPath();
        return SubtitleFiles.copy(context, sourceUri,
                path == null ? null : new File(path).getName());
    }

    private void convertSubtitleFromHttp(Context context, CountDownLatch countDownLatch,
                                         Uri[] results, int positionOnResults, Uri sourceUri) {
        try {
            EXECUTOR.execute(() -> {
                OkHttpClient client = getOrCreateOkHttpClient();
                Uri convertedUri = sourceUri;
                try {
                    if (context != null) {
                        File subtitleFile = SubtitleFiles.fileFor(context, sourceUri, null);
                        if (downloadAndConvertHttpSubtitle(client, sourceUri.toString(), subtitleFile)) {
                            convertedUri = Uri.fromFile(subtitleFile);
                        }
                    }
                } catch (Throwable t) {
                    Log.w(Utils.TAG, "SubtitleConverter HTTP error", t);
                } finally {
                    // Fixed: countDown() in finally so it always fires even if a RuntimeException occurs
                    // mid-download — prevents indefinite await() deadlock.
                    results[positionOnResults] = convertedUri;
                    countDownLatch.countDown();
                }
            });
        } catch (Throwable rejected) {
            results[positionOnResults] = sourceUri;
            countDownLatch.countDown();
        }
    }

    static boolean downloadAndConvertHttpSubtitle(final OkHttpClient client, final String url, final File subtitleFile) {
        if (client == null || url == null || url.trim().isEmpty() || subtitleFile == null) {
            return false;
        }
        final Request request = new Request.Builder()
                .url(url)
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                return false;
            }
            // Fixed: guard against null body before accessing byteStream().
            final ResponseBody responseBody = response.body();
            if (responseBody == null) {
                return false;
            }
            final File parent = subtitleFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            try (DecodedInputStreamReader reader =
                         Chardet.decode(responseBody.byteStream(), StandardCharsets.UTF_8);
                 Writer writer = new OutputStreamWriter(new FileOutputStream(subtitleFile), StandardCharsets.UTF_8)) {
                char[] buffer = new char[8192];
                int read;
                long totalChars = 0L;
                final long maxSubtitleChars = 10_000_000L;
                while ((read = reader.read(buffer)) != -1) {
                    totalChars += read;
                    if (totalChars > maxSubtitleChars) {
                        throw new java.io.IOException("Subtitle download exceeds character safety limit");
                    }
                    writer.write(buffer, 0, read);
                }
                writer.flush();
                return true;
            }
        } catch (Throwable t) {
            Log.w(Utils.TAG, "SubtitleConverter HTTP download error", t);
            return false;
        }
    }

    static OkHttpClient createDefaultHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    private OkHttpClient getOrCreateOkHttpClient() {
        if (okHttpClient == null) {
            synchronized (this) {
                if (okHttpClient == null) {
                    okHttpClient = createDefaultHttpClient();
                }
            }
        }
        return okHttpClient;
    }
}
