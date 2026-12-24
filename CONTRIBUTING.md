# Contributing to MPVX Player

Thank you for your interest in contributing to **MPVX Player**! Bug reports, documentation improvements, translations, shader presets, and pull requests are welcome.

## Development Setup

- **JDK:** 17 (or 21)
- **Android SDK:** Compile SDK `37`, Target SDK `36`, Min SDK `25`
- **IDE:** Android Studio (latest stable recommended)

```bash
git clone https://github.com/CM-Studio77/mpvx.git
cd mpvx
```

Debug builds work without any release keystore.

## Before Opening a Pull Request

1. Keep changes focused and follow existing Kotlin / Jetpack Compose conventions.
2. Do not commit keystores, `keystore.properties`, API keys, `.apk`/`.aab` binaries, or third-party scraper/piracy integrations.
3. Run the unit tests and build cleanly:

```bash
./gradlew :app:testLatestUniversalDebugUnitTest
./gradlew :app:assembleLatestUniversalDebug
```

4. Open a pull request against `main` describing **what changed**, **why**, and **how you tested it** (device model, Android version, and playback engine if relevant).

## Reporting Bugs or Requesting Features

- **Bugs:** Use the [Bug Report template](.github/ISSUE_TEMPLATE/bug_report.md) and include device model, Android version, app version, and engine (`Auto` / `libmpv` / `ExoPlayer`).
- **Features:** Use the [Feature Request template](.github/ISSUE_TEMPLATE/feature_request.md).
- **Security:** Please review [`SECURITY.md`](SECURITY.md) before reporting vulnerabilities.

## Community Standards

All contributors are expected to follow our [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md). By submitting a contribution, you agree that it may be distributed under the project's **GPL-3.0** [`LICENSE`](LICENSE).
