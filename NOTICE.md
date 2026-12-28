# Third-Party Licenses & Open Data Attributions

SteadyPace: Gentle Meal Coach is licensed under **GNU GPL-3.0-or-later** (see `LICENSE`).

## Open Food & Nutrition Datasets

1. **Table de composition nutritionnelle des aliments Ciqual (ANSES)**
   - Bundled asset: `app/src/main/assets/ciqual_anses_fr.json`
   - Publisher: Agence nationale de sécurité sanitaire de l'alimentation, de l'environnement et du travail (ANSES), France
   - License: **Licence Ouverte / Open Licence v2.0 (Etalab)** — https://www.etalab.gouv.fr/licence-ouverte-open-licence/
   - Source: https://ciqual.anses.fr/

2. **Open Food Facts**
   - Live barcode and product lookup API (`https://world.openfoodfacts.org`)
   - License: **Open Database License (ODbL) v1.0** — https://opendatacommons.org/licenses/odbl/1-0/
   - Contents & images: CC BY-SA 3.0 / individual contributor licenses.

## Bundled Typography

- **JetBrains Mono**, **Outfit** & **Plus Jakarta Sans** (`app/src/main/res/font/*.ttf`)
  - License: **SIL Open Font License (OFL) v1.1** — https://scripts.sil.org/OFL

## Bundled Artwork & Graphics

- **App illustrations & brand marks** (`app/src/main/res/drawable/ic_equilibre_mark_1798388840240.jpg`, `app/src/main/res/drawable/img_ebm_hero_1798388840456.jpg`)
  - Origin: AI-generated assets created for SteadyPace by the project author
  - License: **CC0 1.0 Universal (Public Domain Dedication)** — https://creativecommons.org/publicdomain/zero/1.0/

## Open-Source Libraries (100 % FOSS Runtime Classpath)

All runtime Android dependencies are strictly open-source (zero Firebase, zero Google Play Services, zero ML Kit, zero telemetry/analytics SDKs):

- **Kotlin Standard Library & Kotlinx Coroutines** — Apache License 2.0
- **AndroidX Core, Lifecycle, Activity Compose, Jetpack Compose & Material 3** — Apache License 2.0
- **AndroidX Room (SQLite local persistence)** — Apache License 2.0
- **AndroidX WorkManager (local reminders & background Health Connect sync)** — Apache License 2.0
- **AndroidX Health Connect Client (`androidx.health.connect:connect-client`)** — Apache License 2.0
- **OkHttp (`com.squareup.okhttp3:okhttp`)** — Apache License 2.0 (used for optional opt-in BYOK AI HTTP requests)
- **Coil Compose (`io.coil-kt:coil-compose` 2.7.0)** — Apache License 2.0
- **Barcode Scanning Integration**: External FOSS Intent (`com.google.zxing.client.android.SCAN`) compatible with ZXing / Binary Eye / SecScanQR (zero proprietary camera SDK bundled).
