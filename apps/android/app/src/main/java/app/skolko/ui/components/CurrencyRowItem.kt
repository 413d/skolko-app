package app.skolko.ui.components

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.skolko.R
import app.skolko.domain.AmountParser
import app.skolko.ui.CurrencyRowUi
import app.skolko.ui.theme.SkolkoAmountTextStyle
import app.skolko.ui.theme.SkolkoCurrencyCodeStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CurrencyRowItem(
    row: CurrencyRowUi,
    dragHandleModifier: Modifier,
    onAmountChange: (String) -> Unit,
    onClear: () -> Unit,
    onPickCurrency: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    var isFocused by remember { mutableStateOf(false) }
    var fieldValue by remember(row.id) {
        mutableStateOf(
            TextFieldValue(if (row.isActive) row.editAmount else row.displayAmount),
        )
    }
    val processorTextRef = remember(row.id) { ProcessorTextRef(fieldValue.text) }
    SideEffect {
        processorTextRef.value = fieldValue.text
    }
    var copiedTick by remember { mutableIntStateOf(0) }
    var showCopied by remember { mutableStateOf(false) }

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

    LaunchedEffect(copiedTick) {
        if (copiedTick > 0) {
            showCopied = true
            delay(1500L)
            showCopied = false
        }
    }

    val fieldShape = RoundedCornerShape(8.dp)
    val highlighted = row.isActive || isFocused
    val borderColor = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    val fieldBackground = if (highlighted) {
        MaterialTheme.colorScheme.background
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val dragDesc = stringResource(R.string.cd_drag_handle)
        Box(
            modifier = dragHandleModifier
                .size(width = 32.dp, height = 44.dp)
                .semantics { contentDescription = dragDesc },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_drag_handle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .clip(fieldShape)
                .background(fieldBackground)
                .border(1.dp, borderColor, fieldShape)
                .padding(start = 10.dp, end = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val currentText = fieldValue.text
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (currentText.isEmpty()) {
                        Text(
                            text = "0",
                            style = SkolkoAmountTextStyle,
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
                        singleLine = true,
                        textStyle = SkolkoAmountTextStyle.copy(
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
                            .onFocusChanged { focusState ->
                                isFocused = focusState.isFocused
                                fieldValue = syncRowFieldValue(fieldValue, row, focusState.isFocused)
                            },
                    )
                }

                if (currentText.isNotEmpty() && !row.isRateMissing) {
                    IconButton(
                        onClick = {
                            fieldValue = TextFieldValue("")
                            onClear()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.cd_clear_amount),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        val changeCurrencyDesc = stringResource(R.string.cd_change_currency)
        Surface(
            onClick = onPickCurrency,
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .height(44.dp)
                .semantics { contentDescription = "$changeCurrencyDesc: ${row.currencyCode}" },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp),
            ) {
                Text(
                    text = row.currencyCode,
                    style = SkolkoCurrencyCodeStyle,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_down),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        IconButton(
            onClick = {
                val text = row.clipboardText ?: return@IconButton
                scope.launch {
                    clipboard.setClipEntry(
                        ClipEntry(ClipData.newPlainText(row.currencyCode, text)),
                    )
                }
                copiedTick++
            },
            enabled = row.clipboardText != null,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                painter = painterResource(
                    if (showCopied) R.drawable.ic_check else R.drawable.ic_copy,
                ),
                contentDescription = stringResource(
                    if (showCopied) R.string.cd_copied else R.string.cd_copy_amount,
                ),
                tint = when {
                    showCopied -> MaterialTheme.colorScheme.primary
                    row.clipboardText != null -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                },
                modifier = Modifier.size(18.dp),
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = stringResource(R.string.cd_delete_currency),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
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
