package app.skolko.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.skolko.AppContainer
import app.skolko.data.RatesRepository
import app.skolko.data.store.AppStore
import app.skolko.domain.AmountFormatter
import app.skolko.domain.AmountParser
import app.skolko.domain.AppUiData
import app.skolko.domain.Converter
import app.skolko.domain.CurrencyGroup
import app.skolko.domain.CurrencyRow
import app.skolko.domain.GroupNameResult
import app.skolko.domain.GroupValidator
import app.skolko.domain.RatesDateFormatter
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.ThemeMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

class ConverterViewModel(
    private val appStore: AppStore,
    private val ratesRepository: RatesRepository,
    private val converter: Converter,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val localeProvider: () -> Locale = { Locale.getDefault() },
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    private data class RefreshStatus(
        val refreshing: Boolean = false,
        val failed: Boolean = false,
    )

    private val appData = MutableStateFlow<AppUiData?>(null)
    private val refreshStatus = MutableStateFlow(RefreshStatus())
    private val saveMutex = Mutex()
    private val pendingSave = AtomicReference<AppUiData?>(null)
    private var debouncedSaveJob: Job? = null
    private var refreshJob: Job? = null

    val uiState: StateFlow<ConverterUiState> = combine(
        appData,
        ratesRepository.rates,
        refreshStatus,
    ) { data, rates, refresh ->
        if (data == null) {
            ConverterUiState(loaded = false)
        } else {
            projectUiState(data, rates, refresh)
        }
    }
        .flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ConverterUiState(loaded = false),
        )

    init {
        viewModelScope.launch {
            val initial = withContext(ioDispatcher) { appStore.loadInitial() }
            ratesRepository.seed(initial.cachedRates)
            appData.value = initial.uiData
            triggerRefresh(force = false)
        }
    }

    fun onAmountChange(rowId: String, text: String) {
        updateSelectedGroup(persist = PersistMode.DEBOUNCED) { group ->
            if (group.rows.none { it.id == rowId }) {
                group
            } else {
                val previous = if (group.activeRowId == rowId) group.activeAmount else ""
                val sanitized = AmountParser.sanitizeInteractiveInput(text, previous)
                group.copy(activeRowId = rowId, activeAmount = sanitized)
            }
        }
    }

    fun onClearRow(rowId: String) {
        updateSelectedGroup(persist = PersistMode.IMMEDIATE) { group ->
            if (group.rows.none { it.id == rowId }) {
                group
            } else {
                group.copy(activeRowId = rowId, activeAmount = "")
            }
        }
    }

    fun onCurrencyChange(rowId: String, code: String) {
        val normalized = code.trim().uppercase(Locale.ROOT)
        if (normalized.isEmpty()) return
        updateSelectedGroup(persist = PersistMode.IMMEDIATE) { group ->
            if (group.rows.any { it.id != rowId && it.currencyCode == normalized }) {
                group
            } else {
                val updatedRows = group.rows.map { row ->
                    if (row.id == rowId) row.copy(currencyCode = normalized) else row
                }
                group.copy(rows = updatedRows)
            }
        }
    }

    fun onAddCurrency(code: String) {
        val normalized = code.trim().uppercase(Locale.ROOT)
        if (normalized.isEmpty()) return
        updateSelectedGroup(persist = PersistMode.IMMEDIATE) { group ->
            if (group.rows.any { it.currencyCode == normalized }) {
                group
            } else {
                val newRow = CurrencyRow(id = newId(), currencyCode = normalized)
                group.copy(rows = group.rows + newRow)
            }
        }
    }

    fun onRemoveRow(rowId: String): DeletedRowSnapshot? {
        var snapshot: DeletedRowSnapshot? = null
        updateSelectedGroup(persist = PersistMode.IMMEDIATE) { group ->
            val index = group.rows.indexOfFirst { it.id == rowId }
            if (index < 0) {
                group
            } else {
                val removedRow = group.rows[index]
                val wasActive = group.activeRowId == rowId
                snapshot = DeletedRowSnapshot(
                    groupId = group.id,
                    row = removedRow,
                    index = index,
                    wasActive = wasActive,
                    previousActiveAmount = if (wasActive) group.activeAmount else "",
                )
                val updatedRows = group.rows.toMutableList().apply { removeAt(index) }
                if (wasActive) {
                    group.copy(rows = updatedRows, activeRowId = null, activeAmount = "")
                } else {
                    group.copy(rows = updatedRows)
                }
            }
        }
        return snapshot
    }

    fun onRestoreRow(snapshot: DeletedRowSnapshot) {
        val current = appData.value ?: return
        var changed = false
        val updatedGroups = current.groups.map { group ->
            if (group.id != snapshot.groupId) {
                group
            } else if (group.rows.any { it.currencyCode == snapshot.row.currencyCode || it.id == snapshot.row.id }) {
                group
            } else {
                val insertAt = snapshot.index.coerceIn(0, group.rows.size)
                val updatedRows = group.rows.toMutableList().apply { add(insertAt, snapshot.row) }
                val shouldRestoreActive = snapshot.wasActive &&
                    group.activeRowId == null &&
                    group.activeAmount.isEmpty()
                changed = true
                if (shouldRestoreActive) {
                    group.copy(
                        rows = updatedRows,
                        activeRowId = snapshot.row.id,
                        activeAmount = snapshot.previousActiveAmount,
                    )
                } else {
                    group.copy(rows = updatedRows)
                }
            }
        }
        if (!changed) return
        updateAppData(current.copy(groups = updatedGroups), PersistMode.IMMEDIATE)
    }

    fun onMoveRow(from: Int, to: Int) {
        updateSelectedGroup(persist = PersistMode.DEBOUNCED) { group ->
            if (from !in group.rows.indices || to !in group.rows.indices || from == to) {
                group
            } else {
                val mutable = group.rows.toMutableList()
                val moved = mutable.removeAt(from)
                mutable.add(to, moved)
                group.copy(rows = mutable)
            }
        }
    }

    fun onSelectGroup(groupId: String) {
        val current = appData.value ?: return
        if (current.selectedGroupId == groupId || current.groups.none { it.id == groupId }) return
        updateAppData(current.copy(selectedGroupId = groupId), PersistMode.IMMEDIATE)
    }

    fun onAddGroup(rawName: String): GroupNameResult {
        val current = appData.value ?: return GroupNameResult.Invalid("Not ready yet.")
        val result = GroupValidator.validate(rawName, current.groups)
        if (result is GroupNameResult.Valid) {
            val usdRow = CurrencyRow(id = newId(), currencyCode = "USD")
            val eurRow = CurrencyRow(id = newId(), currencyCode = "EUR")
            val newGroup = CurrencyGroup(
                id = newId(),
                name = result.name,
                rows = listOf(usdRow, eurRow),
                activeRowId = usdRow.id,
                activeAmount = "",
            )
            updateAppData(
                current.copy(
                    groups = current.groups + newGroup,
                    selectedGroupId = newGroup.id,
                ),
                PersistMode.IMMEDIATE,
            )
        }
        return result
    }

    fun onRenameGroup(groupId: String, rawName: String): GroupNameResult {
        val current = appData.value ?: return GroupNameResult.Invalid("Not ready yet.")
        val result = GroupValidator.validate(rawName, current.groups, editingGroupId = groupId)
        if (result is GroupNameResult.Valid) {
            val updated = current.groups.map { group ->
                if (group.id == groupId) group.copy(name = result.name) else group
            }
            updateAppData(current.copy(groups = updated), PersistMode.IMMEDIATE)
        }
        return result
    }

    fun onDeleteGroup(groupId: String) {
        val current = appData.value ?: return
        if (current.groups.size <= 1) return
        val remaining = current.groups.filterNot { it.id == groupId }
        if (remaining.size == current.groups.size) return
        val nextSelected = if (current.selectedGroupId == groupId) {
            remaining.first().id
        } else {
            current.selectedGroupId
        }
        updateAppData(
            current.copy(groups = remaining, selectedGroupId = nextSelected),
            PersistMode.IMMEDIATE,
        )
    }

    fun onCycleThemeMode() {
        val current = appData.value ?: return
        val next = when (current.themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
        }
        updateAppData(current.copy(themeMode = next), PersistMode.IMMEDIATE)
    }

    fun onRetryRefresh() {
        triggerRefresh(force = true)
    }

    fun flushPendingSave() {
        if (pendingSave.get() == null) return
        debouncedSaveJob?.cancel()
        debouncedSaveJob = viewModelScope.launch {
            drainPendingSaves()
        }
    }

    private fun triggerRefresh(force: Boolean) {
        if (refreshJob?.isActive == true && !force) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            refreshStatus.value = RefreshStatus(refreshing = true, failed = false)
            val result = withContext(ioDispatcher) { ratesRepository.refresh(force = force) }
            refreshStatus.value = RefreshStatus(
                refreshing = false,
                failed = result.isFailure,
            )
        }
    }

    private enum class PersistMode {
        IMMEDIATE,
        DEBOUNCED,
    }

    private inline fun updateSelectedGroup(
        persist: PersistMode,
        transform: (CurrencyGroup) -> CurrencyGroup,
    ) {
        val current = appData.value ?: return
        var changed = false
        val updatedGroups = current.groups.map { group ->
            if (group.id == current.selectedGroupId) {
                val next = transform(group)
                if (next != group) changed = true
                next
            } else {
                group
            }
        }
        if (!changed) return
        updateAppData(current.copy(groups = updatedGroups), persist)
    }

    private fun updateAppData(next: AppUiData, persist: PersistMode) {
        appData.value = next
        pendingSave.set(next)
        debouncedSaveJob?.cancel()
        debouncedSaveJob = viewModelScope.launch {
            if (persist == PersistMode.DEBOUNCED) {
                delay(SAVE_DEBOUNCE_MS)
            }
            drainPendingSaves()
        }
    }

    private suspend fun drainPendingSaves() {
        withContext(NonCancellable) {
            saveMutex.withLock {
                while (true) {
                    val target = pendingSave.get() ?: break
                    withContext(ioDispatcher) {
                        appStore.saveUiState(target)
                    }
                    if (pendingSave.compareAndSet(target, null)) {
                        break
                    }
                }
            }
        }
    }

    private fun projectUiState(
        data: AppUiData,
        rates: RatesSnapshot?,
        refresh: RefreshStatus,
    ): ConverterUiState {
        val selectedGroup = data.groups.firstOrNull { it.id == data.selectedGroupId }
            ?: data.groups.first()
        val activeRow = selectedGroup.rows.firstOrNull { it.id == selectedGroup.activeRowId }
        val parsedActiveAmount = if (selectedGroup.activeAmount.isNotEmpty()) {
            AmountParser.parse(selectedGroup.activeAmount)
        } else {
            null
        }
        val locale = localeProvider()

        val rowUi = selectedGroup.rows.map { row ->
            val isActive = row.id == selectedGroup.activeRowId
            val rate = rates?.rates?.get(row.currencyCode)
            val isRateMissing = rates != null && (rate == null || rate <= BigDecimal.ZERO)

            val display: String
            val edit: String
            val clipboard: String?
            when {
                isActive -> {
                    display = selectedGroup.activeAmount
                    edit = selectedGroup.activeAmount
                    clipboard = parsedActiveAmount?.let {
                        AmountFormatter.formatClipboard(it, row.currencyCode)
                    }
                }
                rates == null || parsedActiveAmount == null || activeRow == null -> {
                    display = ""
                    edit = ""
                    clipboard = null
                }
                else -> {
                    val converted = converter.convert(
                        amount = parsedActiveAmount,
                        from = activeRow.currencyCode,
                        to = row.currencyCode,
                        rates = rates,
                    )
                    if (converted == null) {
                        display = "—"
                        edit = ""
                        clipboard = null
                    } else {
                        display = AmountFormatter.formatDisplay(converted, locale)
                        edit = AmountFormatter.formatPlain(converted)
                        clipboard = AmountFormatter.formatClipboard(converted, row.currencyCode)
                    }
                }
            }

            CurrencyRowUi(
                id = row.id,
                currencyCode = row.currencyCode,
                displayAmount = display,
                editAmount = edit,
                clipboardText = clipboard,
                isActive = isActive,
                isRateMissing = isRateMissing || display == "—",
            )
        }

        val now = clock()
        return ConverterUiState(
            loaded = true,
            themeMode = data.themeMode,
            groups = data.groups.map { group ->
                GroupChipUi(
                    id = group.id,
                    name = group.name,
                    selected = group.id == selectedGroup.id,
                )
            },
            selectedGroupId = selectedGroup.id,
            selectedGroupName = selectedGroup.name,
            canDeleteSelectedGroup = data.groups.size > 1,
            rows = rowUi,
            availableCurrencies = rates?.sortedCodes.orEmpty(),
            usedCurrencies = selectedGroup.rows.map { it.currencyCode }.toSet(),
            ratesUpdatedLabel = rates?.let { RatesDateFormatter.format(it.fetchedAtMillis, now, zoneId) },
            hasRates = rates != null,
            refreshing = refresh.refreshing,
            refreshFailed = refresh.failed,
        )
    }

    private fun newId(): String = UUID.randomUUID().toString()

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(ConverterViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return ConverterViewModel(
                appStore = container.appStore,
                ratesRepository = container.ratesRepository,
                converter = container.converter,
            ) as T
        }
    }

    companion object {
        private const val SAVE_DEBOUNCE_MS = 400L
    }
}
