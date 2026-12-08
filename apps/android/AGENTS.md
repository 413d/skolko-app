# Skolko App: Currency Converter (Android) — Agent Guide

Read this file fully before making any change. If a task conflicts with it, stop and ask.

## Product

Native Android multi-currency converter.

- The screen shows named **groups** (e.g. "Fiat"). Each group is an ordered list of **rows** (currency code + amount).
- Editing the amount in one row recalculates all other rows of the group instantly.
- Per row: drag handle (reorder), clear (x), currency picker, copy, delete. Per group: add / rename / delete. Button "Add currency".
- Exchange rates are fetched **once per app start** (in the background). After that no network is needed.
- Rates and UI state are cached locally; the app works offline. The time of the last successful rates update is shown (e.g. "08 Dec at 19:34").

## Priorities (in this order)

1. **Cold start speed** (time to first useful frame).
2. **Simplicity and small size**: fewest dependencies, fewest layers.
3. **Correct money math** (see "Money rules").

## Fixed stack — do not substitute

- Kotlin, Coroutines + Flow
- Jetpack Compose + Material 3, single `MainActivity`, Compose compiler via the Kotlin Compose Gradle plugin
- `ViewModel` + `StateFlow`; collect with `collectAsStateWithLifecycle()`
- Manual DI: one `AppContainer` created lazily in `App`. No DI framework.
- No navigation library for now: dialogs and bottom sheets. If real screens are needed, use **Navigation 3** (`androidx.navigation3`), never Navigation 2 / `NavHost`.
- Network: **OkHttp** + **kotlinx.serialization** (JSON)
- Storage: **DataStore (Preferences)** holding one JSON string (kotlinx.serialization)
- Reordering: `sh.calvin.reorderable`
- Build: Gradle Kotlin DSL, version catalog (`gradle/libs.versions.toml`), **KSP** if annotation processing is ever needed
- Tests: JUnit, kotlinx-coroutines-test, Turbine
- Modules: `:app` and `:baselineprofile` (Macrobenchmark + Baseline Profile Gradle plugin)
- `minSdk` 26, `targetSdk`/`compileSdk` = latest stable

Versions: take the latest **stable** release and put it in the version catalog. Never invent or guess a version number; look it up (Android Studio, Maven Central / Google Maven).

## Forbidden

Hilt / Dagger / Koin, Retrofit, Gson / Moshi, Room, SharedPreferences, LiveData, RxJava, XML layouts, Fragments, Accompanist, kapt, `material-icons-extended`, Firebase / analytics / ads / crash SDKs, `GlobalScope`, blocking calls on the main thread, `Double` / `Float` for money.
Adding any new dependency requires a one-line justification and my approval.

## Startup rules

1. `Application.onCreate()` only creates `AppContainer` (lazy fields). No I/O, no network, no SDK init.
2. Create `OkHttpClient` and the DataStore lazily.
3. `MainActivity`: `installSplashScreen()` and `setKeepOnScreenCondition { !uiState.loaded }`. The condition ends as soon as the local snapshot is read from DataStore. Never wait for the network.
4. Render the UI from the cached snapshot first. The rates refresh starts after the first frame (`viewModelScope.launch(Dispatchers.IO)`).
5. Skip the refresh if cached rates are younger than 1 hour. On failure keep the cache, show a non-blocking indicator, no retry loops. Timeouts: 10 s connect / 10 s read. HTTPS only (no cleartext).
6. Release build: `isMinifyEnabled = true`, `isShrinkResources = true`, R8 full mode, a Baseline Profile and a Startup Profile generated from the `:baselineprofile` module.
7. Only the `INTERNET` permission.
8. If a change touches the startup path, run the Macrobenchmark on a physical mid-range device and report cold-start numbers before and after.

## Money rules

