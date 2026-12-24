<div align="center">

<img src="docs/assets/icon.png" alt="MPVX Player — Open-Source Android Video & Music Player Icon" width="112" />

# MPVX Player

### Open-Source Dual-Engine 4K HDR Video & Hi-Res Music Player for Android

Developed by **Creative Mind Studios** (`com.cmstudio.player`)

[![Android](https://img.shields.io/badge/Android-7.1%2B%20(API%2025%E2%80%9336)-3DDC84?style=flat-square&logo=android&logoColor=white)](#requirements--tech-stack)
[![Version](https://img.shields.io/badge/Version-1.1.1-0E7490?style=flat-square)](CHANGELOG.md)
[![Build & Test](https://github.com/CM-Studio77/mpvx/actions/workflows/android.yml/badge.svg)](https://github.com/CM-Studio77/mpvx/actions/workflows/android.yml)
[![Engines](https://img.shields.io/badge/Engines-libmpv%20%2B%20Media3%20ExoPlayer-00B4D8?style=flat-square)](#dual-playback-engines)
[![GitHub Stars](https://img.shields.io/github/stars/CM-Studio77/mpvx?style=flat-square&color=f59e0b)](https://github.com/CM-Studio77/mpvx/stargazers)
[![License](https://img.shields.io/badge/License-GPL--3.0-8A8A8A?style=flat-square)](LICENSE)

**MPVX Player** (also searched as **MPVX** / **mpv-x**) is a free, ad-free, open-source **Android video player** and **hi-res music player** built with Kotlin and Jetpack Compose Material 3. Powered by an automatic **dual-engine architecture** (**libmpv** + **AndroidX Media3 ExoPlayer**), it plays 4K HDR10/HLG MKV files, styled ASS/SSA (`libass`) subtitles, Anime4K GLSL shaders, synced `.lrc` lyrics, and network streams over **SMB, FTP, SFTP, WebDAV, Jellyfin, Navidrome, and Audiobookshelf**.

<br />

<a href="https://play.google.com/store/apps/details?id=com.cmstudio.player">
  <img src="docs/assets/google_play_badge.png" alt="Get MPVX Player on Google Play" width="320" />
</a>

<p>
  <a href="#screenshots">Screenshots</a> ·
  <a href="#detailed-features">Features</a> ·
  <a href="CHANGELOG.md">Changelog</a> ·
  <a href="#build-from-source">Build</a> ·
  <a href="#faq">FAQ</a> ·
  <a href="CONTRIBUTING.md">Contributing</a> ·
  <a href="PRIVACY.md">Privacy</a>
</p>

<img src="docs/assets/banner.png" alt="MPVX Player Feature Banner — Dual-Engine 4K HDR Video & Music Studio" width="880" />

</div>

---

## Screenshots

### Phone Experience

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/assets/ss_01_cinema_engine.png" alt="4K Cinema Dual Engine" />
      <br /><sub><b>Dual-Engine Cinema</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/ss_02_hud_layout.png" alt="Drag & Drop HUD Layout" />
      <br /><sub><b>18 Tools & HUD Editor</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/ss_03_library_dark.png" alt="Smart Library Dark" />
      <br /><sub><b>Smart Media Browser</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/ss_04_library_light.png" alt="Adaptive Light UI & Mini Dock" />
      <br /><sub><b>Adaptive Light & Mini Dock</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/assets/ss_05_themes.png" alt="43 Material 3 Themes" />
      <br /><sub><b>43 Themes & Custom Accents</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/ss_06_music_audio.png" alt="Music Studio & Wave Seekbar" />
      <br /><sub><b>Music Studio, EQ & Timer</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/ss_07_network_nas.png" alt="SMB FTP SFTP WebDAV Jellyfin" />
      <br /><sub><b>SMB / SFTP / WebDAV / Jellyfin</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/ss_08_mpvconf_stats.png" alt="Safe mpv.conf & Watch Analytics" />
      <br /><sub><b>Safe mpv.conf & Backup</b></sub>
    </td>
  </tr>
</table>

### Tablet & Widescreen

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/assets/ss_tablet_01_cinema.png" alt="Tablet Cinema Studio" />
      <br /><sub><b>Widescreen Player & Quick-Tools Grid</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/assets/ss_tablet_02_themes.png" alt="Tablet Themes & Library" />
      <br /><sub><b>Customizable Interface & Theme Studio</b></sub>
    </td>
  </tr>
</table>

---

## Detailed Features

### Dual Playback Engines
- **Auto Engine Routing**: Automatically selects between **libmpv** and **AndroidX Media3 (ExoPlayer)** per stream/codec, or switch manually (`Auto`, `libmpv`, `ExoPlayer`) directly inside the player.
- **Native libmpv Power**: Vulkan, `gpu-next`, and OpenGL ES video backends, 10-bit HDR (HDR10 / HLG) tone-mapping, frame timing, debanding, and software/MediaCodec decoder fallback.
- **Media3 ExoPlayer & Bundled Decoders**: Hardware-accelerated playback with dedicated extensions for **FFmpeg**, **AV1 (`dav1d`)**, **IAMF**, and **MPEG-H**.
- **Anime4K GLSL Shaders**: Built-in Anime4K v4.x real-time upscaling and line-restoration shader presets (`app/src/main/assets/shaders/anime4k/`).

### Customizable Player HUD & Gestures
- **Drag-and-Drop HUD Layout Editor**: Customize every button across Landscape (`Top Right`, `Bottom Left`, `Bottom Right`) and Portrait (`Bottom Strip`) slots.
- **9 Seekbar Styles**: Switch between Normal, Standard, Wavy, Thick, Slim, Segmented, Dual Glow, Pulse Bar, and minimal styles with floating live scrub timestamp preview.
- **Full Gesture Suite**: Independent left/right vertical swipes for brightness and volume, horizontal scrub seeking, customizable double-tap left/center/right zone actions, pinch-to-zoom & pan, 2x long-press speed boost, and clean screen lock with auto-hiding unlock pill.
- **18 Quick Player Tools**: Speed presets (`0.25x`–`4.0x`), A-B loop, frame-by-frame stepping, Picture-in-Picture (PiP), aspect ratio modes (`Fit`, `Fill`, `16:9`, `4:3`, etc.), mirror & vertical flip, orientation lock, chapters, and video snapshots.

### Subtitles & Hi-Res Audio
- **Full Subtitle Stack**: Styled **ASS/SSA (`libass`)**, SRT, WebVTT, TTML, and SAMI rendering, embedded bitmap/PGS support, dual-subtitle display, live sync delay, playback speed matching, custom fonts, and outline/background edge tuning.
- **Online Subtitle Search**: Built-in lookup via Wyzie (and optional user SubDL API key) to download and attach matching subtitles on the fly.
- **Intro & Outro Skip**: Embedded Matroska chapter markers and optional skip controls.
- **Music Studio & Audio DSP**: Dedicated audio browser (`Songs`, `Albums`, `Artists`, `Playlists`, `Folders`), 10-band Equalizer presets, loudness boost, pitch correction, audio channel downmix, synced `.lrc`/sidecar lyrics viewer, wave visualizer, and gentle fade-out sleep timer.

### Smart Local Library & Privacy Vault
- **Organized Media Browser**: MediaStore indexing with **List**, **Grid**, **Compact Grid**, **Folder**, and **Tree** views, plus optional **Storage Access Framework (SAF)** folder mounts for SD cards/USB drives.
- **Smart Collections & Quality Filters**: One-tap filters for `4K UHD`, `1080p`, `720p`, `MKV`, `MP4`, Unwatched, Recently Added, Partially Watched, Completed, and Watch Statistics.
- **PIN-Protected Privacy Vault**: Lock sensitive local videos behind an encrypted PIN-gated vault.

### Network Shares & Self-Hosted Media Servers
- **Direct LAN / Cloud Protocols**: Browse and stream seamlessly over **SMB**, **FTP**, **SFTP**, **WebDAV**, **HTTP/HTTPS directories**, and **M3U playlists** via an integrated local range-streaming bridge.
- **Media Server Integrations**: Connect directly to **Jellyfin**, **Navidrome (Subsonic)**, and **Audiobookshelf** libraries.
- **Keystore Encryption**: Saved server credentials are encrypted with **Android Keystore** (`EncryptedSharedPreferences` / AES-GCM).

### Themes, Settings Search & Safe Configuration
- **43 Built-In Material 3 Themes**: Including `MPVX Cyan (Default)`, `MPVX Expressive`, `Dynamic (Material You)`, Light/Dark/System modes, true `#000000` AMOLED Pure Black, optional Liquid Glass surface blur, and a **Live Custom Theme Creator**.
- **Search Across 135+ Settings**: Fast fuzzy settings index covering playback, HUD, subtitles, audio, library, network, and theme preferences.
- **Validated `mpv.conf` & Encrypted Backups**: Apply safe verified `mpv.conf` overrides (unsafe scripts & shell hooks are blocked) and export/restore settings with AES-256-GCM passphrase `.mpvxbackup` files or WebDAV sync (`Privacy Vault PINs` and server tokens are always excluded).
- **v1.1.0 & v1.1.1 Power Additions**: Subtitle tap-word dictionary & vocab flashcards, batch `.srt`/`.vtt` translation, Syncplay live chat/reactions/QR invites, smooth `0–8s` music crossfade & Drive Mode, Decoy Vault PIN, per-book Audiobookshelf speed/bookmarks, per-folder auto-profiles, directory-to-playlist import, playlist reordering, folder shuffle, improved Music Studio dock clearance, and hardened muted-startup handling on Native ExoPlayer HW+. See [`CHANGELOG.md`](CHANGELOG.md) for full release notes.

---

## Requirements & Tech Stack

| Specification | Detail |
|---|---|
| **Package ID** | `com.cmstudio.player` |
| **Minimum Android** | Android 7.1 (API 25) |
| **Target SDK** | Android 16 (API 36) / Compile SDK 37 |
| **16 KB Page Size** | All 64-bit native `.so` binaries aligned to 16 KB (`arm64-v8a`, `x86_64`) |
| **UI Framework** | Kotlin + Jetpack Compose Material 3 Expressive |
| **Playback Core** | `libmpv` (`mpvlib.aar`) + AndroidX Media3 (`ExoPlayer` + FFmpeg/AV1/IAMF/MPEG-H) + `libass` |

---

## Build from Source

```bash
git clone https://github.com/CM-Studio77/mpvx.git
cd mpvx
```

1. *(Optional for Release Signing)* Copy [`keystore.properties.example`](keystore.properties.example) to `keystore.properties` and point it to your release keystore (debug builds work without a keystore).
2. Build or verify using the Gradle wrapper:

```bash
# Run unit tests (376 tests)
./gradlew :app:testLatestUniversalDebugUnitTest

# Build Debug APK
./gradlew :app:assembleLatestUniversalDebug

# Run release lint + build signed Universal APK & Play App Bundle
./gradlew :app:lintVitalLatestUniversalRelease :app:assembleLatestUniversalRelease :app:bundleLatestUniversalRelease
```

---

## Permissions & Privacy

MPVX Player is offline-first and makes **no background telemetry or analytics connections**:

- **Video & Audio Library (`READ_MEDIA_VIDEO` / `READ_MEDIA_AUDIO`)**: Used solely to scan local folders, duration, resolution, sidecar subtitles (`.srt`, `.ass`, `.ssa`, `.vtt`), and resume playback positions.
- **Optional SAF Storage Access**: Lets you grant explicit access to external USB/SD card directories.
- **Network Requests**: Triggered only when you explicitly stream a network URL/LAN share or request an online subtitle search.

See [`PRIVACY.md`](PRIVACY.md) for the full privacy policy and [`SECURITY.md`](SECURITY.md) for security reporting details.

---

## FAQ

**Is MPVX Player free and open source?**
Yes. MPVX Player is free, ad-free, open-source software released under the **GPL-3.0** license with full source code on GitHub and published on Google Play.

**What video, audio, and subtitle formats are supported?**
MPVX supports MKV, MP4, AVI, WebM, MOV, TS, M2TS, FLAC, Opus, AAC, MP3, OGG, 10-bit HDR10/HLG video, and styled ASS/SSA (`libass`), SRT, WebVTT, TTML, SAMI, and PGS subtitles.

**What is the difference between `libmpv` and Media3 ExoPlayer mode?**
`libmpv` excels at complex MKV containers, styled ASS/SSA subtitles, HDR tone-mapping, and Anime4K GLSL shaders. Media3 ExoPlayer offers low-power hardware decoding with bundled FFmpeg, AV1 (`dav1d`), IAMF, and MPEG-H extensions. **Auto** mode chooses the best engine per stream automatically.

**Does MPVX support Jellyfin, Navidrome, Audiobookshelf, SMB, and WebDAV?**
Yes. You can browse and stream directly from SMB, FTP, SFTP, WebDAV, HTTP/M3U directories, Jellyfin, Navidrome (Subsonic), and Audiobookshelf servers with credentials protected by Android Keystore encryption.

**Does MPVX Player collect telemetry or analytics?**
No. Playback and indexing are offline-first. Network requests occur only when you explicitly stream a remote URL/server or trigger an online subtitle search.

---

## Contributing & Community

- Contributions are welcome — read [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md) before opening a PR.
- Found a bug or want a feature? Open an issue using our templates on [GitHub Issues](https://github.com/CM-Studio77/mpvx/issues).
- If MPVX Player helps you, consider **starring the repository** on GitHub and leaving feedback on Google Play!

---

## Open-Source License

**MPVX Player** is free open-source software licensed under the **GNU General Public License v3.0** ([`LICENSE`](LICENSE)).

Bundled core engines and libraries (`libmpv`, `FFmpeg`, `libass`, `AndroidX Media3`, `Anime4K` shaders, `SMBJ`, `JSch`, `NanoHTTPD`, `OkHttp`, `Coil`, etc.) remain under their respective open-source licenses. Full texts and attributions are included inside [`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md), [`licenses/`](licenses/), and in-app under **Settings → About → Open-Source Licenses**.
