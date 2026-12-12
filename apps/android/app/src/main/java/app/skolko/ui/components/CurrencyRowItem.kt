package app.skolko.ui.components

import android.content.ClipData
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.skolko.R
import app.skolko.domain.AmountParser
import app.skolko.ui.CurrencyRowUi
import app.skolko.ui.theme.SkolkoAmountTextStyle
import app.skolko.ui.theme.SkolkoCurrencyCodeStyle
import kotlinx.coroutines.launch

@Composable
fun CurrencyRowItem(
    row: CurrencyRowUi,
    currencyName: String?,
    isDragging: Boolean,
    longPressDragModifier: (enabled: Boolean) -> Modifier,
    onAmountChange: (String) -> Unit,
    onClear: () -> Unit,
    onPickCurrency: () -> Unit,
    onCopied: (String) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val clipboard = LocalClipboard.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentRow by rememberUpdatedState(row)

    var isFocused by remember(row.id) { mutableStateOf(false) }
    var textLayoutResult by remember(row.id) { mutableStateOf<TextLayoutResult?>(null) }
    var fieldValue by remember(row.id) {
        mutableStateOf(
            TextFieldValue(if (row.isActive) row.editAmount else row.displayAmount),
        )
    }
    val processorTextRef = remember(row.id) { ProcessorTextRef(fieldValue.text) }
    SideEffect {
        processorTextRef.value = fieldValue.text
    }

    LaunchedEffect(isFocused, row.isActive, row.displayAmount, row.editAmount) {
        val synced = syncRowFieldValue(
            fieldValue = fieldValue,
            row = row,
            isFocused = isFocused,
        )
        if (synced != fieldValue) {
            fieldValue = synced
        }
    }

    val canCopy = canSwipeCopyRow(row)
    val canDrag = canLongPressDragRow(isFocused)

    fun copyAmountToClipboard() {
        val text = row.clipboardText ?: return
        scope.launch {
            clipboard.setClipEntry(
                ClipEntry(ClipData.newPlainText(row.currencyCode, text)),
            )
        }
        onCopied(row.currencyCode)
    }

    val dismissState = rememberSwipeToDismissBoxState(
        initialValue = SwipeToDismissBoxValue.Settled,
        positionalThreshold = { totalDistance -> totalDistance * 0.35f },
    )

    val cardShape = MaterialTheme.shapes.medium
    val highlighted = row.isActive || isFocused
    val containerColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "rowCardContainer",
    )
    val shadowElevation by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 0.dp,
        label = "rowCardElevation",
    )
    val border = if (highlighted) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    } else {
        null
    }

    val copyActionLabel = stringResource(R.string.cd_copy_amount)
    val deleteActionLabel = stringResource(R.string.cd_delete_currency)
    val changeCurrencyDesc = stringResource(R.string.cd_change_currency)

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape),
        enableDismissFromStartToEnd = canCopy,
        enableDismissFromEndToStart = true,
        gesturesEnabled = !isDragging,
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (canCopy) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        copyAmountToClipboard()
                    }
                    scope.launch { dismissState.reset() }
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDelete()
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
        backgroundContent = {
            SwipeActionBackground(direction = dismissState.dismissDirection)
        },
    ) {
        Surface(
            shape = cardShape,
            color = containerColor,
            border = border,
            shadowElevation = shadowElevation,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .then(longPressDragModifier(canDrag))
                .semantics {
                    customActions = buildList {
                        if (canCopy) {
                            add(
                                CustomAccessibilityAction(copyActionLabel) {
                                    copyAmountToClipboard()
                                    true
                                },
                            )
                        }
                        add(
                            CustomAccessibilityAction(deleteActionLabel) {
                                onDelete()
                                true
                            },
                        )
                    }
                },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = !isDragging, onClick = onPickCurrency)
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                        .semantics { contentDescription = "$changeCurrencyDesc: ${row.currencyCode}" },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = row.currencyCode,
                            style = SkolkoCurrencyCodeStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_down),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (!currencyName.isNullOrBlank()) {
                        Text(
                            text = currencyName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                val currentText = fieldValue.text
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(isFocused) {
                                if (isFocused) return@pointerInput
                                awaitEachGesture {
                                    val tapOffset = awaitUnfocusedAmountTap() ?: return@awaitEachGesture
                                    fieldValue = resolveUnfocusedTapFieldValue(
                                        row = currentRow,
                                        tapOffset = tapOffset,
                                        layoutResult = textLayoutResult,
                                    )
                                    focusRequester.requestFocus()
                                }
                            },
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        if (currentText.isEmpty()) {
                            Text(
                                text = "0",
                                style = SkolkoAmountTextStyle.copy(textAlign = TextAlign.End),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                maxLines = 1,
                            )
                        }
                        @Suppress("DEPRECATION")
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = { incoming ->
                                val prevText = fieldValue.text
                                val prevProcessorText = processorTextRef.value
                                processorTextRef.value = incoming.text
                                val nextFieldValue = sanitizeRowFieldValueChange(
                                    fieldValue = fieldValue,
                                    incoming = incoming,
                                    processorText = prevProcessorText,
                                )
                                fieldValue = nextFieldValue
                                if (nextFieldValue.text != prevText) {
                                    onAmountChange(nextFieldValue.text)
                                }
                            },
                            onTextLayout = { textLayoutResult = it },
                            singleLine = true,
                            textStyle = SkolkoAmountTextStyle.copy(
                                textAlign = TextAlign.End,
                                color = if (row.isRateMissing) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .padding(vertical = 8.dp)
                                .onFocusChanged { focusState ->
                                    isFocused = focusState.isFocused
                                    fieldValue = syncRowFieldValue(fieldValue, row, focusState.isFocused)
                                },
                        )
                    }

                    AnimatedVisibility(
                        visible = isFocused && currentText.isNotEmpty(),
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut(),
                    ) {
                        Row {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                onClick = {
                                    fieldValue = TextFieldValue("")
                                    onClear()
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close),
                                        contentDescription = stringResource(R.string.cd_clear_amount),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeActionBackground(direction: SwipeToDismissBoxValue) {
    val (bgColor, contentColor, alignment) = when (direction) {
        SwipeToDismissBoxValue.StartToEnd -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Alignment.CenterStart,
        )
        SwipeToDismissBoxValue.EndToStart -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Alignment.CenterEnd,
        )
        SwipeToDismissBoxValue.Settled -> Triple(
            Color.Transparent,
            Color.Transparent,
            Alignment.Center,
        )
    }

    Surface(
        color = bgColor,
        contentColor = contentColor,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            contentAlignment = alignment,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
        ) {
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.swipe_copy),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.swipe_delete),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
        }
    }
}

