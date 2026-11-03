package dev.chopchop.search.search

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Concrete implementation of [ContactRepository] backed by Android ContactsContract.
 */
class DeviceContactsRepository(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
) : ContactRepository {
    private val _contacts = MutableStateFlow<List<ContactItem>>(emptyList())
    override val contacts: StateFlow<List<ContactItem>> = _contacts.asStateFlow()

    private val isDirty = AtomicBoolean(true)
    private val isRefreshing = AtomicBoolean(false)

    @Volatile
    private var lastPermissionGranted = false
    private var contentObserver: ContentObserver? = null
    private var observerThread: HandlerThread? = null

    init {
        runCatching {
            val thread = HandlerThread("device-contacts-observer").apply { start() }
            observerThread = thread
            val handler = Handler(thread.looper)
            val observer =
                object : ContentObserver(handler) {
                    override fun onChange(selfChange: Boolean) {
                        isDirty.set(true)
                    }
                }
            context.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                observer,
            )
            contentObserver = observer
        }
        refreshContacts()
    }

    override fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED

    fun isDirty(): Boolean =
        isDirty.get() || (_contacts.value.isEmpty() && hasContactsPermission()) || (hasContactsPermission() != lastPermissionGranted)

    override fun refreshContacts() {
        val currentPermission = hasContactsPermission()
        if (!currentPermission) {
            lastPermissionGranted = false
            _contacts.value = emptyList()
            return
        }
        if (!isDirty.get() && _contacts.value.isNotEmpty() && lastPermissionGranted) {
            return
        }
        if (!isRefreshing.compareAndSet(false, true)) return

        coroutineScope.launch(Dispatchers.IO) {
            try {
                lastPermissionGranted = true
                isDirty.set(false)
                _contacts.value = queryContacts()
            } finally {
                isRefreshing.set(false)
            }
        }
    }

    private fun queryContacts(): List<ContactItem> {
        val nicknamesByContactId = queryNicknames()
        val resultList = mutableListOf<ContactItem>()
        val seenKeys = mutableSetOf<Pair<Long, String>>()

        val projection =
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            )

        runCatching {
            context.contentResolver
                .query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC",
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                    val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                    while (cursor.moveToNext()) {
                        val contactId = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                        val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                        val rawNumber = if (numberIdx >= 0) cursor.getString(numberIdx) ?: "" else ""
                        val photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null

                        val normalizedNumber = rawNumber.filter { !it.isWhitespace() }
                        val dedupeKey = Pair(contactId, normalizedNumber)
                        if (normalizedNumber.isNotBlank() && seenKeys.add(dedupeKey)) {
                            val nickname = nicknamesByContactId[contactId]
                            resultList.add(
                                ContactItem(
                                    id = contactId,
                                    displayName = displayName.ifBlank { rawNumber },
                                    phoneNumber = rawNumber,
                                    nickname = nickname,
                                    photoUri = photoUri,
                                ),
                            )
                        }
                    }
                }
        }

        return resultList
    }

    private fun queryNicknames(): Map<Long, String> {
        val map = mutableMapOf<Long, String>()
        val projection =
            arrayOf(
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.CommonDataKinds.Nickname.NAME,
            )
        val selection = "${ContactsContract.Data.MIMETYPE} = ?"
        val selectionArgs = arrayOf(ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)

        runCatching {
            context.contentResolver
                .query(
                    ContactsContract.Data.CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    null,
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Nickname.NAME)
                    while (cursor.moveToNext()) {
                        val contactId = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                        val nickname = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                        if (contactId >= 0 && !nickname.isNullOrBlank()) {
                            map[contactId] = nickname
                        }
                    }
                }
        }
        return map
    }

    override fun dialContact(contact: ContactItem): Boolean =
        runCatching {
            val intent =
                Intent(
                    Intent.ACTION_DIAL,
                    Uri.fromParts("tel", contact.phoneNumber, null),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(intent)
            true
        }.getOrDefault(false)

    override fun messageContact(contact: ContactItem): Boolean =
        runCatching {
            val intent =
                Intent(
                    Intent.ACTION_SENDTO,
                    Uri.fromParts("smsto", contact.phoneNumber, null),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(intent)
            true
        }.getOrDefault(false)

    fun unregister() {
        contentObserver?.let { observer ->
            runCatching {
                context.contentResolver.unregisterContentObserver(observer)
            }
            contentObserver = null
        }
        observerThread?.let { thread ->
            runCatching { thread.quitSafely() }
            observerThread = null
        }
    }

    companion object {
        @Volatile
        private var instance: DeviceContactsRepository? = null

        fun getInstance(context: Context): DeviceContactsRepository =
            instance ?: synchronized(this) {
                instance ?: DeviceContactsRepository(context.applicationContext).also { instance = it }
            }
    }
}
