# Privacy Policy — MPVX Player

**Effective Date:** 2026-11-26  
**Package ID:** `com.cmstudio.player`

## Overview
MPVX Player is an offline-first, dual-engine media player designed to respect user privacy. We do not include advertising SDKs, analytics trackers, or hidden background telemetry.

## Data We Access and How It Is Used

### 1. Local Media & Storage Access
- **Permissions:** `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO` (or `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` on older Android versions), and Android Storage Access Framework (SAF).
- **Purpose:** Used solely on-device to browse, play, organize, analyze media headers (Full MediaInfo), and save or delete files when you explicitly initiate those actions.

### 2. Private Vault & Biometrics
- **Permission:** `USE_BIOMETRIC`.
- **Purpose:** Used strictly on-device to authenticate access to your Private Video Vault. Biometric data is processed by Android's system hardware prompt and is never read, stored, or transmitted by MPVX Player.

### 3. Network Shares & Self-Hosted Media Servers
- If you manually add SMB, FTP, SFTP, WebDAV, Jellyfin, Navidrome, or Audiobookshelf connections, MPVX Player connects directly to the servers you configure.
- Saved passwords and tokens are stored locally using Android Keystore encryption (`EncryptedCredentialStore`).
- A loopback-only proxy (`127.0.0.1`) bridges local network streams to the playback engine strictly on your device.

### 4. Online Subtitles, Metadata & Stream Resolution
- Connections to external subtitle services, TMDB metadata lookups, Syncplay rooms, or user-provided stream URLs occur only when you enable or trigger those features. User-supplied API keys stay stored on your device.

### 5. Playback Diagnostics & Logs
- Optional verbose diagnostic logging records local playback/engine events on your device and is exported only when you explicitly choose to save or share logs.

## Data Sharing
MPVX Player does not sell, rent, or share personal data with third parties. Network requests are sent only to servers and services explicitly configured or opened by you.

## Contact & Security
If you have privacy or security questions, please report them via the project's GitHub issue tracker or see [SECURITY.md](SECURITY.md).
