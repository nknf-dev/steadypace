# F-Droid Submission & Reproducible Build Checklist

This document summarizes the F-Droid compliance architecture of **SteadyPace: Gentle Meal Coach** (license `GPL-3.0-or-later`).

## 1. Zero Proprietary Dependencies Verified

- **Removed completely**: Firebase BOM, Firebase AI Logic, Firebase App Check, `com.google.gms.google-services`, `secrets-gradle-plugin`, unused Google Play Services entries in `gradle/libs.versions.toml`, and dead `com.android.vending` / `market://` Play Store install intents.
- **100 % FOSS runtime**: Kotlin, AndroidX, Jetpack Compose, Room, WorkManager, Health Connect Client (Apache-2.0), Coil 2 (Apache-2.0), OkHttp (Apache-2.0).
- **Barcode scanner**: Uses the standard FOSS ZXing Intent (`com.google.zxing.client.android.SCAN`), compatible with Binary Eye or Barcode Scanner without bundling ML Kit or requiring extra camera permissions.
- **Health Connect on de-Googled ROMs**: Built into AOSP starting on Android 14+. On Android 8–13 devices without Health Connect installed, the app degrades gracefully to manual step/weight logging with zero crashes and no Google Play redirect.
- **Automated CI Guardrail**: `.github/workflows/build-apk.yml` inspects `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` and fails if any `firebase`, `gms`, `google.android.play`, or `mlkit` artifact appears.

## 2. Optional BYOK AI & F-Droid Anti-Features Analysis

- **Default behavior (out of the box)**: 100 % local and offline-capable. `LocalCoachFallbackEngine` handles coaching directly on-device with zero network calls, zero API keys, and zero telemetry.
- **Optional BYOK (Bring Your Own Key)**: Disabled by default in Settings. If the user explicitly enables it and enters their own endpoint/key, the app sends HTTP requests via OkHttp (Apache-2.0) to either:
  - A **local Ollama** instance (`http://127.0.0.1:11434/v1` — 100 % local, zero cloud).
  - A user-chosen **Gemini REST** or **OpenAI-compatible** HTTPS endpoint.
- **F-Droid Anti-Features**:
  - No `Tracking`, no `Ads`, no `NonFreeDep`, no `NonFreeAssets`, no `NonFreeAdd`.
  - `NonFreeNet` should be transparently documented in the `fdroiddata` recipe because the optional BYOK settings include cloud LLM presets (Gemini REST / OpenAI-compatible). Open Food Facts (ODbL) does not trigger `NonFreeNet`.

## 3. Already Completed in This Repository

- Full verbatim GNU GPL v3.0 text in `LICENSE`.
- Accurate open-data, typography (JetBrains Mono, Outfit, Plus Jakarta Sans — SIL OFL 1.1), and library attributions in `NOTICE.md`.
- `dependenciesInfo { includeInApk = false; includeInBundle = false }` and `isCrunchPngs = false` in `app/build.gradle.kts`.
- Release `network_security_config.xml` restricted to HTTPS + loopback (`localhost` / `127.0.0.1`) only (emulator `10.0.2.2` isolated to `src/debug/`).
- Unused `foojay-resolver-convention` plugin removed from `settings.gradle.kts`.
- Trilingual Fastlane metadata (`en-US`, `fr-FR`, `es-ES`) validated by automated unit tests (`FossComplianceTest`).
- `.build-outputs/` added to `.gitignore`.

## 4. Final Upstream Git Actions Before Tagging `v1.0` & Opening F-Droid RFP

Perform these final steps on your public Git repository before creating the `v1.0` tag:

1. **Choose your permanent `applicationId`** in `app/build.gradle.kts` (e.g., `io.github.<your-user>.steadypace` — cannot be changed after first F-Droid publication).
2. **Make release signing optional for clean clones** in `app/build.gradle.kts`:
   - Guard `signingConfig = signingConfigs.getByName("release")` with `if (file(keystorePath).exists())` (or remove it in the upstream repo so `./gradlew :app:assembleRelease` produces an unsigned APK ready for F-Droid's signing server).
3. **Align SDK / Gradle / Kotlin versions** in `app/build.gradle.kts`, `gradle/libs.versions.toml`, and `gradle/wrapper/gradle-wrapper.properties` (with `distributionSha256Sum`) to publicly released versions available on Debian F-Droid buildservers (e.g., `compileSdk = 35` or `36`, public stable AGP/Kotlin/Gradle releases).
4. **Remove non-source workspace artifacts from your public Git repo**:
   - Remove `debug.keystore.base64` (never commit keystores).
   - Remove AI Studio workspace files (`metadata.json`, `public/`, `BUILD_LOCAL_NOTES.md`) if publishing a standalone Android repository.
5. **Add store screenshots & icon**:
   - Capture phone screenshots into `fastlane/metadata/android/{en-US,fr-FR,es-ES}/images/phoneScreenshots/` (`1.png`, `2.png`, ...) and remove `.gitkeep`.
   - Optionally add a 512×512 PNG `icon.png` in `fastlane/metadata/android/{en-US,fr-FR,es-ES}/images/`.
6. **Verify clean release build and tag**:
   ```bash
   ./gradlew :app:testDebugUnitTest :app:assembleRelease
   git tag v1.0 && git push origin v1.0
   ```

## 5. Reference `fdroiddata` Metadata Recipe (`metadata/<your-application-id>.yml`)

```yaml
Categories:
  - Sports & Health
License: GPL-3.0-or-later
AuthorName: SteadyPace Contributors
SourceCode: https://github.com/<your-org>/steadypace
IssueTracker: https://github.com/<your-org>/steadypace/issues
Changelog: https://github.com/<your-org>/steadypace/releases

AntiFeatures:
  NonFreeNet:
    en-US: Optional BYOK AI mode (disabled by default) can connect to user-configured proprietary cloud LLM APIs in addition to local Ollama.
    fr-FR: Le mode IA BYOK optionnel (désactivé par défaut) peut se connecter à des API LLM cloud propriétaires configurées par l'utilisateur, en plus d'Ollama en local.
    es-ES: El modo IA BYOK opcional (desactivado por defecto) puede conectarse a API LLM en la nube propietarias configuradas por el usuario, además de Ollama local.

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
