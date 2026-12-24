package dev.chopchop.search.search

import android.app.Application
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import dev.chopchop.search.R
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DeviceFileRepositoryTest {
    @Before
    fun clearFileProviderCache() {
        val field = FileProvider::class.java.getDeclaredField("sCache")
        field.isAccessible = true
        (field.get(null) as? MutableMap<*, *>)?.clear()
    }

    @Test
    fun buildMediaStoreLikeClause_escapesWildcardsAndBackslashesPerToken() {
        val (clause, args) = buildMediaStoreLikeClause("100% _test\\file  report")

        assertEquals(
            "_display_name LIKE ? ESCAPE '\\' AND " +
                "_display_name LIKE ? ESCAPE '\\' AND " +
                "_display_name LIKE ? ESCAPE '\\'",
            clause,
        )
        assertArrayEquals(
            arrayOf("%100\\%%", "%\\_test\\\\file%", "%report%"),
            args,
        )
    }

    @Test
    fun buildMediaStoreLikeClause_handlesThreeTokensWithMixedEscapes() {
        val (clause, args) = buildMediaStoreLikeClause("100%_a\\b c%d")

        assertEquals(
            "_display_name LIKE ? ESCAPE '\\' AND _display_name LIKE ? ESCAPE '\\'",
            clause,
        )
        assertArrayEquals(
            arrayOf("%100\\%\\_a\\\\b%", "%c\\%d%"),
            args,
        )
    }

    @Test
    fun openFile_usesFileProviderForExportsPath_fallsBackToContentUri_andHandlesZeroIdWithoutUri() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val repo = DeviceFileRepository(app)
        try {
            // 1. File under cache/exports/ resolves via FileProvider
            val exportsDir = File(app.cacheDir, "exports").apply { mkdirs() }
            val exportedFile = File(exportsDir, "sample.txt").apply { writeText("hello") }
            val exportedItem =
                FileItem(
                    id = 1L,
                    displayName = "sample.txt",
                    path = exportedFile.absolutePath,
                    mimeType = "text/plain",
                    sizeBytes = 5L,
                    parentDirectory = "exports",
                )
            assertTrue(repo.openFile(exportedItem))
            val startedProviderIntent = Shadows.shadowOf(app).nextStartedActivity
            assertNotNull(startedProviderIntent)
            assertEquals(Intent.ACTION_VIEW, startedProviderIntent.action)
            assertEquals("content", startedProviderIntent.data?.scheme)
            assertTrue(startedProviderIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)

            // 2. Unmapped path falls back to MediaStore contentUri
            val fallbackItem =
                FileItem(
                    id = 42L,
                    displayName = "doc.pdf",
                    path = "/unmapped/private/doc.pdf",
                    mimeType = "application/pdf",
                    sizeBytes = 100L,
                    parentDirectory = "private",
                    contentUri = "content://media/external/file/42",
                )
            assertTrue(repo.openFile(fallbackItem))
            val fallbackIntent = Shadows.shadowOf(app).nextStartedActivity
            assertNotNull(fallbackIntent)
            assertEquals("content://media/external/file/42", fallbackIntent.dataString)

            // 3. Unmapped path with id = 0 and null contentUri returns false cleanly
            val unresolvableItem =
                FileItem(
                    id = 0L,
                    displayName = "missing.bin",
                    path = "/unmapped/private/missing.bin",
                    mimeType = "",
                    sizeBytes = 10L,
                    parentDirectory = "private",
                    contentUri = null,
                )
            assertFalse(repo.openFile(unresolvableItem))
        } finally {
            repo.close()
        }
    }

    @Test
    fun openFile_apkWithInstallPermissionAndReadableFile_launchesPackageInstaller() {
        val app: Application = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app.packageManager).setCanRequestPackageInstalls(true)
        val repo = DeviceFileRepository(app)
        try {
            val exportsDir = File(app.cacheDir, "exports").apply { mkdirs() }
            val apkFile = File(exportsDir, "app.apk").apply { writeText("apk-bytes") }
            val apkItem =
                FileItem(
                    id = 10L,
                    displayName = "app.apk",
                    path = apkFile.absolutePath,
                    mimeType = "application/octet-stream",
                    sizeBytes = 9L,
                    parentDirectory = "exports",
                )

            assertTrue(repo.openFile(apkItem))
            val started = Shadows.shadowOf(app).nextStartedActivity
            assertNotNull(started)
            assertEquals(Intent.ACTION_VIEW, started.action)
            assertEquals("application/vnd.android.package-archive", started.type)
            assertEquals("content", started.data?.scheme)
            assertTrue(started.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        } finally {
            repo.close()
        }
    }

    @Test
    fun openFile_apkWithoutInstallPermission_promptsUnknownSourcesAndShowsToast() {
        val app: Application = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app.packageManager).setCanRequestPackageInstalls(false)
        val repo = DeviceFileRepository(app)
        try {
            val exportsDir = File(app.cacheDir, "exports").apply { mkdirs() }
            val apkFile = File(exportsDir, "app.apk").apply { writeText("apk-bytes") }
            val apkItem =
                FileItem(
                    id = 11L,
                    displayName = "app.apk",
                    path = apkFile.absolutePath,
                    mimeType = "application/vnd.android.package-archive",
                    sizeBytes = 9L,
                    parentDirectory = "exports",
                )

            assertTrue(repo.openFile(apkItem))
            val started = Shadows.shadowOf(app).nextStartedActivity
            assertNotNull(started)
            assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, started.action)
            assertEquals("package:${app.packageName}", started.dataString)
            assertEquals(
                app.getString(R.string.overlay_apk_enable_unknown_sources),
                ShadowToast.getTextOfLatestToast(),
            )
        } finally {
            repo.close()
        }
    }

    @Test
    fun openFile_unreadableApkWithInstallPermission_fallsBackToViewDownloads() {
        val app: Application = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app.packageManager).setCanRequestPackageInstalls(true)
        val repo = DeviceFileRepository(app)
        try {
            val apkItem =
                FileItem(
                    id = 12L,
                    displayName = "missing.apk",
                    path = "/unmapped/private/missing.apk",
                    mimeType = "application/vnd.android.package-archive",
                    sizeBytes = 100L,
                    parentDirectory = "private",
                    contentUri = "content://media/external/file/12",
                )

            assertTrue(repo.openFile(apkItem))
            val started = Shadows.shadowOf(app).nextStartedActivity
            assertNotNull(started)
            assertEquals(DownloadManager.ACTION_VIEW_DOWNLOADS, started.action)
        } finally {
            repo.close()
        }
    }

    @Test
    fun openFile_nonApkWithMissingPrimaryHandler_fallsBackToTextPlain() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val launchedTypes = mutableListOf<String?>()
        val wrapper =
            object : ContextWrapper(app) {
                override fun startActivity(intent: Intent) {
                    launchedTypes.add(intent.type)
                    if (intent.type == "text/csv") {
                        throw ActivityNotFoundException("no csv viewer")
                    }
                }
            }
        val repo = DeviceFileRepository(wrapper)
        try {
            val csvItem =
                FileItem(
                    id = 13L,
                    displayName = "data.csv",
                    path = "/unmapped/private/data.csv",
                    mimeType = "",
                    sizeBytes = 50L,
                    parentDirectory = "private",
                    contentUri = "content://media/external/file/13",
                )

            assertTrue(repo.openFile(csvItem))
            assertEquals(listOf("text/csv", "text/plain"), launchedTypes)
        } finally {
            repo.close()
        }
    }

    @Test
    fun fileMimeResolver_resolvesAndComputesFallbacksForCommonExtensions() {
        assertEquals(
            "application/vnd.android.package-archive",
            FileMimeResolver.resolveMimeType("installer.APK", "application/octet-stream"),
        )
        assertEquals("text/plain", FileMimeResolver.resolveMimeType("README.md", ""))
        assertEquals("application/json", FileMimeResolver.resolveMimeType("config.json", "application/octet-stream"))
        assertEquals("text/csv", FileMimeResolver.resolveMimeType("table.csv", "*/*"))
        assertEquals("application/epub+zip", FileMimeResolver.resolveMimeType("book.epub", ""))
        assertEquals("application/x-7z-compressed", FileMimeResolver.resolveMimeType("archive.7z", ""))
        assertEquals("text/calendar", FileMimeResolver.resolveMimeType("event.ics", ""))
        assertEquals("text/x-vcard", FileMimeResolver.resolveMimeType("contact.vcf", ""))

        assertEquals(emptyList<String>(), FileMimeResolver.fallbackMimeTypes("application/vnd.android.package-archive"))
        assertEquals(listOf("text/plain", "*/*"), FileMimeResolver.fallbackMimeTypes("text/csv"))
        assertEquals(listOf("text/plain", "*/*"), FileMimeResolver.fallbackMimeTypes("application/json"))
        assertEquals(listOf("text/plain", "*/*"), FileMimeResolver.fallbackMimeTypes("text/calendar"))
        assertEquals(listOf("text/vcard", "*/*"), FileMimeResolver.fallbackMimeTypes("text/x-vcard"))
        assertEquals(listOf("*/*"), FileMimeResolver.fallbackMimeTypes("application/epub+zip"))
        assertEquals(listOf("*/*"), FileMimeResolver.fallbackMimeTypes("application/x-7z-compressed"))
    }
}
