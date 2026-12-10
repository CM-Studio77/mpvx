---
description: "Architectural rules and invariants for Android Edge-to-Edge transparency, libmpv rendering surfaces, and Jetpack Compose floating navigation docks."
globs: ["app/src/main/java/**/*.kt", "app/src/main/res/**/*.xml"]
---

# Android UI & Video Playback Invariants

## 1. System Navigation Bar & Edge-to-Edge Transparency
- Always invoke `enableEdgeToEdge()` in ComponentActivities using synchronized transparent system bar styles (`lightScrim = Color.TRANSPARENT, darkScrim = Color.TRANSPARENT`).
- On Android 10+ (API 29+), explicitly set `window.isNavigationBarContrastEnforced = false` so the OS never paints solid white or gray strips behind 3-button navigation (`= O <`) or gesture pills.
- Set `window.setBackgroundDrawable(ColorDrawable(windowBgColor))` to match the active theme background so the native window decor never flashes or shines light in dark mode.
- Always wrap root Compose hierarchies in `Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background)` so all screens and sub-modules inherit the unified dark or light theme background.
- Never place floating pill navigation bars inside `Scaffold(bottomBar = { ... })`. Material 3's `bottomBar` measures and allocates a solid structural container slot. Instead, place floating docks inside a root `Box(modifier = Modifier.fillMaxSize())` aligned to `Alignment.BottomCenter` with `.navigationBarsPadding().padding(bottom = 12.dp)`.

## 2. Status Bar Insets & Top Screen Alignment
- Every top bar header, module list, and detail screen (including `PlaylistsModule`, `RecentsHistoryModule`, `WebStreamsModule`, `NetworkSharesModule`, `LibraryScreen`, `MusicScreen`, `VaultScreen`, `MediaServerTabContent`, `FolderVideosDetailView`) MUST apply `Modifier.statusBarsPadding()`.
- Top headers, search bars, and action buttons must never be drawn at Y=0 or under OS status bar icons (clock, battery, Wi-Fi).

## 3. MPV Video Surface & Black Screen Prevention
- Always ensure the libmpv core is initialized (`ensureInitialized`) before or upon creating the `SurfaceView`, so `MPVLib.attachSurface(surface)` is never bypassed due to an uninitialized core.
- In `MpvEngineController`, set `MPVLib.setOptionString("force-window", "yes")` and `MPVLib.setOptionString("idle", "yes")` BEFORE calling `MPVLib.init()`. Keep `force-window = yes` and `keep-open = yes` so libmpv does not drop its `ANativeWindow` output during pause, scrub, or EOF.
- In `attachSurface`, if a media file is already loaded, issue an immediate exact zero-seek (`MPVLib.command("seek", "0", "relative+exact")`) to redraw the current decoded frame onto the freshly attached surface.
- Always configure `SurfaceHolder.setFormat(PixelFormat.RGBA_8888)` and `setZOrderMediaOverlay(false)` to prevent devices (such as Mali GPU / MIUI / HyperOS) from falling back to 16-bit RGB_565 or dropping video frames.
- On pause (`setPaused(true)`) and during scrubbing (`seekTo`), issue an immediate exact zero-seek: `MPVLib.command("seek", "0", "relative+exact")` to guarantee that the current decoded video frame stays pinned on screen.

## 4. Folder & Media Card Layout Integrity
- For list mode folder cards, constrain thumbnail boxes to compact square dimensions (`64.dp`) rather than wide aspect ratios, ensuring ample horizontal space for folder titles and metadata.
- On all metadata chips (e.g. date modified, video count, file size), strictly enforce `maxLines = 1`, `softWrap = false`, and `overflow = TextOverflow.Ellipsis` to eliminate single-character vertical text breaking in constrained grid columns.
