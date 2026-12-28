# F-Droid Submission & Reproducible Build Checklist

This document summarizes the F-Droid compliance architecture of **SteadyPace: Gentle Meal Coach** (`applicationId = com.aistudio.equilibre.m7k2vr`, license `GPL-3.0-or-later`).

## 1. Zero Proprietary Dependencies Verified

- **Removed completely**: Firebase BOM, Firebase AI Logic, Firebase App Check (Play Integrity & Debug), `com.google.gms.google-services`, `secrets-gradle-plugin`, `firebase_applet_config.xml`, and Google Play Store deep links.
- **100 % FOSS runtime**: Kotlin, AndroidX, Jetpack Compose, Room, WorkManager, Health Connect Client (Apache-2.0), Coil (Apache-2.0), OkHttp (Apache-2.0).
- **Barcode scanner**: Uses the standard FOSS ZXing Intent (`com.google.zxing.client.android.SCAN`), compatible with Binary Eye or Barcode Scanner without bundling ML Kit or requiring extra camera permissions.
- **Health Connect on de-Googled ROMs**: Built into AOSP starting on Android 14+. On Android 8–13 devices without Health Connect installed, the app degrades gracefully to manual step/weight logging with zero crashes and no Google Play redirect.
- **Automated CI Guardrail**: `.github/workflows/build-apk.yml` inspects `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` and fails if any `firebase`, `gms`, `google.android.play`, or `mlkit` artifact appears.

## 2. Optional BYOK AI & F-Droid Anti-Features Analysis

- **Default behavior (out of the box)**: 100 % local and offline-capable. `LocalCoachFallbackEngine` handles coaching directly on-device with zero network calls, zero API keys, and zero telemetry.
- **Optional BYOK (Bring Your Own Key)**: Disabled by default in Settings. If the user explicitly enables it and enters their own endpoint/key, the app sends HTTP requests via OkHttp (Apache-2.0) to either:
  - A **local Ollama** instance (`http://127.0.0.1:11434/v1` — 100 % local, zero cloud).
  - A user-chosen **Gemini REST** or **OpenAI-compatible** HTTPS endpoint.
- **F-Droid Anti-Features**:
  - No `Tracking`, no `Ads`, no `NonFreeDep`, no `NonFreeAssets`.
  - Depending on F-Droid reviewer interpretation, the optional cloud BYOK setting may be noted as `NonFreeNet` (or exempted because it is disabled by default and supports self-hosted/local Ollama). Open Food Facts is a free ODbL community service and does not trigger `NonFreeNet`.

## 3. Reproducible Builds & Upstream Repo Hygiene Before Opening an RFP

Already configured in `app/build.gradle.kts`:
- `dependenciesInfo { includeInApk = false; includeInBundle = false }` strips Google's encrypted dependency signing block.
- `isCrunchPngs = false` avoids non-deterministic PNG crunching across build hosts.

Before pushing your public Git repository and opening an RFP on `https://gitlab.com/fdroid/rfp`:
1. **Replace `LICENSE` with verbatim GPL-3.0 text**:
   ```bash
   curl -fsSL https://www.gnu.org/licenses/gpl-3.0.txt -o LICENSE
   ```
2. **Remove non-source workspace artifacts from your public Git repo**:
   - Remove `debug.keystore.base64` (never commit keystores to an upstream F-Droid repo).
   - Remove AI Studio preview files (`metadata.json`, `public/`, `BUILD_LOCAL_NOTES.md`) if you only publish the pure Android repository.
3. **Verify public Maven Central / Google Maven versions in `gradle/libs.versions.toml`**:
   - Ensure `agp`, `kotlin`, `compileSdk`, `targetSdk`, and `ksp` point to stable publicly released versions available on Debian F-Droid build servers (e.g., `compileSdk = 35` or `36` when submitting if API 37 preview is not yet in the F-Droid SDK mirror).
4. **Capture phone screenshots** into:
   - `fastlane/metadata/android/fr-FR/images/phoneScreenshots/` (`1.png`, `2.png`, ...)
   - `fastlane/metadata/android/en-US/images/phoneScreenshots/` (`1.png`, `2.png`, ...)
5. **Tag a clean release** (e.g., `git tag v1.0`).

## 4. Reference `fdroiddata` Metadata Recipe (`metadata/com.aistudio.equilibre.m7k2vr.yml`)

```yaml
Categories:
  - Sports & Health
License: GPL-3.0-or-later
AuthorName: SteadyPace Contributors
SourceCode: https://github.com/<your-org>/steadypace
IssueTracker: https://github.com/<your-org>/steadypace/issues
Changelog: https://github.com/<your-org>/steadypace/releases

AutoName: SteadyPace

RepoType: git
Repo: https://github.com/<your-org>/steadypace.git

Builds:
  - versionName: '1.0'
    versionCode: 1
    commit: v1.0
    subdir: app
    gradle:
      - yes

AutoUpdateMode: Version
UpdateCheckMode: Tags
CurrentVersion: '1.0'
CurrentVersionCode: 1
```