- All rates and amounts are `BigDecimal`. Rates are stored as "units of currency X per 1 unit of the base currency" (base rate = 1).
- Conversion: `amount / rate[from] * rate[to]` with `MathContext.DECIMAL64`. Missing or zero rate -> return `null`; the UI shows "—" for that row, no crash.
- Display: up to 4 fraction digits, grouping separators, never scientific notation. Rounding `HALF_UP`, display only (keep full precision in state).
- Input parsing accepts both `.` and `,` as the decimal separator, ignores spaces / NBSP / grouping separators, and tolerates partial input (`""`, `"12."`, `","`).
- Parsing and formatting live in `domain/` and are pure functions with unit tests.

## Package layout (`app/src/main/java/<package>/`)

```
App.kt                    Application, holds AppContainer
AppContainer.kt           lazy singletons: client, store, repository
MainActivity.kt           splash, setContent
data/
  rates/RatesSource.kt        interface
  rates/HttpRatesSource.kt    OkHttp implementation
  rates/RatesDto.kt           @Serializable DTO + mapping
  store/AppStore.kt           DataStore wrapper, load/save AppState
  RatesRepository.kt          cache policy + refresh
domain/
  Converter.kt  AmountParser.kt  AmountFormatter.kt  Models.kt
ui/
  ConverterViewModel.kt  ConverterUiState.kt  ConverterScreen.kt
  components/  CurrencyRow.kt  GroupHeader.kt  CurrencyPickerSheet.kt
  theme/
```

## Key types (start from these)

```kotlin
// domain/Models.kt
data class RatesSnapshot(
    val base: String,                       // e.g. "USD"
    val rates: Map<String, BigDecimal>,     // code -> units per 1 base
    val fetchedAtMillis: Long,
)

@Serializable data class Row(val id: String, val currencyCode: String)
@Serializable data class Group(
    val id: String,
    val name: String,
    val rows: List<Row>,
    val activeRowId: String? = null,        // the row the user typed into
    val activeAmount: String = "",          // raw input text of that row
)
@Serializable data class AppState(
    val groups: List<Group>,
    val selectedGroupId: String,
    val cachedRates: CachedRates? = null,   // serializable mirror of RatesSnapshot
)

// data/rates/RatesSource.kt
interface RatesSource { suspend fun fetchLatest(): RatesSnapshot }

// data/RatesRepository.kt
interface RatesRepository {
    val rates: StateFlow<RatesSnapshot?>    // emits the cached value immediately
    suspend fun refresh(force: Boolean = false): Result<Unit>
}

// domain/Converter.kt
class Converter {
    fun convert(amount: BigDecimal, from: String, to: String, rates: RatesSnapshot): BigDecimal?
}

// ui/ConverterViewModel.kt — public events
fun onAmountChange(rowId: String, text: String)
fun onCurrencyChange(rowId: String, code: String)
fun onAddCurrency(code: String)
fun onRemoveRow(rowId: String)
fun onClearRow(rowId: String)
fun onMoveRow(from: Int, to: Int)
fun onSelectGroup(groupId: String)
fun onAddGroup(name: String)
fun onRenameGroup(groupId: String, name: String)
fun onDeleteGroup(groupId: String)
```

`ConverterUiState` holds ready-to-render strings (formatted by the ViewModel on `Dispatchers.Default`), `loaded`, `ratesUpdatedAtMillis`, `refreshing`, `refreshFailed`. Composables must not do math or formatting.

## Rates source

- Hide the provider behind `RatesSource`; the base URL is a single constant.
- Required currencies include USD, EUR, GEL, TRY, RUB, RSD (more can be added by the user). Before choosing a provider, verify that it covers all of them and read its terms. ECB-based APIs usually do not cover RUB.
- Parse with `ignoreUnknownKeys = true`. Reject a response with an empty rate map or without the base currency.

## Compose performance

- `LazyColumn` with `key = row.id`; immutable / stable UI models; hoist state; no heavy work in composition.
- Small, stateless row composable; only the changed text should recompose while typing.

## Definition of done

After every change run:

```
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

- Unit tests are mandatory for `Converter`, `AmountParser`, `AmountFormatter`, reorder logic, and the repository cache policy (use a fake `RatesSource` and a fake store).
- Small, focused changes. No refactors outside the task. No unused code or dependencies.
- If anything in this file is unclear or conflicts with the task, ask before coding.
