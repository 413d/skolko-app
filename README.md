# Skolko

[![Android CI](https://github.com/413d/skolko-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/413d/skolko-app/actions/workflows/android-ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/413d/skolko-app?label=android)](https://github.com/413d/skolko-app/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-stone)](LICENSE)

> The only currency converter you'll ever need — native clients monorepo.

Skolko is an offline-first, minimalist multi-currency converter built for instant cold start and exact decimal math. This repository hosts the native clients (starting with Android), alongside the companion Web PWA at [`413d/skolko`](https://github.com/413d/skolko).

## Highlights

- **Cold-start speed first** — renders immediately from local DataStore cache; the splash screen never waits on network requests.
- **Offline-first with primary + fallback rates** — refreshes at most once per hour in the background via configurable HTTPS endpoints (`EXCHANGE_RATES_API_URL` and optional `EXCHANGE_RATES_FALLBACK_API_URL`).
- **Exact decimal math** — `BigDecimal` (`MathContext.DECIMAL64`) end-to-end across 664+ fiat & crypto currencies; zero binary floating-point rounding bugs.
- **Named currency groups** — organize sets of currencies (e.g. *Fiat*, *Trip*, *Crypto*), drag to reorder, search by code or currency name, and copy formatted amounts in one tap.
- **Minimalist stone monochrome UI** — `#0C0A09` dark / `#FFFFFF` light palette, hairline borders, tabular monospace numerals (`tnum`), and a System / Light / Dark theme toggle.
- **Privacy & FOSS hygiene** — ~1.7 MB R8-minified APK, `INTERNET` permission only, zero analytics/telemetry/ads/crash SDKs, and Google Play `dependenciesInfo` metadata blob disabled for F-Droid / IzzyOnDroid compatibility.

## Installation (Android)

### GitHub Releases

Download `skolko-android-vX.Y.Z.apk` from [GitHub Releases](https://github.com/413d/skolko-app/releases) (`minSdk 26` / Android 8.0+).

### Obtainium

For automatic updates without Google Play, add `https://github.com/413d/skolko-app` in [Obtainium](https://github.com/ImranR98/Obtainium) with:

- **APK asset filter**: `skolko-android-v.*\.apk`

### Verifying Releases

Every release publishes a SHA-256 checksum file (`SHA256SUMS.txt`) and a GitHub SLSA Build Provenance attestation.

1. **SHA-256 checksum**:
   ```bash
   shasum -a 256 -c SHA256SUMS.txt
   ```
2. **GitHub SLSA Build Provenance** (requires [GitHub CLI](https://cli.github.com/)):
   ```bash
   gh attestation verify skolko-android-vX.Y.Z.apk --repo 413d/skolko-app
   ```
3. **APK signing certificate inspection** (requires Android SDK `apksigner`):
   ```bash
   apksigner verify --print-certs skolko-android-vX.Y.Z.apk
   ```

## Repository Layout

- `apps/android/` — Native Android client (Kotlin, Jetpack Compose, self-contained Gradle project)
- `apps/ios/` — Reserved for future native Swift/SwiftUI iOS client
- `apps/desktop/` — Reserved for future native Tauri desktop client
- `.github/workflows/` — Platform-scoped CI and signed release workflows

## Building from Source (Android)

**Prerequisites**: JDK 21 and Android SDK (`platforms;android-37.2`, `build-tools;37.0.0`).

```bash
git clone https://github.com/413d/skolko-app.git
cd skolko-app/apps/android
cp .env.example .env   # set EXCHANGE_RATES_API_URL to your HTTPS rates endpoint
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Exchange-rate endpoints are resolved at build time from environment variables, Gradle properties, `.env.local`, or `.env` (never hardcoded in Kotlin source or CI workflows):

- `EXCHANGE_RATES_API_URL` *(required, `https://`)* — primary JSON exchange-rates endpoint.
- `EXCHANGE_RATES_FALLBACK_API_URL` *(optional, `https://`)* — single fallback endpoint used if the primary request fails.

The parser accepts nested data (`{ "data": { "currency", "rates" } }`), standard (`{ "base", "rates" }`), keyed (`{ "usd": { ... } }`), and flat numeric JSON rate maps.

## Contributing, Security & License

- Contributing guide: [`CONTRIBUTING.md`](CONTRIBUTING.md)
- Security policy & vulnerability reporting: [`SECURITY.md`](SECURITY.md)
- License: [`LICENSE`](LICENSE) (MIT)
