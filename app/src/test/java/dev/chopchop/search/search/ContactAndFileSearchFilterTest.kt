package dev.chopchop.search.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests verifying Milestone 5 Contacts and File search filters and helpers.
 */
class ContactAndFileSearchFilterTest {
    private val sampleContacts =
        listOf(
            ContactItem(id = 1L, displayName = "Alice Smith", phoneNumber = "+15551234567"),
            ContactItem(id = 2L, displayName = "Bob Jones", phoneNumber = "+15559876543", nickname = "Bobby"),
            ContactItem(id = 3L, displayName = "Charlie Brown", phoneNumber = "+15555551212"),
            ContactItem(id = 4L, displayName = "David Miller", phoneNumber = "+15552223333"),
            ContactItem(id = 5L, displayName = "Daniel Craig", phoneNumber = "+15554445555"),
            ContactItem(id = 6L, displayName = "Diana Prince", phoneNumber = "+15557778888"),
            ContactItem(id = 7L, displayName = "Edward Norton", phoneNumber = "+15559990000"),
        )

    private val sampleFiles =
        listOf(
            FileItem(
                id = 1L,
                displayName = "Resume.pdf",
                path = "/sdcard/Documents/Resume.pdf",
                mimeType = "application/pdf",
                sizeBytes = 250_000L,
                parentDirectory = "Documents",
            ),
            FileItem(
                id = 2L,
                displayName = "Project_Report.docx",
                path = "/sdcard/Documents/Project_Report.docx",
                mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                sizeBytes = 1_500_000L,
                parentDirectory = "Documents",
            ),
            FileItem(
                id = 3L,
                displayName = "Vacation_Photo.jpg",
                path = "/sdcard/DCIM/Vacation_Photo.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 3_400_000L,
                parentDirectory = "DCIM",
            ),
            FileItem(
                id = 4L,
                displayName = "Podcast_Episode.mp3",
                path = "/sdcard/Podcasts/Podcast_Episode.mp3",
                mimeType = "audio/mpeg",
                sizeBytes = 45_000_000L,
                parentDirectory = "Podcasts",
            ),
            FileItem(
                id = 5L,
                displayName = "Gameplay.mp4",
                path = "/sdcard/Movies/Gameplay.mp4",
                mimeType = "video/mp4",
                sizeBytes = 120_000_000L,
                parentDirectory = "Movies",
            ),
            FileItem(
                id = 6L,
                displayName = "MainActivity.kt",
                path = "/sdcard/Projects/MainActivity.kt",
                mimeType = "text/x-kotlin",
                sizeBytes = 4_500L,
                parentDirectory = "Projects",
            ),
            FileItem(
                id = 7L,
                displayName = "Archive.zip",
                path = "/sdcard/Downloads/Archive.zip",
                mimeType = "application/zip",
                sizeBytes = 8_900_000L,
                parentDirectory = "Downloads",
            ),
            FileItem(
                id = 8L,
                displayName = "Doc1.pdf",
                path = "/sdcard/Doc1.pdf",
                mimeType = "application/pdf",
                sizeBytes = 100L,
                parentDirectory = "sdcard",
            ),
            FileItem(
                id = 9L,
                displayName = "Doc2.pdf",
                path = "/sdcard/Doc2.pdf",
                mimeType = "application/pdf",
                sizeBytes = 200L,
                parentDirectory = "sdcard",
            ),
            FileItem(
                id = 10L,
                displayName = "Doc3.pdf",
                path = "/sdcard/Doc3.pdf",
                mimeType = "application/pdf",
                sizeBytes = 300L,
                parentDirectory = "sdcard",
            ),
        )

    @Test
    fun contactSearchFilter_ranksByDisplayName() {
        val results = ContactSearchFilter.filter(sampleContacts, "Ali")
        assertTrue(results.isNotEmpty())
        assertEquals("Alice Smith", results[0].displayName)
    }

    @Test
    fun contactSearchFilter_matchesByNickname() {
        val results = ContactSearchFilter.filter(sampleContacts, "Bobby")
        assertEquals(1, results.size)
        assertEquals("Bob Jones", results[0].displayName)
        assertEquals("Bobby", results[0].nickname)
    }

    @Test
    fun contactSearchFilter_matchesByPhoneNumberSubstring() {
        val results = ContactSearchFilter.filter(sampleContacts, "1234567")
        assertEquals(1, results.size)
        assertEquals("Alice Smith", results[0].displayName)
    }

    @Test
    fun contactSearchFilter_alphanumericQueryDoesNotMatchPhoneNumbersBySingleDigitSubstring() {
        // "ps5" has digit '5', but contact phone numbers containing '5' must NOT match
        val results = ContactSearchFilter.filter(sampleContacts, "ps5")
        assertTrue(results.isEmpty())
    }

    @Test
    fun contactSearchFilter_isUnboundedByDefault() {
        val manyContacts =
            (1..12).map { index ->
                ContactItem(id = index.toLong(), displayName = "David Contact $index", phoneNumber = "+1555000$index")
            }
        val results = ContactSearchFilter.filter(manyContacts, "David")
        assertEquals(12, results.size)
        assertEquals(SearchConstants.UNBOUNDED, SearchConstants.MAX_SEARCH_CONTACTS)
    }

