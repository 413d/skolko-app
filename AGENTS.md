# Skolko App Monorepo — Agent Guide

Skolko is a native client monorepo for the Skolko multi-currency converter.

## Repository Layout

- `apps/android/` — Native Android app (Kotlin, Jetpack Compose, self-contained Gradle root). Read `apps/android/AGENTS.md` before modifying Android code.
- `apps/ios/` — Reserved for future native Swift/SwiftUI iOS app.
- `apps/desktop/` — Reserved for future native Tauri desktop app.
- `.github/workflows/` — Platform-scoped CI and release workflows.

Each app under `apps/<platform>/` is self-contained with its own build tool, dependencies, and `AGENTS.md`. Do **not** introduce shared cross-platform runtime frameworks (e.g. KMP, React Native, Flutter) unless explicitly requested.

## Shared Product Invariants

1. **Cold-start speed first**: Always render immediately from local persistent cache before any network request runs. Never block startup on exchange-rate fetches.
2. **Offline-first with primary + fallback rates**: Exchange-rate API URLs are environment-configured (never hardcoded in source) and refreshed at most once per 1 hour on startup, with single-fallback support when configured.
3. **Exact decimal math**: Never use binary floating point (`Double`/`Float`) for amounts or rates; use arbitrary-precision decimals (`BigDecimal` on Android, `Decimal` on Swift, etc.).
4. **Minimalist monochrome Skolko identity**: Stone monochrome palette (`#0C0A09` dark / `#FFFFFF` light), hairline borders, tabular monospace numerals (`tnum`), zero telemetry/analytics/ads.

## Release Tag Conventions

- Android: `android-vX.Y.Z` (triggers `.github/workflows/android-release.yml`)
- Future iOS: `ios-vX.Y.Z`
- Future Desktop: `desktop-vX.Y.Z`
