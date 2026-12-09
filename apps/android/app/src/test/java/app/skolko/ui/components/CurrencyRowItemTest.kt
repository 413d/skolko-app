package app.skolko.ui.components

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.skolko.ui.CurrencyRowUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyRowItemTest {

    private fun row(
        displayAmount: String = "",
        editAmount: String = "",
        clipboardText: String? = null,
        isActive: Boolean = false,
        isRateMissing: Boolean = false,
    ) = CurrencyRowUi(
        id = "row-1",
        currencyCode = "USD",
        displayAmount = displayAmount,
        editAmount = editAmount,
        clipboardText = clipboardText,
        isActive = isActive,
        isRateMissing = isRateMissing,
    )

    @Test
    fun midNumberInsertPreservesCursorAcrossFastConsecutiveEditsAndStaleEmissions() {
        var fieldValue = TextFieldValue("100", selection = TextRange(1))

        fieldValue = sanitizeRowFieldValueChange(
            fieldValue = fieldValue,
            incoming = TextFieldValue("1500", selection = TextRange(2)),
        )
        assertEquals("1500", fieldValue.text)
        assertEquals(TextRange(2), fieldValue.selection)

        fieldValue = sanitizeRowFieldValueChange(
            fieldValue = fieldValue,
            incoming = TextFieldValue("15600", selection = TextRange(3)),
        )
        assertEquals("15600", fieldValue.text)
        assertEquals(TextRange(3), fieldValue.selection)

        val afterStaleEmission = syncRowFieldValue(
            fieldValue = fieldValue,
            row = row(displayAmount = "1500", editAmount = "1500", isActive = true),
            isFocused = true,
        )
        assertSame(fieldValue, afterStaleEmission)
        assertEquals("15600", afterStaleEmission.text)
        assertEquals(TextRange(3), afterStaleEmission.selection)
    }

    @Test
    fun duplicateDecimalSeparatorRejectedWithoutMovingCursor() {
        val current = TextFieldValue("12.34", selection = TextRange(2))
        val updated = sanitizeRowFieldValueChange(
            fieldValue = current,
            incoming = TextFieldValue("12..34", selection = TextRange(3)),
        )

        assertEquals("12.34", updated.text)
        assertEquals(TextRange(2), updated.selection)
    }

    @Test
    fun pastedFormattedInputSanitizesAndClampsCursor() {
        val current = TextFieldValue("", selection = TextRange(0))
        val pasted = sanitizeRowFieldValueChange(
            fieldValue = current,
            incoming = TextFieldValue("1,234.56", selection = TextRange(8)),
        )

        assertEquals("1234.56", pasted.text)
        assertEquals(TextRange(7), pasted.selection)

        val midCurrent = TextFieldValue("00", selection = TextRange(1))
        val midPasted = sanitizeRowFieldValueChange(
            fieldValue = midCurrent,
            incoming = TextFieldValue("01 20", selection = TextRange(4)),
        )
        assertEquals("0120", midPasted.text)
        assertEquals(TextRange(3), midPasted.selection)
    }

    @Test
    fun syncRowFieldValueFollowsPassiveDisplayAmountWhenUnfocusedAndInactive() {
        val initial = TextFieldValue("92")
        val updated = syncRowFieldValue(
            fieldValue = initial,
            row = row(displayAmount = "1,234.56", editAmount = "1234.56", isActive = false),
            isFocused = false,
        )
        assertEquals(TextFieldValue("1,234.56"), updated)

        val unchanged = syncRowFieldValue(
            fieldValue = updated,
            row = row(displayAmount = "1,234.56", editAmount = "1234.56", isActive = false),
            isFocused = false,
        )
        assertSame(updated, unchanged)
    }

    @Test
    fun syncRowFieldValueSwitchesToPlainEditAmountOnFocusWhenInactive() {
        val displayField = TextFieldValue("1,234.56")
        val focused = syncRowFieldValue(
            fieldValue = displayField,
            row = row(displayAmount = "1,234.56", editAmount = "1234.56", isActive = false),
            isFocused = true,
        )
        assertEquals("1234.56", focused.text)
        assertEquals(TextRange(7), focused.selection)

        val tappedPlain = TextFieldValue("92.5", selection = TextRange(2))
        val preservedTap = syncRowFieldValue(
            fieldValue = tappedPlain,
            row = row(displayAmount = "92.5", editAmount = "92.5", isActive = false),
            isFocused = true,
        )
        assertSame(tappedPlain, preservedTap)
    }

    @Test
    fun syncRowFieldValueSyncsUnfocusedActiveRowAndIgnoresStaleEmptyEmissionWhenFocused() {
        val staleActive = TextFieldValue("10", selection = TextRange(2))
        val syncedUnfocusedActive = syncRowFieldValue(
            fieldValue = staleActive,
            row = row(displayAmount = "100", editAmount = "100", isActive = true),
            isFocused = false,
        )
        assertEquals("100", syncedUnfocusedActive.text)
        assertEquals(TextRange(3), syncedUnfocusedActive.selection)

        val typedAfterBackspace = TextFieldValue("5", selection = TextRange(1))
        val afterStaleEmptyEmission = syncRowFieldValue(
            fieldValue = typedAfterBackspace,
            row = row(displayAmount = "", editAmount = "", isActive = true),
            isFocused = true,
        )
        assertSame(typedAfterBackspace, afterStaleEmptyEmission)
        assertEquals("5", afterStaleEmptyEmission.text)
        assertEquals(TextRange(1), afterStaleEmptyEmission.selection)
    }

    @Test
    fun selectionOnlyChangesPreserveFormattedAndMissingRateTextsUntouched() {
        val samples = listOf("—", "١٬٨٤٠", "1\u202F840", "1,234,567")
        for (sample in samples) {
            val current = TextFieldValue(sample, selection = TextRange(0))
            val incoming = TextFieldValue(sample, selection = TextRange(1))
            val result = sanitizeRowFieldValueChange(
                fieldValue = current,
                incoming = incoming,
            )
            assertSame(incoming, result)
            assertEquals(sample, result.text)
            assertEquals(TextRange(1), result.selection)
        }
    }

    @Test
    fun sameFrameFocusSyncThenTapSelectionCallbackKeepsSyncedEditAmount() {
        val cases = listOf(
            "—" to "",
            "١٬٨٤٠" to "1840",
            "1\u202F840" to "1840",
            "1,840" to "1840",
            "1,234,567" to "1234567",
        )
        for ((display, edit) in cases) {
            val preFocus = TextFieldValue(display, selection = TextRange(0))
            val syncedOnFocus = syncRowFieldValue(
                fieldValue = preFocus,
                row = row(displayAmount = display, editAmount = edit, isActive = false),
                isFocused = true,
            )
            assertEquals(edit, syncedOnFocus.text)

            val afterTapSelection = sanitizeRowFieldValueChange(
                fieldValue = syncedOnFocus,
                incoming = TextFieldValue(display, selection = TextRange(1)),
                processorText = preFocus.text,
            )
            assertSame(syncedOnFocus, afterTapSelection)
            assertEquals(edit, afterTapSelection.text)
        }
    }

    @Test
    fun canSwipeCopyRowRequiresClipboardTextAndAvailableRate() {
        assertFalse(canSwipeCopyRow(row(clipboardText = null, isRateMissing = false)))
        assertFalse(canSwipeCopyRow(row(clipboardText = "100 USD", isRateMissing = true)))
        assertTrue(canSwipeCopyRow(row(clipboardText = "100 USD", isRateMissing = false)))
    }

    @Test
    fun canLongPressDragRowDisabledWhileFocused() {
        assertFalse(canLongPressDragRow(isFocused = true))
        assertTrue(canLongPressDragRow(isFocused = false))
    }
}
