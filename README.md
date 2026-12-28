# SteadyPace: Gentle Meal Coach

**SteadyPace** is a 100% Free and Open-Source (FOSS), offline-first Android application for calm, evidence-based meal and nutrition tracking.

Built with Jetpack Compose and Material 3, SteadyPace works completely locally out of the box with zero telemetry, zero ads, and zero proprietary SDKs.

## Key Features

- **Offline-First & Private**: All meals, body metrics, and preferences are stored locally on your device using Room (SQLite), with automatic cloud backup disabled (`allowBackup="false"`).
- **Open Nutrition Datasets**:
  - Embedded **Ciqual (ANSES)** food composition table for instant offline search.
  - Live barcode and product lookup via **Open Food Facts** (ODbL).
- **Zero-Camera-Permission Barcode Scanning**: Delegates scanning to any installed FOSS barcode scanner via the standard ZXing Intent (`com.google.zxing.client.android.SCAN`), compatible with Binary Eye and SecScanQR.
- **On-Device Coach & Optional BYOK AI**:
  - Works out of the box with a 100% local `LocalCoachFallbackEngine` (zero network calls).
  - Optional **Bring Your Own Key (BYOK)** mode (disabled by default) supporting local **Ollama** (`http://127.0.0.1:11434/v1`) or user-configured Gemini REST / OpenAI-compatible endpoints.
- **Optional Health Connect Sync**: Uses the open-source `androidx.health.connect:connect-client` library to sync steps, weight, activity, sleep, hydration, and meals. Degrades gracefully on de-Googled ROMs or Android 8–13 devices without Health Connect.
- **Daily Utilities**: Local WorkManager reminders, home screen summary widget, and trilingual interface (English, French, Spanish).

## Privacy & F-Droid Compliance

- **100% FOSS Runtime**: Zero Google Play Services, zero Firebase, zero ML Kit, and zero analytics or tracking SDKs.
- **Reproducible Builds**: Configured with `dependenciesInfo` disabled, `isCrunchPngs = false`, and optional release signing for clean unsigned builds.
- See [FDROID_SUBMISSION.md](FDROID_SUBMISSION.md) for the full F-Droid compliance checklist and `fdroiddata` metadata recipe.

## Building from Source

### Prerequisites

- **JDK 11** or higher
- **Android SDK** (`minSdk = 26`, `compileSdk = 37`)

### Build & Test Commands

    # Clone the repository
    git clone https://github.com/nknf-dev/steadypace.git
    cd steadypace

    # Run unit tests (including FOSS compliance checks)
    ./gradlew :app:testDebugUnitTest

    # Build an unsigned release APK
    ./gradlew :app:assembleRelease

The generated APK will be located in `app/build/outputs/apk/release/`.

## License & Attributions

SteadyPace is licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [LICENSE](LICENSE) for the full text.

Third-party open-source libraries, open datasets (Ciqual ANSES, Open Food Facts), and bundled fonts (JetBrains Mono, Outfit, Plus Jakarta Sans) are credited in [NOTICE.md](NOTICE.md).
