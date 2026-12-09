package app.skolko.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GroupValidatorTest {

    private val existing = listOf(
        CurrencyGroup(id = "g1", name = "Fiat", rows = emptyList()),
        CurrencyGroup(id = "g2", name = "Crypto", rows = emptyList()),
    )

    @Test
    fun trimsAndCollapsesWhitespace() {
        assertEquals(
            GroupNameResult.Valid("My Trip"),
            GroupValidator.validate("  My   Trip  ", existing),
        )
    }

    @Test
    fun rejectsBlank() {
        assertEquals(
            GroupNameResult.Invalid("Enter a group name."),
            GroupValidator.validate("   ", existing),
        )
    }

    @Test
    fun rejectsCaseInsensitiveDuplicate() {
        assertEquals(
            GroupNameResult.Invalid("Name already in use."),
            GroupValidator.validate("fiat", existing),
        )
    }

    @Test
    fun allowsKeepingOwnNameWhenRenaming() {
        assertEquals(
            GroupNameResult.Valid("FIAT"),
            GroupValidator.validate("FIAT", existing, editingGroupId = "g1"),
        )
        assertEquals(
            GroupNameResult.Invalid("Name already in use."),
            GroupValidator.validate("crypto", existing, editingGroupId = "g1"),
        )
    }
}