internal fun canSwipeCopyRow(row: CurrencyRowUi): Boolean =
    row.clipboardText != null && !row.isRateMissing

internal fun canLongPressDragRow(isFocused: Boolean): Boolean = !isFocused

internal suspend fun AwaitPointerEventScope.awaitUnfocusedAmountTap(): Offset? {
    // Consume DOWN on Initial pass so BasicTextField does not hijack long-press for text selection,
    // then advance past DOWN's own Final pass before waiting for an unconsumed UP on Final.
    val down = awaitFirstDown(pass = PointerEventPass.Initial)
    down.consume()
    awaitPointerEvent(PointerEventPass.Final)
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Final)
        if (event.changes.any { it.isConsumed || it.isOutOfBounds(size, extendedTouchPadding) }) {
            return null
        }
        if (event.changes.all { it.changedToUp() }) {
            val up = event.changes[0]
            up.consume()
            return up.position
        }
        if (event.changes.none { it.pressed }) {
            return null
        }
    }
}

internal fun resolveUnfocusedTapFieldValue(
    row: CurrencyRowUi,
    tapOffset: Offset,
    layoutResult: TextLayoutResult?,
): TextFieldValue {
    val targetText = row.editAmount
    if (targetText.isEmpty() ||
        row.displayAmount != targetText ||
        layoutResult == null ||
        layoutResult.lineCount == 0 ||
        layoutResult.layoutInput.text.text != targetText
    ) {
        return TextFieldValue(text = targetText, selection = TextRange(targetText.length))
    }
    val lineLeft = layoutResult.getLineLeft(0)
    val lineRight = layoutResult.getLineRight(0)
    val cursorOffset = if (tapOffset.x in lineLeft..lineRight) {
        val midY = (layoutResult.getLineTop(0) + layoutResult.getLineBottom(0)) / 2f
        layoutResult.getOffsetForPosition(Offset(tapOffset.x, midY)).coerceIn(0, targetText.length)
    } else {
        targetText.length
    }
    return TextFieldValue(text = targetText, selection = TextRange(cursorOffset))
}

internal fun syncRowFieldValue(
    fieldValue: TextFieldValue,
    row: CurrencyRowUi,
    isFocused: Boolean,
): TextFieldValue = when {
    !isFocused && !row.isActive -> {
        if (fieldValue.text != row.displayAmount) {
            TextFieldValue(row.displayAmount)
        } else {
            fieldValue
        }
    }
    !isFocused && row.isActive -> {
        if (fieldValue.text != row.editAmount) {
            TextFieldValue(row.editAmount, selection = TextRange(row.editAmount.length))
        } else {
            fieldValue
        }
    }
    isFocused && !row.isActive -> {
        if (fieldValue.text != row.editAmount) {
            TextFieldValue(row.editAmount, selection = TextRange(row.editAmount.length))
        } else {
            fieldValue
        }
    }
    else -> fieldValue
}

internal fun sanitizeRowFieldValueChange(
    fieldValue: TextFieldValue,
    incoming: TextFieldValue,
    processorText: String = fieldValue.text,
): TextFieldValue {
    val prevText = fieldValue.text
    if (incoming.text == prevText) {
        return incoming
    }
    // CoreTextField requests focus before dispatching tap cursor offset in the same event.
    if (incoming.text == processorText) {
        return fieldValue
    }
    val nextText = AmountParser.sanitizeInteractiveInput(incoming.text, prevText)
    if (nextText == incoming.text) {
        return incoming
    }
    val adjustedSelection = if (nextText == prevText) {
        fieldValue.selection
    } else {
        val clamped = (incoming.selection.end + (nextText.length - incoming.text.length))
            .coerceIn(0, nextText.length)
        TextRange(clamped)
    }
    return TextFieldValue(text = nextText, selection = adjustedSelection)
}

private class ProcessorTextRef(var value: String)
