# Contributing to Skolko

Thanks for helping out. Skolko is a tiny, fast, offline-first currency converter — every change should keep it that way.

## Before opening a pull request

- Open an issue first for larger changes or for any new dependency. Skolko prioritizes a tiny APK size and cold-start speed, so each dependency needs a one-line justification and maintainer approval in an issue or pull request.
- Keep pull requests small and focused: one change per PR, no refactors outside the task.

## Development setup (Android)

1. Install JDK 21 and the Android SDK (`platforms;android-37.2`, `build-tools;37.0.0`).
2. Copy `apps/android/.env.example` to `apps/android/.env` and adjust the exchange-rate API URLs if needed. Never commit `.env`, `local.properties`, or `keystore.properties` — they are git-ignored and may contain secrets.

## Required checks before submitting

```bash
cd apps/android
./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug :app:testDebugUnitTest :baselineprofile:assemble
```

## Core product & engineering invariants

- **Cold-start speed first**: zero I/O or network init in `App.onCreate()`; never block the splash screen on network.
- **Exact decimal math**: `BigDecimal`, never `Double`/`Float` for amounts or rates.
- **Offline-first, HTTPS-only rates**: `usesCleartextTraffic="false"`, `INTERNET` permission only, no hardcoded API URLs (they come from the build environment).
- **Minimalist stone monochrome identity**: zero analytics, telemetry, ads, or proprietary SDKs.
- **Unit tests** for domain math, parsing/formatting, persistence, repository cache policy, and ViewModel state transitions.

Detailed architectural rules for the repository and the Android app live in [`AGENTS.md`](AGENTS.md) and [`apps/android/AGENTS.md`](apps/android/AGENTS.md). They are written for coding agents but are just as useful for human contributors.
