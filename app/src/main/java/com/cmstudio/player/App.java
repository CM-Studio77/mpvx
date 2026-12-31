package com.cmstudio.player;

import android.app.Application;
import android.content.res.Configuration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import coil.ComponentRegistry;
import coil.ImageLoader;
import coil.ImageLoaderFactory;
import coil.decode.VideoFrameDecoder;
import coil.disk.DiskCache;

import java.io.File;

// background crashes are logged and delegated; the main thread keeps the default handler
public final class App extends Application implements ImageLoaderFactory {

    @Override
    public void onCreate() {
        super.onCreate();
        com.cmstudio.player.ui.AppSettings.init(this);
        com.cmstudio.player.diagnostics.MpvxTelemetry.init(this);
        AppLanguage.start(this);
        Showcase.start(this);
        AppTheme.start(this);
        com.cmstudio.player.engine.GlslShaderPrewarmer.warmAsync(this);

        final Thread.UncaughtExceptionHandler existing =
                Thread.getDefaultUncaughtExceptionHandler();

        Thread.setDefaultUncaughtExceptionHandler(
                createUncaughtExceptionHandler(this, getMainLooper().getThread(), existing)
        );
    }

    @NonNull
    static Thread.UncaughtExceptionHandler createUncaughtExceptionHandler(
            @Nullable final android.content.Context appContext,
            @Nullable final Thread mainThread,
            @Nullable final Thread.UncaughtExceptionHandler existing) {
        return (thread, error) -> {
            try {
                com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog.recordCrashSync(
                        appContext,
                        thread != null ? thread.getName() : "unknown",
                        error
                );
            } catch (Throwable ignored) {
            }
            try {
                com.cmstudio.player.diagnostics.MpvxTelemetry.recordCrashBreadcrumb(
                        "uncaught_thread=" + (thread != null ? thread.getName() : "unknown") +
                                " err=" + (error != null ? error.getClass().getSimpleName() : "null")
                );
            } catch (Throwable ignored) {
            }
            if (thread != mainThread) {
                try {
                    Utils.log("Background thread " + thread.getName() + " failed: " + error);
                } catch (Throwable ignored) {
                }
                if (BuildConfig.DEBUG) {
                    error.printStackTrace();
                }
            }
            if (existing != null) {
                existing.uncaughtException(thread, error);
            }
        };
    }

    @Override
    public void onConfigurationChanged(@NonNull final Configuration config) {
        super.onConfigurationChanged(config);
        AppLanguage.keep(this);
    }

    @NonNull
    @Override
    public ImageLoader newImageLoader() {
        int cacheMb = 128;
        try {
            cacheMb = getSharedPreferences("mpvx_player_prefs", MODE_PRIVATE)
                    .getInt("pref_thumbnail_cache_mb", 128);
            if (cacheMb < 32 || cacheMb > 512) cacheMb = 128;
        } catch (Throwable ignored) {
        }
        long maxDiskBytes = (long) cacheMb * 1024L * 1024L;
        okhttp3.OkHttpClient coilClient = new okhttp3.OkHttpClient.Builder()
                .connectTimeout(10L, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(15L, java.util.concurrent.TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .addInterceptor(chain -> {
                    okhttp3.Request original = chain.request();
                    String urlStr = original.url().toString();
                    java.util.Map<String, String> dynamicHeaders =
                            com.cmstudio.player.ui.network.NetworkPlaybackHeaders.INSTANCE.getHeadersForUrl(urlStr);
                    okhttp3.Request.Builder rb = original.newBuilder();
                    boolean hasUa = original.header("User-Agent") != null;
                    if (dynamicHeaders != null) {
                        for (java.util.Map.Entry<String, String> e : dynamicHeaders.entrySet()) {
                            String k = e.getKey();
                            String v = e.getValue();
                            if (k != null && !k.isEmpty() && v != null && !v.isEmpty()) {
                                if ("User-Agent".equalsIgnoreCase(k)) {
                                    hasUa = true;
                                }
                                rb.header(k, v);
                            }
                        }
                    }
                    if (!hasUa) {
                        rb.header("User-Agent", com.cmstudio.player.net.MpvxOkHttpDataSource.Companion.getDEFAULT_USER_AGENT());
                    }
                    return chain.proceed(rb.build());
                })
                .build();
        final java.util.concurrent.ExecutorService thumbDecoderPool =
                java.util.concurrent.Executors.newFixedThreadPool(2, runnable -> {
                    Thread t = new Thread(runnable, "mpvx-coil-decoder");
                    t.setDaemon(true);
                    t.setPriority(Thread.NORM_PRIORITY - 1);
                    return t;
                });
        return new ImageLoader.Builder(this)
                .okHttpClient(coilClient)
                .allowRgb565(true)
                .decoderDispatcher(kotlinx.coroutines.ExecutorsKt.from(thumbDecoderPool))
                .memoryCache(() -> new coil.memory.MemoryCache.Builder(this)
                        .maxSizePercent(0.12)
                        .build())
                .components(new ComponentRegistry.Builder()
                        .add(new VideoFrameDecoder.Factory())
                        .build())
                .diskCache(() -> new DiskCache.Builder()
                        .directory(new File(getCacheDir(), "image_cache"))
                        .maxSizeBytes(maxDiskBytes)
                        .build())
                .crossfade(true)
                .build();
    }
}

