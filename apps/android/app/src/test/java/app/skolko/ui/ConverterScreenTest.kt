package app.skolko.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ConverterScreenTest {

    private fun sampleRow() = CurrencyRowUi(
        id = "r-usd",
        currencyCode = "USD",
        displayAmount = "",
        clipboardText = null,
        isActive = false,
        isRateMissing = false,
    )

    @Test
    fun resolveCardBodyStateSelectsRatesUnavailableSkeletonEmptyGroupAndRows() {
        assertEquals(
            CardBodyState.RATES_UNAVAILABLE,
            resolveCardBodyState(
                ConverterUiState(
                    loaded = true,
                    hasRates = false,
                    refreshFailed = true,
                    refreshing = false,
                ),
            ),
        )
        assertEquals(
            CardBodyState.SKELETON,
            resolveCardBodyState(
                ConverterUiState(
                    loaded = true,
                    hasRates = false,
                    refreshFailed = true,
                    refreshing = true,
                ),
            ),
        )
        assertEquals(
            CardBodyState.SKELETON,
            resolveCardBodyState(
                ConverterUiState(
                    loaded = true,
                    hasRates = false,
                    refreshFailed = false,
                    refreshing = false,
                ),
            ),
        )
        assertEquals(
            CardBodyState.EMPTY_GROUP,
            resolveCardBodyState(
                ConverterUiState(
                    loaded = true,
                    hasRates = true,
                    rows = emptyList(),
                    availableCurrencies = listOf("EUR", "USD"),
                ),
            ),
        )
        assertEquals(
            CardBodyState.ROWS,
            resolveCardBodyState(
                ConverterUiState(
                    loaded = true,
                    hasRates = true,
                    rows = listOf(sampleRow()),
                    availableCurrencies = listOf("EUR", "USD"),
                ),
            ),
        )
    }

    @Test
    fun loadingSkeletonIsRemovedWhileRowsSkeletonRemains() {
        val methodNames = Class.forName("app.skolko.ui.ConverterScreenKt")
            .declaredMethods
            .map { it.name }

        assertFalse(methodNames.contains("LoadingSkeleton"))
        assertTrue(methodNames.contains("RowsSkeleton"))
    }

    @Test
    fun unusedComposeToolingClassesAreNotOnClasspath() {
        assertThrows(ClassNotFoundException::class.java) {
            Class.forName("androidx.compose.ui.tooling.preview.Preview")
        }
        assertThrows(ClassNotFoundException::class.java) {
            Class.forName("androidx.compose.ui.tooling.ComposeViewAdapter")
        }
    }

    @Test
    fun shouldClearFocusOnImeTransitionOnlyWhenImeCloses() {
        assertFalse(shouldClearFocusOnImeTransition(wasImeVisible = false, imeVisible = false))
        assertFalse(shouldClearFocusOnImeTransition(wasImeVisible = false, imeVisible = true))
        assertFalse(shouldClearFocusOnImeTransition(wasImeVisible = true, imeVisible = true))
        assertTrue(shouldClearFocusOnImeTransition(wasImeVisible = true, imeVisible = false))
    }
}
