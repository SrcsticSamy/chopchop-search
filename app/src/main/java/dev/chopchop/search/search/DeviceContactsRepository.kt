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
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "DeviceContactsRepo"

private val PHONE_PROJECTION =
    arrayOf(
        ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
        ContactsContract.CommonDataKinds.Phone.STARRED,
        ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY,
        ContactsContract.CommonDataKinds.Phone.IS_PRIMARY,
    )
private const val PHONE_SORT_ORDER = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"

private val NICKNAME_PROJECTION =
    arrayOf(
        ContactsContract.Data.CONTACT_ID,
        ContactsContract.CommonDataKinds.Nickname.NAME,
    )
private const val NICKNAME_SELECTION = "${ContactsContract.Data.MIMETYPE} = ?"
private val NICKNAME_SELECTION_ARGS = arrayOf(ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)

/**
 * Android ContactsContract source adapter backing [SearchCatalog].
 */
internal class DeviceContactsRepository(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
) : Closeable {
    private val _contacts = MutableStateFlow<List<ContactItem>>(emptyList())
    val contacts: StateFlow<List<ContactItem>> = _contacts.asStateFlow()

    private val dirtyVersion = AtomicInteger(1)

    @Volatile
    private var loadedVersion = 0
    private val isRefreshing = AtomicBoolean(false)

    @Volatile
    private var lastPermissionGranted = false
    private var contentObserver: ContentObserver? = null
    private var observerThread: HandlerThread? = null

    init {
        val thread = HandlerThread("device-contacts-observer").apply { start() }
        try {
            val handler = Handler(thread.looper)
            val observer =
                object : ContentObserver(handler) {
                    override fun onChange(selfChange: Boolean) {
                        dirtyVersion.incrementAndGet()
                    }
                }
            context.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                observer,
            )
            observerThread = thread
            contentObserver = observer
        } catch (e: Exception) {
            DiagnosticsLogger.warn(TAG, "Failed to register contacts observer: ${e.message}")
            runCatching { thread.quitSafely() }
        }
    }

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED

    fun isDirty(): Boolean =
        loadedVersion != dirtyVersion.get() ||
            (_contacts.value.isEmpty() && hasContactsPermission()) ||
            (hasContactsPermission() != lastPermissionGranted)

    fun refreshContacts(force: Boolean = false) {
        val currentPermission = hasContactsPermission()
        if (!currentPermission) {
            lastPermissionGranted = false
            loadedVersion = 0
            _contacts.value = emptyList()
            return
        }
        val targetVersion = dirtyVersion.get()
        if (!force && loadedVersion == targetVersion && _contacts.value.isNotEmpty() && lastPermissionGranted) {
            return
        }
        if (!isRefreshing.compareAndSet(false, true)) return

        coroutineScope.launch(Dispatchers.IO) {
            try {
                val queryVersion = dirtyVersion.get()
                val queried = queryContacts()
                lastPermissionGranted = true
                _contacts.value = queried
                loadedVersion = queryVersion
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                DiagnosticsLogger.warn(TAG, "Contacts query blocked by permission: ${e.message}")
            } catch (e: Exception) {
                DiagnosticsLogger.error(TAG, "Contacts query failed", e)
            } finally {
                isRefreshing.set(false)
            }
        }
    }

    private suspend fun queryContacts(): List<ContactItem> =
        context.contentResolver
            .query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                PHONE_PROJECTION,
                null,
                null,
                PHONE_SORT_ORDER,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use emptyList<ContactItem>()

                val nicknamesByContactId = queryNicknames()
                val count = maxOf(cursor.count, 0)
                val resultList = ArrayList<ContactItem>(count)
                val seenIndexByKey = HashMap<Pair<Long, String>, Int>(count)

                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                val starredIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                val superPrimaryIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY)
                val primaryIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.IS_PRIMARY)

                var rowCount = 0
                do {
                    if (rowCount and 63 == 0) {
                        currentCoroutineContext().ensureActive()
                    }
                    rowCount++

                    val contactId = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                    val rawNumber = if (numberIdx >= 0) cursor.getString(numberIdx) ?: "" else ""
                    val photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                    val isStarred = if (starredIdx >= 0) cursor.getInt(starredIdx) != 0 else false
                    val isSuperPrimary = if (superPrimaryIdx >= 0) cursor.getInt(superPrimaryIdx) != 0 else false
                    val isPrimaryFlag = if (primaryIdx >= 0) cursor.getInt(primaryIdx) != 0 else false
                    val isPrimary = isSuperPrimary || isPrimaryFlag

                    val canonicalKey = canonicalPhoneKey(rawNumber)
                    if (canonicalKey.isNotBlank()) {
                        val dedupeKey = Pair(contactId, canonicalKey)
                        val existingIndex = seenIndexByKey[dedupeKey]
                        val item =
                            ContactItem(
                                id = contactId,
                                displayName = displayName.ifBlank { rawNumber },
                                phoneNumber = rawNumber,
                                nickname = nicknamesByContactId[contactId],
                                photoUri = photoUri,
                                digitsOnlyPhone = rawNumber.filter { it.isDigit() },
                                isStarred = isStarred,
                                isPrimary = isPrimary,
                            )
                        if (existingIndex == null) {
                            seenIndexByKey[dedupeKey] = resultList.size
                            resultList.add(item)
                        } else if (isPrimary && !resultList[existingIndex].isPrimary) {
                            resultList[existingIndex] = item
                        }
                    }
                } while (cursor.moveToNext())

                resultList
            } ?: emptyList()

    private fun queryNicknames(): Map<Long, String> {
        val map = mutableMapOf<Long, String>()
        runCatching {
            context.contentResolver
                .query(
                    ContactsContract.Data.CONTENT_URI,
                    NICKNAME_PROJECTION,
                    NICKNAME_SELECTION,
                    NICKNAME_SELECTION_ARGS,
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
        }.onFailure { e ->
            if (e is CancellationException) throw e
            if (e !is SecurityException) {
                DiagnosticsLogger.warn(TAG, "Nickname query failed: ${e.message}")
            }
        }
        return map
    }

    fun dialContact(contact: ContactItem): Boolean =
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
        }.onFailure { e ->
            DiagnosticsLogger.warn(TAG, "Failed contact intent: ${e.message}")
        }.getOrDefault(false)

    fun messageContact(contact: ContactItem): Boolean =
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
        }.onFailure { e ->
            DiagnosticsLogger.warn(TAG, "Failed contact intent: ${e.message}")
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

    override fun close() = unregister()
}
