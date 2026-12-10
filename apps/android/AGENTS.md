# Skolko App: Currency Converter (Android) — Agent Guide

Read this file fully before making any change. If a proposed change conflicts with it, open an issue to discuss it with the maintainers first.

## Product

Native Android multi-currency converter (`applicationId = "app.skolko"`).

- The screen shows named **groups** (default `"Fiat"` with `USD` and `EUR`). Each group is an ordered list of **rows** (currency code + amount).
- Editing the amount in one row recalculates all other rows of the group instantly.
- Per row: tonal card, long-press to reorder, clear (`×` while focused), currency picker (`ModalBottomSheet`), swipe-right to copy (`<formatted> <CODE>`), swipe-left to remove (with `Snackbar` + Undo). Per group: pill chips + `GroupActionsSheet` (`ModalBottomSheet`) to add / rename / delete (cannot delete the last remaining group). Floating pill button `"Add currency"` (hidden while keyboard is open).
- Top bar supports cycling theme (`SYSTEM` → `LIGHT` → `DARK`).
- Exchange rates are fetched **once per app start** (in the background, skipped if cache is `< 1h` old unless manually retried). After that no network is needed.
- Rates and UI state are cached locally; the app works offline. The time of the last successful rates update is shown (e.g. `"08 Dec at 19:34"` or `"08 Dec 2025 at 19:34"` across years).
- Home screen widget (`CurrencyPairsWidgetProvider`): displays 1–5 manually selected currency pairs (defaults: `USD → EUR`, `BTC → USD`, `ETH → USD`) reading from the shared local rates cache with zero periodic background updates (`updatePeriodMillis = 0`), auto-syncing whenever the app updates cached rates, plus an inline manual refresh button and Compose `WidgetConfigActivity`.

## Priorities (in this order)

1. **Cold start speed** (time to first useful frame).
2. **Simplicity and small size**: fewest dependencies, fewest layers.
3. **Correct money math** (see "Money rules").

## Fixed stack — do not substitute

- Kotlin `2.5.0`, Coroutines + Flow
- AGP `9.5.3` with built-in Kotlin (do **not** apply `org.jetbrains.kotlin.android`), Gradle `9.9.3`
- `minSdk = 26`, `compileSdk = 37`, `compileSdkMinor = 2` (required by Compose BOM `2026.12.00`), `targetSdk = 37`
- Jetpack Compose BOM `2026.12.00` + Material 3, single `MainActivity`, Kotlin Compose & Serialization plugins
- `ViewModel` + `StateFlow`; collect with `collectAsStateWithLifecycle()`
- Manual DI: one `AppContainer` created lazily in `App`. No DI framework.
- No navigation library for v1: dialogs and `ModalBottomSheet`. If real screens are ever needed, use **Navigation 3** (`androidx.navigation3`), never Navigation 2 / `NavHost`.
- Network: **OkHttp** + **kotlinx.serialization** (`JsonElement`)
- Storage: **DataStore (Preferences)** (`skolko_prefs`) holding three JSON keys (`ui_state`, `cached_rates`, and `widget_configs`) serialized via `kotlinx.serialization`
- Reordering: `sh.calvin.reorderable`
- Build: Gradle Kotlin DSL, version catalog (`gradle/libs.versions.toml`), **KSP** if annotation processing is ever needed
- Tests: JUnit 4, `kotlinx-coroutines-test`, Turbine
- Modules: `:app` and `:baselineprofile` (Macrobenchmark + Baseline Profile Gradle plugin)

Versions live in `apps/android/gradle/libs.versions.toml`. Never invent or guess a version number; verify against Maven Central / Google Maven.

## Forbidden

Hilt / Dagger / Koin, Retrofit, Gson / Moshi, Room, SharedPreferences, LiveData, RxJava, XML layouts (except the single `res/layout/widget_currency_pairs.xml` required for native `RemoteViews`), Fragments, Accompanist, kapt, `material-icons-extended`, Firebase / analytics / ads / crash SDKs, `GlobalScope`, blocking calls on the main thread, `Double` / `Float` for money.
Adding any new dependency requires a one-line justification and maintainer approval in an issue or pull request.

## Startup rules

1. `App.onCreate()` only creates `AppContainer` (`by lazy` fields). No I/O, no network, no SDK init.
2. Create `OkHttpClient` and DataStore lazily.
3. `MainActivity`: `installSplashScreen()` and `setKeepOnScreenCondition { !viewModel.uiState.value.loaded }`. The condition ends as soon as the local snapshot is read from DataStore. Never wait for the network.
4. Render the UI from the cached snapshot first. The rates refresh starts in the background on `Dispatchers.IO`.
5. Skip the refresh if cached rates are younger than 1 hour (`< 3_600_000L` ms) unless `force = true`. On failure keep the cache, show a non-blocking indicator (`Offline · Retry`), no retry loops. Timeouts: 10 s connect / 10 s read, `retryOnConnectionFailure = false`. HTTPS only (`usesCleartextTraffic="false"`).
6. Release build: `isMinifyEnabled = true`, `isShrinkResources = true`, R8 full mode, Baseline Profile and Startup Profile wiring from `:baselineprofile` (`automaticGenerationDuringBuild = false`, `dexLayoutOptimization = true`).
7. Only the `INTERNET` permission. `dependenciesInfo` is disabled (`includeInApk` / `includeInBundle` = `false`) so the APK carries no Google-encrypted dependency blob, keeping builds FOSS- and F-Droid-friendly.

