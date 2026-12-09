package app.skolko.ui

import androidx.compose.runtime.Immutable
import app.skolko.domain.CurrencyRow
import app.skolko.domain.ThemeMode

@Immutable
data class DeletedRowSnapshot(
    val groupId: String,
    val row: CurrencyRow,
    val index: Int,
    val wasActive: Boolean,
    val previousActiveAmount: String,
)

@Immutable
data class CurrencyRowUi(
    val id: String,
    val currencyCode: String,
    val displayAmount: String,
    val editAmount: String = "",
    val clipboardText: String?,
    val isActive: Boolean,
    val isRateMissing: Boolean,
)

@Immutable
data class GroupChipUi(
    val id: String,
    val name: String,
    val selected: Boolean,
)

@Immutable
data class ConverterUiState(
    val loaded: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val groups: List<GroupChipUi> = emptyList(),
    val selectedGroupId: String = "",
    val selectedGroupName: String = "",
    val canDeleteSelectedGroup: Boolean = false,
    val rows: List<CurrencyRowUi> = emptyList(),
    val availableCurrencies: List<String> = emptyList(),
    val usedCurrencies: Set<String> = emptySet(),
    val ratesUpdatedLabel: String? = null,
    val hasRates: Boolean = false,
    val refreshing: Boolean = false,
    val refreshFailed: Boolean = false,
)
