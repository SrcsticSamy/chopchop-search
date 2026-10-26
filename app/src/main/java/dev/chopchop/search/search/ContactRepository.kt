package dev.chopchop.search.search

import kotlinx.coroutines.flow.StateFlow

/**
 * Repository interface contract for querying and dispatching direct actions on contacts.
 */
interface ContactRepository {
    /**
     * Hot reactive stream of cached device contacts.
     */
    val contacts: StateFlow<List<ContactItem>>

    /**
     * Dispatches a phone call intent for the given contact.
     *
     * @param contact The target contact.
     * @return True if the intent was successfully dispatched; false otherwise.
     */
    fun dialContact(contact: ContactItem): Boolean

    /**
     * Dispatches an SMS/messaging intent for the given contact.
     *
     * @param contact The target contact.
     * @return True if the intent was successfully dispatched; false otherwise.
     */
    fun messageContact(contact: ContactItem): Boolean

    /**
     * Triggers an asynchronous re-query of device contacts.
     */
    fun refreshContacts()

    /**
     * Returns true if READ_CONTACTS permission is granted.
     */
    fun hasContactsPermission(): Boolean
}