## Money rules

- All rates and amounts are `BigDecimal`. Rates are stored as "units of currency X per 1 unit of the base currency" (base rate = 1).
- Conversion: `(amount / rate[from]) * rate[to]` using `MathContext.DECIMAL64`. Missing or non-positive rate -> return `null`; the UI shows `"—"` for that row, no crash.
- Display: up to 4 fraction digits, grouping separators, never scientific notation (`toPlainString()`). Rounding `HALF_UP`, display only (keep full raw input precision in active state).
- Input parsing accepts both `.` and `,` as the decimal separator, ignores spaces / NBSP / grouping separators, and tolerates partial input (`""`, `"12."`, `","`).
- Parsing, formatting, conversion, group validation, and date formatting live in `domain/` and are pure functions with unit tests.

## Package layout (`app/src/main/java/app/skolko/`)

```
App.kt                              Application, holds lazy AppContainer
AppContainer.kt                     lazy singletons: client, store, repository, converter
MainActivity.kt                     splash, edge-to-edge, SkolkoTheme, ConverterScreen
data/
  RatesRepository.kt                cache policy (< 1h) + Mutex-guarded refresh
  rates/RatesSource.kt              interface
  rates/HttpRatesSource.kt          OkHttp implementation (HTTPS-only)
  rates/FallbackRatesSource.kt      primary -> single fallback wrapper (rethrows CancellationException)
  rates/RatesParser.kt              unified JsonElement parser (nested data, base+rates, keyed-base & flat maps)
  store/AppStore.kt                 DataStore Preferences wrapper (ui_state + cached_rates + widget_configs)
  store/StoredModels.kt             @Serializable storage DTOs + mappers
domain/
  Models.kt  Converter.kt  AmountParser.kt  AmountFormatter.kt
  GroupValidator.kt  RatesDateFormatter.kt  WidgetModels.kt  WidgetPairsFormatter.kt
ui/
  ConverterUiState.kt  ConverterViewModel.kt  ConverterScreen.kt
  components/  SkolkoTopBar.kt  GroupStrip.kt  GroupActionsSheet.kt  GroupDialogs.kt
               CurrencyDisplayNames.kt  CurrencyRowItem.kt  CurrencyPickerSheet.kt
  theme/       Theme.kt
widget/
  CurrencyPairsWidgetProvider.kt    native AppWidgetProvider (onUpdate, onAppWidgetOptionsChanged, onDeleted)
  WidgetRefreshReceiver.kt          non-exported BroadcastReceiver for manual widget refresh
  CurrencyPairsWidgetUpdater.kt     WidgetRenderStateBuilder + RemoteViews binder + bounded exclusive refresh
  WidgetConfigActivity.kt           Compose host for ACTION_APPWIDGET_CONFIGURE
  WidgetConfigScreen.kt             1–5 pair editor reusing SkolkoTheme & CurrencyPickerSheet
  WidgetConfigViewModel.kt          pair editing, validation, and empty-cache initial rates load
```

## Environment & Rates Source

- Never hardcode exchange-rate URLs in Kotlin source, `.env.example`, or GitHub Actions workflows.
- `app/build.gradle.kts` resolves `EXCHANGE_RATES_API_URL` (required `https://`) and `EXCHANGE_RATES_FALLBACK_API_URL` (optional `https://`) in priority order: OS env → Gradle property → `.env.local` → `.env`, and emits `BuildConfig.RATES_API_URL` and `BuildConfig.RATES_FALLBACK_API_URL`.
- Copy `apps/android/.env.example` to `apps/android/.env` and configure `EXCHANGE_RATES_API_URL` for local development.
- `FallbackRatesSource` tries `primary` once and falls back once to `fallback` when configured and primary fails (`CancellationException` is always rethrown).
- `RatesParser` accepts nested data `{ "data": { "currency": "USD", "rates": { ... } } }`, standard `{ "base": "USD", "rates": { ... } }` (or `"currency"`), keyed-base `{ "usd": { ... } }`, and top-level flat `{ "USD": 1, "EUR": 0.92, ... }` payloads, dropping malformed/non-positive entries and rejecting empty maps or missing base currency.

## Release Signing & GitHub Actions

- `.github/workflows/android-ci.yml`: runs `:app:assembleDebug :app:assembleRelease :app:lintDebug :app:testDebugUnitTest :baselineprofile:assemble` on PRs/pushes touching `apps/android/**` using GitHub repository variables (`vars.EXCHANGE_RATES_API_URL` / `vars.EXCHANGE_RATES_FALLBACK_API_URL`).
- `.github/workflows/android-release.yml`: builds signed release APK on `android-v*` tags or `workflow_dispatch`, computes `SHA256SUMS.txt`, and publishes a GitHub Release.
- Required GitHub configuration:
  - Repository variables (CI & releases): `EXCHANGE_RATES_API_URL` (and optional `EXCHANGE_RATES_FALLBACK_API_URL`)
  - Repository secrets (releases): `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`

## Definition of done

After every change run (inside `apps/android/`):

```bash
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

For release/R8 changes also run:

```bash
./gradlew :app:assembleRelease :baselineprofile:assemble
```

- Unit tests are mandatory for `domain/`, `RatesParser`, `FallbackRatesSource`, `AppStore`, `RatesRepository`, and `ConverterViewModel` (with fake `RatesSource` / `AppStore` / `RatesRepository`).
- Small, focused changes. No refactors outside the task. No unused code or dependencies.
