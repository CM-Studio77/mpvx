# Changelog

All notable changes to **MPVX Player** (`com.cmstudio.player`) are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.1.1] - 2026-12-24 (versionCode 5)

### Fixed
- **Native ExoPlayer HW+ (`c2.qti.avc.decoder`) startup mute leak:** removed unconditional `volume = 1.0f` resets across sleep-timer and play/pause paths, disabled hardware audio offload while muted (restored on unmute), kept DSP effects (`LoudnessEnhancer`, `Equalizer`, `DynamicsProcessing`) off while muted, and re-applied mute synchronously on playback start, first frame, and audio-session changes.
- **Music Studio dock clearance & lyrics:** added bottom scroll padding above the floating dock, added quick `Play All` / `Shuffle` pill controls, and improved filename normalization for tracks missing metadata tags.
- **Playlists & Library:** added directory-to-playlist import, playlist reordering, folder shuffle, improved tablet file picking, persistent pinch-to-zoom scale, and non-freezing live video filter adjustments.
- **Discover / Catalog manifests:** clarified catalog-only manifest messaging and expanded curated regional filtering.
- **Stability & cleanup:** resolved Kotlin compiler warnings in `ModernPlayerActivity` and verified zero ANRs on production `1.1.0` (`4`).

### Tested
- Unit test suite expanded to **376 passing tests** (`0` failures, `0` errors).

## [1.1.0] - 2026-12 (versionCode 4)

### Added
- Subtitle tap-word dictionary & vocabulary flashcards, plus batch `.srt`/`.vtt` translation.
- Syncplay live chat, reactions, and QR room invites.
- Smooth `0–8s` music crossfade and Drive Mode.
- Decoy Vault PIN, per-book Audiobookshelf speed/bookmarks, and per-folder auto-profiles.

### Fixed
- Off-main-thread `MpvEngineController.detachSurface()` shutdown guard, async playlist serialization, and `MediaPlaybackService` foreground-start protection.
