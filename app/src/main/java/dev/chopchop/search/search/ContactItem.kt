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
 */
data class ContactItem(
    val id: Long,
    val displayName: String,
    val phoneNumber: String,
    val nickname: String? = null,
    val photoUri: String? = null,
    val digitsOnlyPhone: String = phoneNumber.filter { it.isDigit() },
    val isStarred: Boolean = false,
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
}
