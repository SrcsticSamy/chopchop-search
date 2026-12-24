package dev.chopchop.search.search

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DeviceFileRepositoryTest {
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
}
