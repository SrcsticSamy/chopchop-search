package dev.chopchop.search.search

/**
 * Immutable domain representation of a device contact.
 *
 * Pure Kotlin data structure with no Android platform dependencies.
 *
 * @param id Unique contact identifier in Android ContactsContract.
 * @param displayName Formatted primary display name of the contact.
 * @param phoneNumber Primary phone number for calling or messaging.
 * @param nickname Optional user-assigned nickname or alias.
 * @param photoUri Optional content URI pointing to thumbnail photo.
 * @param digitsOnlyPhone Precomputed digits-only phone number for fast numeric search filtering.
 * @param isStarred Whether the contact is marked as a starred favorite.
 * @param isPrimary Whether this phone row is marked as primary or super-primary in ContactsContract.
 */
data class ContactItem(
    val id: Long,
    val displayName: String,
    val phoneNumber: String,
    val nickname: String? = null,
    val photoUri: String? = null,
    val digitsOnlyPhone: String = phoneNumber.filter { it.isDigit() },
    val isStarred: Boolean = false,
    val isPrimary: Boolean = false,
) {
    /**
     * Monogram initial character representing the contact in avatar badges.
     * Returns the uppercase first letter of the trimmed display name, or "#" if non-letter/blank.
     */
    val monogram: String
        get() {
            val trimmed = displayName.trim()
            if (trimmed.isEmpty()) return "#"
            val firstChar = trimmed.first()
            return if (firstChar.isLetter()) {
                firstChar.uppercaseChar().toString()
            } else {
                "#"
            }
        }

    internal val preparedDisplayName: PreparedTarget by lazy(LazyThreadSafetyMode.PUBLICATION) {
        PreparedTarget.from(displayName)
    }

    internal val preparedNickname: PreparedTarget? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        nickname?.let(PreparedTarget::from)
    }
}

/**
 * Returns a canonical deduplication key for a phone number so formatting and country-code
 * variants such as `+1 (555) 123-4567` and `555-123-4567` collapse to the same key.
 */
fun canonicalPhoneKey(rawNumber: String): String {
    val digits = rawNumber.filter { it.isDigit() }
    return when {
        digits.length >= 10 -> digits.takeLast(10)
        digits.isNotEmpty() -> digits
        else -> rawNumber.filter { !it.isWhitespace() }
    }
}
