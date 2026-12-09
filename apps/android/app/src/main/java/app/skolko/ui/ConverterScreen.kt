package app.skolko.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.skolko.R
import app.skolko.ui.components.CurrencyPickerSheet
import app.skolko.ui.components.CurrencyRowItem
import app.skolko.ui.components.DeleteGroupDialog
import app.skolko.ui.components.GroupActionsSheet
import app.skolko.ui.components.GroupNameDialog
import app.skolko.ui.components.GroupStrip
import app.skolko.ui.components.SkolkoTopBar
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private sealed interface PickerTarget {
    data object AddRow : PickerTarget
    data class ChangeRow(val rowId: String) : PickerTarget
}

@Composable
fun ConverterScreen(
    state: ConverterUiState,
    viewModel: ConverterViewModel,
    modifier: Modifier = Modifier,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.flushPendingSave()
    }

    var pickerTarget by remember { mutableStateOf<PickerTarget?>(null) }
    var showCreateGroup by remember { mutableStateOf(false) }
    var actionGroupId by remember { mutableStateOf<String?>(null) }
    var renameGroupId by remember { mutableStateOf<String?>(null) }
    var deleteGroupId by remember { mutableStateOf<String?>(null) }

    val haptic = LocalHapticFeedback.current
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        viewModel.onMoveRow(from.index, to.index)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SkolkoTopBar(
                themeMode = state.themeMode,
                onCycleTheme = viewModel::onCycleThemeMode,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (!state.loaded) return@Column

            GroupStrip(
                groups = state.groups,
                onSelectGroup = viewModel::onSelectGroup,
                onOpenGroupActions = { groupId -> actionGroupId = groupId },
                onOpenCreateGroup = { showCreateGroup = true },
            )

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    RatesStatusBar(
                        state = state,
                        onRetry = viewModel::onRetryRefresh,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    when (val bodyState = resolveCardBodyState(state)) {
                        CardBodyState.RATES_UNAVAILABLE -> {
                            RatesUnavailableCard(onRetry = viewModel::onRetryRefresh)
                        }
                        CardBodyState.SKELETON -> {
                            RowsSkeleton()
                        }
                        CardBodyState.EMPTY_GROUP,
                        CardBodyState.ROWS -> {
                            if (bodyState == CardBodyState.EMPTY_GROUP) {
                                Text(
                                    text = stringResource(R.string.empty_group_currencies),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 24.dp),
                                )
                            } else {
                                LazyColumn(
                                    state = lazyListState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false),
                                ) {
                                    items(state.rows, key = { it.id }) { row ->
                                        ReorderableItem(reorderableState, key = row.id) { isDragging ->
                                            CurrencyRowItem(
                                                row = row,
                                                currencyName = null,
                                                isDragging = isDragging,
                                                longPressDragModifier = { enabled ->
                                                    Modifier.longPressDraggableHandle(
                                                        enabled = enabled,
                                                        onDragStarted = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onDragStopped = {
                                                            viewModel.flushPendingSave()
                                                        },
                                                    )
                                                },
                                                onAmountChange = { text ->
                                                    viewModel.onAmountChange(row.id, text)
                                                },
                                                onClear = { viewModel.onClearRow(row.id) },
                                                onPickCurrency = {
                                                    pickerTarget = PickerTarget.ChangeRow(row.id)
                                                },
                                                onCopied = {},
                                                onDelete = { viewModel.onRemoveRow(row.id) },
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.availableCurrencies.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                OutlinedButton(
                                    onClick = { pickerTarget = PickerTarget.AddRow },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_add),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.add_currency),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val activePicker = pickerTarget
    if (activePicker != null) {
        CurrencyPickerSheet(
            availableCurrencies = state.availableCurrencies,
            usedCurrencies = state.usedCurrencies,
            onSelect = { code ->
                when (activePicker) {
                    PickerTarget.AddRow -> viewModel.onAddCurrency(code)
                    is PickerTarget.ChangeRow -> viewModel.onCurrencyChange(activePicker.rowId, code)
                }
            },
            onDismiss = { pickerTarget = null },
        )
    }

    if (showCreateGroup) {
        GroupNameDialog(
            title = stringResource(R.string.new_group),
            confirmLabel = stringResource(R.string.action_create),
            initialName = "",
            onConfirm = viewModel::onAddGroup,
            onDismiss = { showCreateGroup = false },
        )
    }

    val targetActionGroup = actionGroupId?.let { id -> state.groups.firstOrNull { it.id == id } }
    if (targetActionGroup != null) {
        GroupActionsSheet(
            groupName = targetActionGroup.name,
            canDelete = state.canDeleteSelectedGroup,
            onRename = { renameGroupId = targetActionGroup.id },
            onDelete = { deleteGroupId = targetActionGroup.id },
            onDismiss = { actionGroupId = null },
        )
    }

    val targetRenameGroup = renameGroupId?.let { id -> state.groups.firstOrNull { it.id == id } }
    if (targetRenameGroup != null) {
        GroupNameDialog(
            title = stringResource(R.string.rename_group),
            confirmLabel = stringResource(R.string.action_save),
            initialName = targetRenameGroup.name,
            onConfirm = { name -> viewModel.onRenameGroup(targetRenameGroup.id, name) },
            onDismiss = { renameGroupId = null },
        )
    }

    val targetDeleteGroup = deleteGroupId?.let { id -> state.groups.firstOrNull { it.id == id } }
    if (targetDeleteGroup != null) {
        DeleteGroupDialog(
            groupName = targetDeleteGroup.name,
            onConfirm = { viewModel.onDeleteGroup(targetDeleteGroup.id) },
            onDismiss = { deleteGroupId = null },
        )
    }
}

@Composable
private fun RatesStatusBar(
    state: ConverterUiState,
    onRetry: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val label = when {
            state.ratesUpdatedLabel != null ->
                stringResource(R.string.rates_updated, state.ratesUpdatedLabel)
            state.refreshing ->
                stringResource(R.string.rates_refreshing)
            else -> ""
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        when {
            state.refreshing -> {
                CircularProgressIndicator(
                    strokeWidth = 1.5.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
            state.refreshFailed && state.hasRates -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onRetry)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.rates_offline),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun RatesUnavailableCard(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.rates_unavailable_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.rates_unavailable_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(14.dp))
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.rates_retry))
        }
    }
}

@Composable
private fun RowsSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
            )
        }
    }
}

internal enum class CardBodyState {
    RATES_UNAVAILABLE,
    SKELETON,
    EMPTY_GROUP,
    ROWS,
}

internal fun resolveCardBodyState(state: ConverterUiState): CardBodyState = when {
    !state.hasRates && state.refreshFailed && !state.refreshing -> CardBodyState.RATES_UNAVAILABLE
    !state.hasRates -> CardBodyState.SKELETON
    state.rows.isEmpty() -> CardBodyState.EMPTY_GROUP
    else -> CardBodyState.ROWS
}
