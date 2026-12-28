# Notes de build local (hors conteneur AI Studio)

Ce dépôt compile et passe ses tests dans l'environnement géré AI Studio (**SteadyPace: Gentle Weight & Meal Coach**). Si vous l'ouvrez sur un poste **Android Studio stable standard**, vérifiez et adaptez les points ci-dessous avant le premier sync Gradle.

## 1. Versions Gradle / SDK (`gradle/libs.versions.toml` & `app/build.gradle.kts`)
Les versions actuellement épinglées correspondent à la chaîne d'outils du conteneur AI Studio :

| Élément | Fichier | Valeur actuelle (AI Studio) | Action en local |
|---|---|---|---|
| **AGP** | `gradle/libs.versions.toml` (`agp`) | `9.1.1` | Aligner sur la version stable supportée par votre Android Studio (ex. `8.x` / `9.x` disponible sur Maven Google). |
| **Kotlin** | `gradle/libs.versions.toml` (`kotlin`) | `2.4.21` | Aligner sur la version Kotlin stable compatible avec votre AGP et KSP. |
| **KSP** | `gradle/libs.versions.toml` (`googleDevtoolsKsp`) | `2.3.14` | Choisir la version KSP correspondant exactement à votre version Kotlin (`<kotlin>-<ksp>`). |
| **Compose BOM** | `gradle/libs.versions.toml` (`composeBom`) | `2026.06.01` | Aligner sur la dernière Compose BOM stable publiée sur Google Maven. |
| **Firebase BOM** | `gradle/libs.versions.toml` (`firebaseBom`) | `35.1.0` | Aligner sur la dernière Firebase Android BOM stable incluant `firebase-ai`. |
| **compileSdk / targetSdk** | `app/build.gradle.kts` | `compileSdk = release(37)` / `targetSdk = 37` | Remplacer par le SDK stable installé dans votre Android SDK Manager (ex. `35` ou `36`), ainsi que `coreKtx` / Robolectric `@Config(sdk = [...])` si nécessaire. |

> Conservez le bloc `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` dans `app/build.gradle.kts` et versionnez `app/schemas/com.example.data.local.AppDatabase/*.json` dans Git.

## 2. Identifiants de modèles Gemini (`GeminiNutritionService.kt`)
Les identifiants sont isolés dans `GeminiModelConfig` (`app/src/main/java/com/example/data/ai/GeminiNutritionService.kt`) :
- `PRIMARY_MODEL = "gemini-4-hydrogen"` (`ThinkingLevel.LOW`)
- `FALLBACK_MODEL = "gemini-3.5-flash-lite"` (`ThinkingLevel.MINIMAL`)

Hors environnement AI Studio, vérifiez leur disponibilité dans la documentation officielle **Firebase AI Logic** de votre projet Firebase et remplacez-les dans `GeminiModelConfig` par des identifiants publics supportés (ex. famille `gemini-2.5-flash` / `gemini-2.5-flash-lite` ou modèles GA courants) en vérifiant la compatibilité de `ThinkingLevel`.

## 3. Firebase, App Check, `applicationId` & signature release (Play Store)
- **Identifiant définitif (`applicationId`)** : avant publication Google Play, remplacez `com.aistudio.equilibre.m7k2vr` par votre identifiant de package final de manière synchronisée dans :
  1. `app/build.gradle.kts` (`applicationId`),
  2. `app/src/main/res/xml/shortcuts.xml` (`android:targetPackage`),
  3. `app/google-services.json` (téléchargé depuis votre console Firebase).
- **Titre Play Store** : `app_name` dans `res/values/strings.xml` est désormais limité à 29 caractères (`SteadyPace: Gentle Meal Coach`, conforme à la limite de 30 caractères).
- **App Check isolé par variante (`debug` / `release`)** :
  - *Debug* (`app/src/debug/java/com/example/data/ai/AppCheckConfig.kt`, via `debugImplementation`) : enregistrez le jeton de debug dans **Firebase Console → App Check → Apps → Manage debug tokens** (ou fournissez `FIREBASE_APPCHECK_DEBUG_TOKEN`). Le provider debug n'est plus embarqué dans les builds `release`.
  - *Release* (`app/src/release/java/com/example/data/ai/AppCheckConfig.kt`, via `releaseImplementation`) : utilise **Play Integrity** (`PlayIntegrityAppCheckProviderFactory`). Enregistrez l'empreinte **SHA-256** de votre clé d'upload et de Play App Signing dans Firebase et liez Google Play Integrity avant d'activer **Enforce** sur Firebase AI Logic.
- **Keystore release (`app/build.gradle.kts`)** : renseignez les variables d'environnement `KEYSTORE_PATH`, `STORE_PASSWORD` et `KEY_PASSWORD` (alias `upload`) avant d'exécuter `:app:bundleRelease` ou `:app:assembleRelease`.

## 4. Commandes de vérification locale
```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:compileReleaseKotlin
```
