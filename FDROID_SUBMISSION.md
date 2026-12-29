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
  - A **local Ollama** instance (`[http://127.0.0.1:11434/v1](http://127.0.0.1:11434/v1)` — 100 % local, zero cloud).
  - A user-chosen **Gemini REST** or **OpenAI-compatible** HTTPS endpoint.
- **F-Droid Anti-Features**:
  - No `Tracking`, no `Ads`, no `NonFreeDep`, no `NonFreeAssets`, no `NonFreeAdd`.
  - `NonFreeNet` should be transparently documented in the `fdroiddata` recipe because the optional BYOK settings include cloud LLM presets (Gemini REST / OpenAI-compatible). Open Food Facts (ODbL) does not trigger `NonFreeNet`.

## 3. Already Completed in This Repository

- Permanent `applicationId` configured (`io.github.nknfdev.steadypace`) in `app/build.gradle.kts`, static `shortcuts.xml`, and internal broadcast actions.
- `SteadyPaceSummaryWidgetProvider` properly exported (`android:exported="true"`) for Android 12+ (`targetSdk >= 31`) widget updates.
- Optional release signing guarded with `if (keystoreFile.exists())` and `signingConfigs.findByName("release")` so clean clones build an unsigned release APK for F-Droid.
- Full verbatim GNU GPL v3.0 text in `LICENSE`.
- Accurate open-data, typography (JetBrains Mono, Outfit, Plus Jakarta Sans — SIL OFL 1.1), bundled artwork, and library attributions in `NOTICE.md`.
- `dependenciesInfo { includeInApk = false; includeInBundle = false }`, `vcsInfo { include = false }`, and `isCrunchPngs = false` in `app/build.gradle.kts`.
- `distributionSha256Sum` pinned in `gradle/wrapper/gradle-wrapper.properties` for Gradle 9.3.1 integrity verification.
- Unused catalog entries cleaned from `gradle/libs.versions.toml` and `okhttp` upgraded to `4.12.0`.
- Release `network_security_config.xml` and `ByokEndpointValidator` aligned to HTTPS + loopback (`localhost` / `127.0.0.1`) only (emulator `10.0.2.2` gated to debug builds).
- BYOK API keys encrypted at rest with Android Keystore (`AES/GCM/NoPadding`, 256-bit), HTTP redirects disabled with fail-closed 3xx handling, bounded 2 MB network/import reads, strict Gemini model-name validation, and one-time cloud consent dialog.
- Local-only food autocomplete (zero keystroke transmission) plus explicit offline-only food search toggle and complete local erasure (including `meal_photos`, Coil disk cache, exports, and CIQUAL metadata).
- Internal notification intent guard with app-private 256-bit token, sanitized `ACTION_SEND` text input (2,000-char cap), redacted logs, and `Log.v`/`d`/`i` stripped via R8.
- Unused `foojay-resolver-convention` plugin removed from `settings.gradle.kts`.
- Trilingual Fastlane metadata (`en-US`, `fr-FR`, `es-ES`) validated by automated unit tests (`FossComplianceTest`).
- `.build-outputs/`, `debug.keystore.base64`, `*.jks`, and `*.keystore` added to `.gitignore`; CI workflow generates an ephemeral debug keystore and verifies `:app:assembleRelease`.

## 4. Final Upstream Git Actions Before Tagging `v1.0` & Opening F-Droid RFP

Perform these final steps on your public Git repository before creating the `v1.0` tag:

1. **Remove local workspace & keystore files from upstream Git history/tracking**:
   - Untrack and remove `debug.keystore.base64` (`git rm --cached debug.keystore.base64 && rm -f debug.keystore.base64`) and remove `metadata.json` from the public Git repository.
2. **Verify F-Droid buildserver toolchain support**:
   - Confirm that F-Droid's Debian buildserver supports Android SDK 37 / AGP 9.1.1 / Kotlin 2.4.21 / Gradle 9.3.1 (or align with the latest F-Droid buildserver-supported toolchain if needed).
3. **Add store screenshots & 512×512 PNG icon**:
   - Capture real phone screenshots into `fastlane/metadata/android/{en-US,fr-FR,es-ES}/images/phoneScreenshots/` (`1.png`, `2.png`, ...) and remove the `.gitkeep` placeholders.
   - Add a 512×512 PNG `icon.png` in `fastlane/metadata/android/{en-US,fr-FR,es-ES}/images/`.
4. **Verify clean release build and tag**:

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
git tag v1.0 && git push origin v1.0
```

## 5. Reference `fdroiddata` Metadata Recipe (`metadata/io.github.nknfdev.steadypace.yml`)

```yaml
Categories:
  - Sports & Health
License: GPL-3.0-or-later
AuthorName: SteadyPace Contributors
SourceCode: https://github.com/nknf-dev/steadypace
IssueTracker: https://github.com/nknf-dev/steadypace/issues
Changelog: https://github.com/nknf-dev/steadypace/releases

AntiFeatures:
  NonFreeNet:
    en-US: Optional BYOK AI mode (disabled by default) can connect to user-configured proprietary cloud LLM APIs in addition to local Ollama.
    fr-FR: Le mode IA BYOK optionnel (désactivé par défaut) peut se connecter à des API LLM cloud propriétaires configurées par l'utilisateur, en plus d'Ollama en local.
    es-ES: El modo IA BYOK opcional (desactivado por defecto) puede conectarse a API LLM en la nube propietarias configuradas por el usuario, además de Ollama local.

AutoName: SteadyPace

RepoType: git
Repo: https://github.com/nknf-dev/steadypace.git

Builds:
  - versionName: '1.0'
    versionCode: 1
    commit: v1.0
    subdir: app
    gradle:
      - yes

AutoUpdateMode: Version v%v
UpdateCheckMode: Tags
CurrentVersion: '1.0'
CurrentVersionCode: 1
```
