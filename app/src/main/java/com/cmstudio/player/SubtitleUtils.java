package com.cmstudio.player;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import androidx.documentfile.provider.DocumentFile;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SubtitleUtils {

    public static String getSubtitleMime(Uri uri) {
        if (uri == null) return MimeTypes.APPLICATION_SUBRIP;
        // Fixed: guard against null path (e.g. content:// URIs without a path component).
        final String path = uri.getPath();
        return getSubtitleMime(path != null ? path : "");
    }

    // by real name; .sub, .txt and .mpl stay SubRip, the parsers tell them apart
    public static String getSubtitleMime(Context context, Uri uri) {
        if (context == null || uri == null) return MimeTypes.APPLICATION_SUBRIP;
        if (PictureSubtitles.isPicture(context, uri)) {
            return PictureSubtitles.MIME;
        }
        return getSubtitleMime(PictureSubtitles.name(context, uri));
    }

    private static String getSubtitleMime(String path) {
        if (path == null) return MimeTypes.APPLICATION_SUBRIP;
        // Fixed: use case-insensitive comparison throughout so .SRT / .ASS etc. are matched.
        final String lower = path.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".ssa") || lower.endsWith(".ass")) {
            return MimeTypes.TEXT_SSA;
        } else if (lower.endsWith(".vtt")) {
            return MimeTypes.TEXT_VTT;
        } else if (lower.endsWith(".ttml") || lower.endsWith(".xml") || lower.endsWith(".dfxp")) {
            return MimeTypes.APPLICATION_TTML;
        } else if (lower.endsWith(".smi") || lower.endsWith(".sami")) {
            return com.cmstudio.player.subtitle.parser.SamiParser.MIME;
        } else {
            return MimeTypes.APPLICATION_SUBRIP;
        }
    }

    public static String getSubtitleLanguage(Uri uri) {
        if (uri == null) return null;
        // Fixed: null guard on getPath() for content:// URIs.
        final String rawPath = uri.getPath();
        if (rawPath == null) return null;
        final String path = rawPath.toLowerCase(java.util.Locale.ROOT);

        final int slash = path.lastIndexOf('/');
        final String fileName = slash >= 0 ? path.substring(slash + 1) : path;
        if (fileName.endsWith(".srt")) {
            final int last = fileName.lastIndexOf('.');
            final int prev = last > 0 ? fileName.lastIndexOf('.', last - 1) : -1;
            if (prev >= 0) {
                final int len = last - prev - 1;
                if (len >= 2 && len <= 6) {
                    return fileName.substring(prev + 1, last);
                }
            }
        }

        return null;
    }

    public static DocumentFile findUriInScope(Context context, Uri scope, Uri uri) {
        if (context == null || scope == null || uri == null) return null;
        DocumentFile treeUri = DocumentFile.fromTreeUri(context, scope);
        if (treeUri == null) return null;
        String[] trailScope = getTrailFromUri(scope);
        String[] trailVideo = getTrailFromUri(uri);

        for (int i = 0; i < trailVideo.length; i++) {
            if (i < trailScope.length) {
                if (!trailScope[i].equals(trailVideo[i]))
                    break;
            } else {
                treeUri = treeUri.findFile(trailVideo[i]);
                if (treeUri == null)
                    break;
            }
            if (i + 1 == trailVideo.length)
                return treeUri;
        }
        return null;
    }

    public static DocumentFile findDocInScope(DocumentFile scope, DocumentFile doc) {
        if (doc == null || scope == null)
            return null;
        final DocumentFile[] files = scope.listFiles();
        if (files == null) {
            return null;
        }
        for (DocumentFile file : files) {
            if (file == null) continue;
            if (file.isDirectory()) {
                final DocumentFile ret = findDocInScope(file, doc);
                if (ret != null)
                    return ret;
            } else {
                // lastModified is zero when opened from Solid Explorer
                final String docName = doc.getName();
                final String fileName = file.getName();
                if (docName == null || fileName == null) {
                    continue;
                }
                if (doc.length() == file.length() && docName.equals(fileName)) {
                    return file;
                }
            }
        }
        return null;
    }

    public static String getTrailPathFromUri(Uri uri) {
        if (uri == null) return "";
        // Fixed: null-safe getPath() guard.
        final String path = uri.getPath();
        if (path == null) return "";
        String[] array = path.split(":");
        if (array.length > 1) {
            return array[array.length - 1];
        } else {
            return path;
        }
    }

    public static String[] getTrailFromUri(Uri uri) {
        if (uri == null) return new String[0];
        // Fixed: removed hard-coded third-party provider check — F12 originality cleanup.
        return getTrailPathFromUri(uri).split("/");
    }

    private static String getFileBaseName(String name) {
        if (name == null) return "";
        if (name.indexOf(".") > 0)
            return name.substring(0, name.lastIndexOf("."));
        return name;
    }

    public static DocumentFile findSubtitle(DocumentFile video) {
        if (video == null) return null;
        DocumentFile dir = video.getParentFile();
        return findSubtitle(video, dir);
    }

    public static DocumentFile findSubtitle(DocumentFile video, DocumentFile dir) {
        if (video == null) return null;
        String videoName = getFileBaseName(video.getName());
        int videoFiles = 0;

        if (dir == null || !dir.isDirectory())
            return null;

        final DocumentFile[] dirFiles = dir.listFiles();
        if (dirFiles == null)
            return null;

        List<DocumentFile> candidates = new ArrayList<>();

        for (DocumentFile file : dirFiles) {
            if (file == null) continue;
            final String fileName = file.getName();
            if (fileName != null && fileName.startsWith("."))
                continue;
            if (isSubtitleFile(file))
                candidates.add(file);
            if (isVideoFile(file))
                videoFiles++;
        }

        if (videoFiles == 1 && candidates.size() == 1) {
            return candidates.get(0);
        }

        if (candidates.size() >= 1 && !videoName.isEmpty()) {
            for (DocumentFile candidate : candidates) {
                final String candName = candidate.getName();
                if (candName != null && candName.startsWith(videoName + '.')) {
                    return candidate;
                }
            }
        }

        return null;
    }

    public static DocumentFile findNext(DocumentFile video) {
        if (video == null) return null;
        DocumentFile dir = video.getParentFile();
        return findNext(video, dir);
    }

    public static DocumentFile findNext(DocumentFile video, DocumentFile dir) {
        if (video == null || dir == null) {
            return null;
        }

        try {
            DocumentFile[] list = dir.listFiles();
            if (list == null || list.length == 0) {
                return null;
            }
            Arrays.sort(list, (a, b) -> {
                final String na = a != null && a.getName() != null ? a.getName() : "";
                final String nb = b != null && b.getName() != null ? b.getName() : "";
                return na.compareToIgnoreCase(nb);
            });

            final String videoName = video.getName();
            if (videoName == null) return null;
            boolean matchFound = false;

            for (DocumentFile file : list) {
                if (file == null) continue;
                final String fname = file.getName();
                if (fname != null && fname.equals(videoName)) {
                    matchFound = true;
                } else if (matchFound) {
                    if (isVideoFile(file)) {
                        return file;
                    }
                }
            }
        } catch (NullPointerException e) {
            e.printStackTrace();
        }

        return null;
    }

    public static boolean isVideoFile(DocumentFile file) {
        if (file == null || !file.isFile()) return false;
        // Fixed: null-safe getType() check.
        final String type = file.getType();
        return type != null && type.startsWith("video/");
    }

    public static boolean isSubtitleFile(DocumentFile file) {
        if (file == null || !file.isFile()) return false;
        // Fixed: null-safe getName() + case-insensitive check.
        final String rawName = file.getName();
        if (rawName == null) return false;
        final String name = rawName.toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".srt") || name.endsWith(".ssa") || name.endsWith(".ass")
                || name.endsWith(".vtt") || name.endsWith(".ttml");
    }

    public static boolean isSubtitle(Uri uri, String mimeType) {
        if (mimeType != null) {
            for (String mime : Utils.supportedMimeTypesSubtitle) {
                if (mimeType.equals(mime)) {
                    return true;
                }
            }
            if (mimeType.equals("text/plain") || mimeType.equals("text/x-ssa") || mimeType.equals("application/octet-stream") ||
                    mimeType.equals("application/ass") || mimeType.equals("application/ssa") || mimeType.equals("application/vtt")) {
                return true;
            }
        }
        if (uri != null) {
            if (Utils.isSupportedNetworkUri(uri)) {
                String path = uri.getPath();
                if (path != null) {
                    path = path.toLowerCase();
                    for (String extension : Utils.supportedExtensionsSubtitle) {
                        if (path.endsWith("." + extension)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    // deletes only unreferenced subtitle copies; the cache also holds mpv's CA bundle
    public static void clearCache(Context context) {
        clearCache(context, java.util.Collections.emptyList());
    }

    public static void clearCache(Context context, java.util.Collection<Uri> extraInUse) {
        if (context == null) {
            return;
        }
        try {
            // in use: the caller's list and any stored active subtitle URIs
            final java.util.List<Uri> inUse = extraInUse != null
                    ? new java.util.ArrayList<>(extraInUse)
                    : new java.util.ArrayList<>();
            final android.content.SharedPreferences preferences =
                    androidx.preference.PreferenceManager.getDefaultSharedPreferences(context);
            try {
                final String stored = preferences.getString("subtitleUris", null);
                if (stored != null) {
                    final org.json.JSONArray array = new org.json.JSONArray(stored);
                    for (int i = 0; i < array.length(); i++) {
                        final String raw = array.optString(i, "");
                        if (!raw.isEmpty()) {
                            inUse.add(Uri.parse(raw));
                        }
                    }
                }
            } catch (org.json.JSONException ignored) {
                // unreadable list: the age rule in prune still applies
            }
            final java.util.Set<String> keep = new java.util.HashSet<>();
            for (Uri uri : inUse) {
                if (uri != null && uri.getPath() != null) {
                    keep.add(new File(uri.getPath()).getAbsolutePath());
                }
            }
            final File cacheDir = context.getCacheDir();
            final File[] loose = cacheDir != null ? cacheDir.listFiles() : null;
            if (loose != null) {
                for (File file : loose) {
                    if (file != null && file.isFile() && file.getName() != null
                            && SubtitleFiles.hasSubtitleExtension(file.getName())
                            && !keep.contains(file.getAbsolutePath())) {
                        file.delete();
                    }
                }
            }
            SubtitleFiles.prune(context, inUse);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static MediaItem.SubtitleConfiguration buildSubtitle(Context context, Uri uri, String subtitleName, boolean selected) {
        return buildSubtitle(context, uri, subtitleName, null, selected);
    }

    // language from the launching app when given; cache file names carry none
    public static MediaItem.SubtitleConfiguration buildSubtitle(Context context, Uri uri, String subtitleName, String language, boolean selected) {
        final String subtitleMime = SubtitleUtils.getSubtitleMime(context, uri);
        final String subtitleLanguage = language == null || language.trim().isEmpty()
                ? SubtitleUtils.getSubtitleLanguage(uri)
                : language.trim();
        // labelled by the rule both engines share
        subtitleName = SubtitleNames.label(context, uri, subtitleName, subtitleLanguage);

        MediaItem.SubtitleConfiguration.Builder subtitleConfigurationBuilder = new MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(subtitleMime)
                .setLanguage(subtitleLanguage)
                .setRoleFlags(C.ROLE_FLAG_SUBTITLE)
                .setLabel(subtitleName);
        if (selected) {
            subtitleConfigurationBuilder.setSelectionFlags(C.SELECTION_FLAG_DEFAULT);
        }
        return subtitleConfigurationBuilder.build();
    }
}

