package app.skolko.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntSize
import app.skolko.ui.CurrencyRowUi
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun unfocusedAmountTapSucceedsWithOddAndEvenUnconsumedSubSlopMovesAndCancelsOutOfBounds() {
        for (moveCount in listOf(1, 2, 3)) {
            val scope = FakeAwaitPointerEventScope()
            val result = scope.startGesture { awaitUnfocusedAmountTap() }

            var prevTime = 10L
            var prevPos = Offset(120f, 20f)
            val down = pointerChange(
                uptimeMillis = prevTime,
                position = prevPos,
                pressed = true,
                previousUptimeMillis = 0L,
                previousPosition = prevPos,
                previousPressed = false,
            )
            scope.dispatchAllPasses(down)
            assertFalse(result.completed)

            repeat(moveCount) { step ->
                val nextTime = prevTime + 16L
                val nextPos = Offset(120f + (step + 1), 20f)
                val move = pointerChange(
                    uptimeMillis = nextTime,
                    position = nextPos,
                    pressed = true,
                    previousUptimeMillis = prevTime,
                    previousPosition = prevPos,
                    previousPressed = true,
                )
                scope.dispatchAllPasses(move)
                assertFalse("Should still wait after move #${step + 1}", result.completed)
                prevTime = nextTime
                prevPos = nextPos
            }

            val upPos = Offset(prevPos.x, prevPos.y + 1f)
            val up = pointerChange(
                uptimeMillis = prevTime + 16L,
                position = upPos,
                pressed = false,
                previousUptimeMillis = prevTime,
                previousPosition = prevPos,
                previousPressed = true,
            )
            scope.dispatchAllPasses(up)
            assertTrue("Tap with $moveCount sub-slop move(s) must complete on UP", result.completed)
            assertEquals(upPos, result.value)
            assertTrue(up.isConsumed)
        }

        // Out-of-bounds move cancels tap immediately.
        val oobScope = FakeAwaitPointerEventScope()
        val oobResult = oobScope.startGesture { awaitUnfocusedAmountTap() }
        val oobDown = pointerChange(
            uptimeMillis = 10L,
            position = Offset(120f, 20f),
            pressed = true,
            previousUptimeMillis = 0L,
            previousPosition = Offset(120f, 20f),
            previousPressed = false,
        )
        oobScope.dispatchAllPasses(oobDown)
        val oobMove = pointerChange(
            uptimeMillis = 40L,
            position = Offset(450f, 20f),
            pressed = true,
            previousUptimeMillis = 10L,
            previousPosition = Offset(120f, 20f),
            previousPressed = true,
        )
        oobScope.dispatchAllPasses(oobMove)
        assertTrue(oobResult.completed)
        assertNull(oobResult.value)
    }

    @Test
    fun unfocusedAmountTapConsumesDownOnInitialPassAndReturnsTapPositionOnCleanUp() {
        val scope = FakeAwaitPointerEventScope()
        val result = scope.startGesture { awaitUnfocusedAmountTap() }

        val down = pointerChange(
            uptimeMillis = 10L,
            position = Offset(120f, 20f),
            pressed = true,
            previousUptimeMillis = 0L,
            previousPosition = Offset(120f, 20f),
            previousPressed = false,
        )
        scope.dispatchPass(PointerEventPass.Initial, down)

        // Child BasicTextField runs on Main pass: down is already consumed so selection long-press
        // (changedToDown) ignores it, while parent longPressDraggableHandle (ignoreConsumed) sees it.
        assertTrue(down.isConsumed)
        assertFalse(down.changedToDown())
        assertTrue(down.changedToDownIgnoreConsumed())

        scope.dispatchPass(PointerEventPass.Main, down)
        scope.dispatchPass(PointerEventPass.Final, down)
        assertFalse(result.completed)

        val up = pointerChange(
            uptimeMillis = 90L,
            position = Offset(122f, 21f),
            pressed = false,
            previousUptimeMillis = 10L,
            previousPosition = Offset(120f, 20f),
            previousPressed = true,
        )
        scope.dispatchPass(PointerEventPass.Initial, up)
        scope.dispatchPass(PointerEventPass.Main, up)
        assertFalse(result.completed)

        scope.dispatchPass(PointerEventPass.Final, up)
        assertTrue(result.completed)
        assertEquals(Offset(122f, 21f), result.value)
        assertTrue(up.isConsumed)
    }

    @Test
    fun unfocusedAmountLongPressOrParentDragCancelsTapWhenParentConsumesMoveOrUpOnMainPass() {
        // Stationary long-press: parent longPressDraggableHandle consumes UP on Main pass.
        val longPressScope = FakeAwaitPointerEventScope()
        val longPressResult = longPressScope.startGesture { awaitUnfocusedAmountTap() }

        val down = pointerChange(
            uptimeMillis = 10L,
            position = Offset(100f, 20f),
            pressed = true,
            previousUptimeMillis = 0L,
            previousPosition = Offset(100f, 20f),
            previousPressed = false,
        )
        longPressScope.dispatchAllPasses(down)

        val longPressUp = pointerChange(
            uptimeMillis = 550L,
            position = Offset(100f, 20f),
            pressed = false,
            previousUptimeMillis = 10L,
            previousPosition = Offset(100f, 20f),
            previousPressed = true,
        )
        longPressScope.dispatchPass(PointerEventPass.Initial, longPressUp)
        longPressUp.consume() // Parent longPressDraggableHandle consumes UP on Main pass
        longPressScope.dispatchPass(PointerEventPass.Main, longPressUp)
        longPressScope.dispatchPass(PointerEventPass.Final, longPressUp)
        assertTrue(longPressResult.completed)
        assertNull(longPressResult.value)

        // Drag/swipe/scroll: parent consumes MOVE on Main pass.
        val dragScope = FakeAwaitPointerEventScope()
        val dragResult = dragScope.startGesture { awaitUnfocusedAmountTap() }

        val dragDown = pointerChange(
            uptimeMillis = 10L,
            position = Offset(100f, 20f),
            pressed = true,
            previousUptimeMillis = 0L,
            previousPosition = Offset(100f, 20f),
            previousPressed = false,
        )
        dragScope.dispatchAllPasses(dragDown)

        val dragMove = pointerChange(
            uptimeMillis = 500L,
            position = Offset(100f, 80f),
            pressed = true,
            previousUptimeMillis = 10L,
            previousPosition = Offset(100f, 20f),
            previousPressed = true,
        )
        dragScope.dispatchPass(PointerEventPass.Initial, dragMove)
        dragMove.consume() // Parent consumes MOVE on Main pass
        dragScope.dispatchPass(PointerEventPass.Main, dragMove)
        dragScope.dispatchPass(PointerEventPass.Final, dragMove)
        assertTrue(dragResult.completed)
        assertNull(dragResult.value)
    }

    @Test
    fun resolveUnfocusedTapFieldValuePlacesCursorAtEndForFormattedMissingAndPlainAmounts() {
        val formatted = resolveUnfocusedTapFieldValue(
            row = row(displayAmount = "1,234.56", editAmount = "1234.56", isActive = false),
            tapOffset = Offset(20f, 10f),
            layoutResult = null,
        )
        assertEquals("1234.56", formatted.text)
        assertEquals(TextRange(7), formatted.selection)

        val missing = resolveUnfocusedTapFieldValue(
            row = row(displayAmount = "—", editAmount = "", isRateMissing = true),
            tapOffset = Offset(20f, 10f),
            layoutResult = null,
        )
        assertEquals("", missing.text)
        assertEquals(TextRange(0), missing.selection)

        val plain = resolveUnfocusedTapFieldValue(
            row = row(displayAmount = "92.5", editAmount = "92.5", isActive = true),
            tapOffset = Offset(20f, 10f),
            layoutResult = null,
        )
        assertEquals("92.5", plain.text)
        assertEquals(TextRange(4), plain.selection)
    }

    private fun pointerChange(
        uptimeMillis: Long,
        position: Offset,
        pressed: Boolean,
        previousUptimeMillis: Long,
        previousPosition: Offset,
        previousPressed: Boolean,
    ) = PointerInputChange(
        id = PointerId(1L),
        uptimeMillis = uptimeMillis,
        position = position,
        pressed = pressed,
        pressure = 1f,
        previousUptimeMillis = previousUptimeMillis,
        previousPosition = previousPosition,
        previousPressed = previousPressed,
        isInitiallyConsumed = false,
    )

    private class GestureOutcome<T> {
        var completed: Boolean = false
        private var result: Result<T>? = null

        val value: T
            get() {
                val res = result
                assertNotNull("Gesture did not complete yet", res)
                return res!!.getOrThrow()
            }

        fun complete(res: Result<T>) {
            completed = true
            result = res
        }
    }

    private class FakeAwaitPointerEventScope(
        override val size: IntSize = IntSize(300, 68),
    ) : AwaitPointerEventScope {
        override val density: Float = 1f
        override val fontScale: Float = 1f
        override var currentEvent: PointerEvent = PointerEvent(emptyList())
            private set
        override val viewConfiguration: ViewConfiguration = object : ViewConfiguration {
            override val longPressTimeoutMillis: Long = 400L
            override val doubleTapTimeoutMillis: Long = 300L
            override val doubleTapMinTimeMillis: Long = 40L
            override val touchSlop: Float = 18f
        }

        private var waiterPass: PointerEventPass? = null
        private var waiter: Continuation<PointerEvent>? = null

        fun <T> startGesture(block: suspend AwaitPointerEventScope.() -> T): GestureOutcome<T> {
            val outcome = GestureOutcome<T>()
            block.startCoroutine(
                receiver = this,
                completion = Continuation(EmptyCoroutineContext) { outcome.complete(it) },
            )
            return outcome
        }

        override suspend fun awaitPointerEvent(pass: PointerEventPass): PointerEvent =
            suspendCoroutine { cont ->
                waiterPass = pass
                waiter = cont
            }

        fun dispatchPass(pass: PointerEventPass, change: PointerInputChange) {
            val event = PointerEvent(listOf(change))
            currentEvent = event
            if (waiterPass == pass) {
                val target = waiter
                waiter = null
                waiterPass = null
                target?.resumeWith(Result.success(event))
            }
        }

        fun dispatchAllPasses(change: PointerInputChange) {
            dispatchPass(PointerEventPass.Initial, change)
            dispatchPass(PointerEventPass.Main, change)
            dispatchPass(PointerEventPass.Final, change)
        }
    }
}
