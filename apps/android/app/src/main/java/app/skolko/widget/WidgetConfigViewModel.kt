package app.skolko.widget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.skolko.AppContainer
import app.skolko.data.RatesRepository
import app.skolko.data.store.AppStore
import app.skolko.domain.Converter
import app.skolko.domain.CurrencyPair
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.ThemeMode
import app.skolko.domain.WidgetConfig
import app.skolko.domain.WidgetConfigValidator
import app.skolko.domain.WidgetPairsFormatter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class EditablePairUi(
    val index: Int,
    val from: String,
    val to: String,
    val ratePreview: String,
    val isDuplicate: Boolean,
)

data class WidgetConfigUiState(
    val loaded: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pairs: List<EditablePairUi> = emptyList(),
    val availableCurrencies: List<String> = emptyList(),
    val canAddPair: Boolean = false,
    val canRemovePair: Boolean = false,
    val canSave: Boolean = false,
    val hasDuplicates: Boolean = false,
    val loadingRates: Boolean = false,
    val ratesLoadFailed: Boolean = false,
    val saving: Boolean = false,
)

class WidgetConfigViewModel(
    private val appWidgetId: Int,
    private val appStore: AppStore,
    private val ratesRepository: RatesRepository,
    private val converter: Converter,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val localeProvider: () -> Locale = { Locale.getDefault() },
) : ViewModel() {

    private data class LocalState(
        val loaded: Boolean = false,
        val themeMode: ThemeMode = ThemeMode.SYSTEM,
        val pairs: List<CurrencyPair> = emptyList(),
        val loadingRates: Boolean = false,
        val ratesLoadFailed: Boolean = false,
        val saving: Boolean = false,
        val isNewWidget: Boolean = true,
        val userEdited: Boolean = false,
    )

    private val localState = MutableStateFlow(LocalState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<WidgetConfigUiState> = combine(
        localState,
        ratesRepository.rates,
    ) { local, rates ->
        projectUiState(local, rates)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = WidgetConfigUiState(loaded = false),
    )

    init {
        viewModelScope.launch {
            val (initial, existingConfig) = withContext(ioDispatcher) {
                val snap = appStore.loadInitial()
                val existing = appStore.loadWidgetConfig(appWidgetId)
                snap to existing
            }
            ratesRepository.seed(initial.cachedRates)
            val currentRates = ratesRepository.rates.value
            val initialPairs = existingConfig?.pairs
                ?: WidgetConfigValidator.defaultPairs(currentRates?.sortedCodes.orEmpty())
            localState.value = LocalState(
                loaded = true,
                themeMode = initial.uiData.themeMode,
                pairs = initialPairs,
                isNewWidget = existingConfig == null,
            )
            if (currentRates == null) {
                triggerRatesRefresh(force = false)
            }
        }
    }

    fun onUpdateFrom(index: Int, code: String) {
        val normalized = code.trim().uppercase(Locale.ROOT)
        if (normalized.isEmpty()) return
        mutatePairs { pairs ->
            if (index !in pairs.indices) return@mutatePairs pairs
            val current = pairs[index]
            if (normalized == current.to || normalized == current.from) return@mutatePairs pairs
            pairs.toMutableList().apply { this[index] = current.copy(from = normalized) }
        }
    }

    fun onUpdateTo(index: Int, code: String) {
        val normalized = code.trim().uppercase(Locale.ROOT)
        if (normalized.isEmpty()) return
        mutatePairs { pairs ->
            if (index !in pairs.indices) return@mutatePairs pairs
            val current = pairs[index]
            if (normalized == current.from || normalized == current.to) return@mutatePairs pairs
            pairs.toMutableList().apply { this[index] = current.copy(to = normalized) }
        }
    }

    fun onSwapPair(index: Int) {
        mutatePairs { pairs ->
            if (index !in pairs.indices) return@mutatePairs pairs
            val current = pairs[index]
            pairs.toMutableList().apply {
                this[index] = CurrencyPair(from = current.to, to = current.from)
            }
        }
    }

    fun onAddPair() {
        val available = ratesRepository.rates.value?.sortedCodes.orEmpty()
        mutatePairs { pairs ->
            val next = WidgetConfigValidator.nextAvailablePair(pairs, available) ?: return@mutatePairs pairs
            pairs + next
        }
    }

    fun onRemovePair(index: Int) {
        mutatePairs { pairs ->
            if (pairs.size <= WidgetConfig.MIN_PAIRS || index !in pairs.indices) return@mutatePairs pairs
            pairs.toMutableList().apply { removeAt(index) }
        }
    }

    fun onRetryRates() {
        triggerRatesRefresh(force = true)
    }

    fun save(onSaved: () -> Unit) {
        val current = localState.value
        val hasAvailableCurrencies = ratesRepository.rates.value?.sortedCodes?.isNotEmpty() == true
        val blockedByEmptyRates = !hasAvailableCurrencies && (current.loadingRates || current.ratesLoadFailed)
        if (!current.loaded || current.saving || blockedByEmptyRates || !WidgetConfigValidator.isValid(current.pairs)) return
        val config = WidgetConfig(pairs = WidgetConfigValidator.sanitize(current.pairs))
        if (config.pairs.size != current.pairs.size) return

        localState.value = current.copy(saving = true)
        viewModelScope.launch {
            withContext(ioDispatcher) {
                appStore.saveWidgetConfig(appWidgetId, config)
            }
            localState.value = localState.value.copy(saving = false)
            onSaved()
        }
    }

    private fun triggerRatesRefresh(force: Boolean) {
        if (refreshJob?.isActive == true && !force) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            localState.value = localState.value.copy(loadingRates = true, ratesLoadFailed = false)
            val result = withContext(ioDispatcher) { ratesRepository.refresh(force = force) }
            val fetchedRates = ratesRepository.rates.value
            val current = localState.value
            val refreshedPairs = if (result.isSuccess && current.isNewWidget && !current.userEdited && fetchedRates != null) {
                WidgetConfigValidator.defaultPairs(fetchedRates.sortedCodes)
            } else {
                current.pairs
            }
            localState.value = current.copy(
                pairs = refreshedPairs,
                loadingRates = false,
                ratesLoadFailed = result.isFailure,
            )
        }
    }

    private inline fun mutatePairs(transform: (List<CurrencyPair>) -> List<CurrencyPair>) {
        val current = localState.value
        if (!current.loaded || current.saving) return
        val next = transform(current.pairs)
        if (next == current.pairs) return
        localState.value = current.copy(pairs = next, userEdited = true)
    }

    private fun projectUiState(
        local: LocalState,
        rates: RatesSnapshot?,
    ): WidgetConfigUiState {
        if (!local.loaded) return WidgetConfigUiState(loaded = false)

        val duplicates = WidgetConfigValidator.duplicateIndices(local.pairs)
        val formattedRows = WidgetPairsFormatter.buildRows(
            pairs = local.pairs,
            rates = rates,
            converter = converter,
            locale = localeProvider(),
        )
        val editablePairs = formattedRows.mapIndexed { index, row ->
            EditablePairUi(
                index = index,
                from = row.from,
                to = row.to,
                ratePreview = row.formattedRate,
                isDuplicate = index in duplicates,
            )
        }
        val availableCurrencies = rates?.sortedCodes.orEmpty()
        val blockedByEmptyRates = availableCurrencies.isEmpty() && (local.loadingRates || local.ratesLoadFailed)
        val canAdd = local.pairs.size < WidgetConfig.MAX_PAIRS &&
            WidgetConfigValidator.nextAvailablePair(local.pairs, availableCurrencies) != null

        return WidgetConfigUiState(
            loaded = true,
            themeMode = local.themeMode,
            pairs = editablePairs,
            availableCurrencies = availableCurrencies,
            canAddPair = canAdd,
            canRemovePair = local.pairs.size > WidgetConfig.MIN_PAIRS,
            canSave = !blockedByEmptyRates && WidgetConfigValidator.isValid(local.pairs) && !local.saving,
            hasDuplicates = duplicates.isNotEmpty(),
            loadingRates = local.loadingRates,
            ratesLoadFailed = local.ratesLoadFailed,
            saving = local.saving,
        )
    }

    class Factory(
        private val container: AppContainer,
        private val appWidgetId: Int,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(WidgetConfigViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return WidgetConfigViewModel(
                appWidgetId = appWidgetId,
                appStore = container.appStore,
                ratesRepository = container.ratesRepository,
                converter = container.converter,
            ) as T
        }
    }
}