    @Test
    fun contactSearchFilter_respectsExplicitMaxResults() {
        val manyContacts =
            (1..12).map { index ->
                ContactItem(id = index.toLong(), displayName = "David Contact $index", phoneNumber = "+1555000$index")
            }
        val results = ContactSearchFilter.filter(manyContacts, "David", maxResults = 4)
        assertEquals(4, results.size)
    }

    @Test
    fun contactSearchFilter_rank_returnsDescendingScoresAndValidTiers() {
        val ranked = ContactSearchFilter.rank(sampleContacts, "Da")
        assertTrue(ranked.isNotEmpty())
        assertTrue(ranked.zipWithNext().all { it.first.score >= it.second.score })
        assertEquals(MatchTier.EXACT_OR_PREFIX, ranked[0].tier)
    }

    @Test
    fun contactItem_computesMonogramCorrectly() {
        val contact1 = ContactItem(id = 1L, displayName = "Alice", phoneNumber = "123")
        assertEquals("A", contact1.monogram)

        val contact2 = ContactItem(id = 2L, displayName = "  bob  ", phoneNumber = "456")
        assertEquals("B", contact2.monogram)

        val contact3 = ContactItem(id = 3L, displayName = "123 Person", phoneNumber = "789")
        assertEquals("#", contact3.monogram)

        val contact4 = ContactItem(id = 4L, displayName = "", phoneNumber = "000")
        assertEquals("#", contact4.monogram)
    }

    @Test
    fun fileSearchFilter_ranksByDisplayName() {
        val results = FileSearchFilter.filter(sampleFiles, "Resume")
        assertEquals(1, results.size)
        assertEquals("Resume.pdf", results[0].displayName)
    }

    @Test
    fun fileSearchFilter_matchesWordStartPrefixAndAcronym() {
        val wordStart = FileSearchFilter.filter(sampleFiles, "Report")
        assertTrue(wordStart.isNotEmpty())
        assertEquals("Project_Report.docx", wordStart[0].displayName)

        val acronym = FileSearchFilter.filter(sampleFiles, "PR")
        assertTrue(acronym.isNotEmpty())
        assertEquals("Project_Report.docx", acronym[0].displayName)
    }

    @Test
    fun fileSearchFilter_isUnboundedByDefault() {
        val manyFiles =
            (1..15).map { index ->
                FileItem(
                    id = index.toLong(),
                    displayName = "Document_$index.pdf",
                    path = "/sdcard/Doc_$index.pdf",
                    mimeType = "application/pdf",
                    sizeBytes = 1000L,
                    parentDirectory = "sdcard",
                )
            }
        val results = FileSearchFilter.filter(manyFiles, "Document")
        assertEquals(15, results.size)
        assertEquals(SearchConstants.UNBOUNDED, SearchConstants.MAX_SEARCH_FILES)
    }

    @Test
    fun fileSearchFilter_respectsExplicitMaxResults() {
        val manyFiles =
            (1..15).map { index ->
                FileItem(
                    id = index.toLong(),
                    displayName = "Document_$index.pdf",
                    path = "/sdcard/Doc_$index.pdf",
                    mimeType = "application/pdf",
                    sizeBytes = 1000L,
                    parentDirectory = "sdcard",
                )
            }
        val results = FileSearchFilter.filter(manyFiles, "Document", maxResults = 5)
        assertEquals(5, results.size)
    }

    @Test
    fun fileSearchFilter_rank_returnsDescendingScoresAndValidTiers() {
        val ranked = FileSearchFilter.rank(sampleFiles, "Doc")
        assertTrue(ranked.isNotEmpty())
        assertTrue(ranked.zipWithNext().all { it.first.score >= it.second.score })
        assertEquals(MatchTier.EXACT_OR_PREFIX, ranked[0].tier)
    }

    @Test
    fun resolveFileType_resolvesExpectedTypes() {
        assertEquals(FileType.PDF, resolveFileType("doc.pdf", "application/pdf"))
        assertEquals(FileType.DOCUMENT, resolveFileType("notes.docx", "application/msword"))
        assertEquals(FileType.IMAGE, resolveFileType("photo.png", "image/png"))
        assertEquals(FileType.AUDIO, resolveFileType("song.mp3", "audio/mpeg"))
        assertEquals(FileType.VIDEO, resolveFileType("video.mp4", "video/mp4"))
        assertEquals(FileType.CODE, resolveFileType("Script.kt", "text/x-kotlin"))
        assertEquals(FileType.ARCHIVE, resolveFileType("backup.zip", "application/zip"))
        assertEquals(FileType.OTHER, resolveFileType("unknown.xyz", "application/octet-stream"))
    }

    @Test
    fun formatFileSize_formatsExpectedByteSizes() {
        assertEquals("500 B", formatFileSize(500L))
        assertEquals("2 KB", formatFileSize(2048L))
        assertEquals("1.5 MB", formatFileSize((1.5 * 1024 * 1024).toLong()))
    }
}
