package app.skolko.domain

sealed interface GroupNameResult {
    data class Valid(val name: String) : GroupNameResult
    data class Invalid(val message: String) : GroupNameResult
}

object GroupValidator {
    fun validate(
        rawName: String,
        existingGroups: List<CurrencyGroup>,
        editingGroupId: String? = null,
    ): GroupNameResult {
        val normalized = rawName.trim().replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) {
            return GroupNameResult.Invalid("Enter a group name.")
        }
        val isDuplicate = existingGroups.any {
            it.id != editingGroupId && it.name.equals(normalized, ignoreCase = true)
        }
        if (isDuplicate) {
            return GroupNameResult.Invalid("Name already in use.")
        }
        return GroupNameResult.Valid(normalized)
    }
}
