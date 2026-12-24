package dev.chopchop.search.search

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DeviceContactsRepositoryTest {
    private lateinit var app: Application
    private lateinit var provider: FakeContactsContentProvider

    private class FakeContactsContentProvider : ContentProvider() {
        var phoneRows: List<Array<Any?>> = emptyList()
        var nicknameRows: List<Array<Any?>> = emptyList()

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? =
            when (uri) {
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI -> {
                    MatrixCursor(
                        arrayOf(
                            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                            ContactsContract.CommonDataKinds.Phone.NUMBER,
                            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                            ContactsContract.CommonDataKinds.Phone.STARRED,
                            ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY,
                            ContactsContract.CommonDataKinds.Phone.IS_PRIMARY,
                        ),
                    ).apply {
                        phoneRows.forEach { addRow(it) }
                    }
                }
                ContactsContract.Data.CONTENT_URI -> {
                    MatrixCursor(
                        arrayOf(
                            ContactsContract.Data.CONTACT_ID,
                            ContactsContract.CommonDataKinds.Nickname.NAME,
                        ),
                    ).apply {
                        nicknameRows.forEach { addRow(it) }
                    }
                }
                else -> null
            }

        override fun getType(uri: Uri): String? = null

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri? = null

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        provider = FakeContactsContentProvider()
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, provider)
    }

    @Test
    fun permissionDenied_clearsContactsAndReportsNoPermission() {
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.READ_CONTACTS)
        val repo = DeviceContactsRepository(app)
        try {
            assertFalse(repo.hasContactsPermission())
            repo.refreshContacts()
            assertTrue(repo.contacts.value.isEmpty())
        } finally {
            repo.close()
        }
    }

    @Test
    fun refreshContacts_deduplicatesCanonicalPhoneNumbers_prefersPrimary_andForceReloads() =
        runBlocking {
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
            provider.phoneRows =
                listOf(
                    arrayOf(1L, "Alice", "555-123-4567", null, 1, 0, 0),
                    arrayOf(1L, "Alice", "+1 (555) 123-4567", null, 1, 1, 1),
                    arrayOf(2L, "Bob", "+1 555 987 6543", null, 0, 0, 0),
                )
            provider.nicknameRows =
                listOf(
                    arrayOf(1L, "Ali"),
                )

            val repo = DeviceContactsRepository(app)
            try {
                assertTrue(repo.hasContactsPermission())
                repo.refreshContacts()

                val loaded = withTimeout(5_000) { repo.contacts.first { it.isNotEmpty() } }
                assertEquals(2, loaded.size)
                val alice = loaded.first { it.id == 1L }
                assertEquals("+1 (555) 123-4567", alice.phoneNumber)
                assertTrue(alice.isPrimary)
                assertTrue(alice.isStarred)
                assertEquals("Ali", alice.nickname)

                // Update provider rows without firing ContentObserver -> non-force refresh is skipped
                provider.phoneRows =
                    listOf(
                        arrayOf(3L, "Charlie", "+1 555 222 3333", null, 0, 0, 0),
                    )
                repo.refreshContacts(force = false)
                assertEquals(2, repo.contacts.value.size)

                // Force refresh picks up updated contacts
                repo.refreshContacts(force = true)
                val reloaded =
                    withTimeout(5_000) {
                        repo.contacts.first { list -> list.any { it.displayName == "Charlie" } }
                    }
                assertEquals(1, reloaded.size)
                assertEquals("Charlie", reloaded.first().displayName)
            } finally {
                repo.close()
            }
        }
}
