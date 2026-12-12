package app.skolko.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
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
import app.skolko.ui.components.buildIsoDisplayNames
import kotlinx.coroutines.launch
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

    val resources = LocalResources.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isoDisplayNames = remember { buildIsoDisplayNames() }

    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        viewModel.onMoveRow(from.index, to.index)
    }

    val bodyState = resolveCardBodyState(state)
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var wasImeVisible by remember { mutableStateOf(imeVisible) }
    LaunchedEffect(imeVisible) {
        if (shouldClearFocusOnImeTransition(wasImeVisible, imeVisible)) {
            focusManager.clearFocus()
        }
        wasImeVisible = imeVisible
    }
    val showAddFab = state.loaded &&
        (bodyState == CardBodyState.ROWS || bodyState == CardBodyState.EMPTY_GROUP) &&
        state.availableCurrencies.isNotEmpty() &&
        !imeVisible

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.navigationBars.union(WindowInsets.ime),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SkolkoTopBar(
                themeMode = state.themeMode,
                onCycleTheme = viewModel::onCycleThemeMode,
            )
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = MaterialTheme.shapes.small,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                )
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = showAddFab,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { pickerTarget = PickerTarget.AddRow },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 3.dp,
                        pressedElevation = 6.dp,
                    ),
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.add_currency),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        if (!state.loaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
            return@Scaffold
        }

        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = viewModel::onRetryRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                GroupStrip(
                    groups = state.groups,
                    onSelectGroup = viewModel::onSelectGroup,
                    onOpenGroupActions = { groupId -> actionGroupId = groupId },
                    onOpenCreateGroup = { showCreateGroup = true },
                )

                RatesStatusBar(
                    state = state,
                    onRetry = viewModel::onRetryRefresh,
                )

                when (bodyState) {
                    CardBodyState.RATES_UNAVAILABLE -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            RatesUnavailableCard(onRetry = viewModel::onRetryRefresh)
                        }
                    }
                    CardBodyState.SKELETON -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            RowsSkeleton()
                        }
                    }
                    CardBodyState.EMPTY_GROUP -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.empty_group_currencies),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 32.dp),
                                )
                            }
                        }
                    }
                    CardBodyState.ROWS -> {
                        LazyColumn(
                            state = lazyListState,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = 96.dp,
                            ),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.rows, key = { it.id }) { row ->
                                ReorderableItem(reorderableState, key = row.id) { isDragging ->
                                    CurrencyRowItem(
                                        row = row,
                                        currencyName = isoDisplayNames[row.currencyCode],
                                        isDragging = isDragging,
                                        longPressDragModifier = { enabled ->
                                            Modifier.longPressDraggableHandle(
                                                enabled = enabled,
                                                onDragStarted = {
                                                    focusManager.clearFocus()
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
                                        onCopied = { code ->
                                            val message = resources.getString(R.string.copied_snackbar, code)
                                            scope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar(
                                                    message = message,
                                                    duration = SnackbarDuration.Short,
                                                )
                                            }
                                        },
                                        onDelete = {
                                            val snapshot = viewModel.onRemoveRow(row.id)
                                            if (snapshot != null) {
                                                val message = resources.getString(
                                                    R.string.removed_snackbar,
                                                    snapshot.row.currencyCode,
                                                )
                                                val undoLabel = resources.getString(R.string.action_undo)
                                                scope.launch {
                                                    snackbarHostState.currentSnackbarData?.dismiss()
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = message,
                                                        actionLabel = undoLabel,
                                                        duration = SnackbarDuration.Short,
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        viewModel.onRestoreRow(snapshot)
                                                    }
                                                }
                                            }
                                        },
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
            canDelete = state.groups.size > 1,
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
    val label = when {
        state.ratesUpdatedLabel != null ->
            stringResource(R.string.rates_updated, state.ratesUpdatedLabel)
        state.refreshing ->
            stringResource(R.string.rates_refreshing)
        else -> ""
    }
    val showOfflineRetry = !state.refreshing && state.refreshFailed && state.hasRates
    if (label.isEmpty() && !showOfflineRetry) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (showOfflineRetry) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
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

@Composable
private fun RatesUnavailableCard(onRetry: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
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
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.rates_retry))
            }
        }
    }
}

@Composable
private fun RowsSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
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

internal fun shouldClearFocusOnImeTransition(
    wasImeVisible: Boolean,
    imeVisible: Boolean,
): Boolean = wasImeVisible && !imeVisible
