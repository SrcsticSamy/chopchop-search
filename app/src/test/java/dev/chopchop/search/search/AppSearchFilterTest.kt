package dev.chopchop.search.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests verifying the Milestone 2 search filtering and top hit ranking.
 */
class AppSearchFilterTest {
    private val sampleApps =
        listOf(
            AppItem(label = "Camera", packageName = "com.android.camera", className = "CameraActivity"),
            AppItem(label = "Chrome", packageName = "com.android.chrome", className = "MainActivity"),
            AppItem(label = "Google Chrome", packageName = "com.google.chrome", className = "MainActivity"),
            AppItem(label = "Chromium", packageName = "org.chromium.chrome", className = "MainActivity"),
            AppItem(label = "Calculator", packageName = "com.android.calculator2", className = "Calculator"),
            AppItem(label = "Calendar", packageName = "com.google.android.calendar", className = "AllInOneActivity"),
            AppItem(label = "Clock", packageName = "com.google.android.deskclock", className = "DeskClock"),
            AppItem(label = "Contacts", packageName = "com.google.android.contacts", className = "PeopleActivity"),
            AppItem(label = "Files", packageName = "com.google.android.documentsui", className = "FilesActivity"),
            AppItem(label = "Gallery", packageName = "com.android.gallery3d", className = "GalleryActivity"),
        )

    @Test
    fun filter_withBlankQuery_returnsEmptyList() {
        val results = AppSearchFilter.filter(sampleApps, "   ")
        assertTrue(results.isEmpty())
    }

    @Test
    fun filter_ranksPrefixMatchesAheadOfSubstringMatches() {
        val results = AppSearchFilter.filter(sampleApps, "chrom")

        // Prefix matches: "Chrome", "Chromium"
        // Substring match: "Google Chrome"
        assertEquals(3, results.size)
        assertEquals("Chrome", results[0].label)
        assertEquals("Chromium", results[1].label)
        assertEquals("Google Chrome", results[2].label)
    }

    @Test
    fun filter_isCaseInsensitive() {
        val lowerResults = AppSearchFilter.filter(sampleApps, "calc")
        val upperResults = AppSearchFilter.filter(sampleApps, "CALC")

        assertEquals(1, lowerResults.size)
        assertEquals("Calculator", lowerResults[0].label)
        assertEquals(lowerResults, upperResults)
    }

    @Test
    fun filter_enforcesMaxResultsCap() {
        val manyApps =
            (1..15).map { index ->
                AppItem(
                    label = "Test App $index",
                    packageName = "com.test.app$index",
                    className = "MainActivity",
                )
            }

        val results = AppSearchFilter.filter(manyApps, "Test", maxResults = 8)
        assertEquals(8, results.size)
    }

    @Test
    fun filter_isUnboundedByDefault() {
        val manyApps =
            (1..15).map { index ->
                AppItem(
                    label = "Test App $index",
                    packageName = "com.test.app$index",
                    className = "MainActivity",
                )
            }

        val results = AppSearchFilter.filter(manyApps, "Test")
        assertEquals(15, results.size)
        assertEquals(SearchConstants.UNBOUNDED, SearchConstants.MAX_SEARCH_APPS)
    }

    @Test
    fun rank_returnsDescendingScoresAndMatchTiers() {
        val ranked = AppSearchFilter.rank(sampleApps, "chrom")
        assertTrue(ranked.isNotEmpty())
        assertTrue(ranked.zipWithNext().all { it.first.score >= it.second.score })
        assertEquals(MatchTier.EXACT_OR_PREFIX, ranked[0].tier)
    }

    @Test
    fun findTopHit_returnsFirstPrefixMatch() {
        val topHit = AppSearchFilter.findTopHit(sampleApps, "ch")
        assertEquals("Chrome", topHit?.label)
    }

    @Test
    fun findTopHit_withNoPrefixMatch_returnsNull() {
        val topHit = AppSearchFilter.findTopHit(sampleApps, "Google")
        // "Google Chrome" starts with "Google"
        assertEquals("Google Chrome", topHit?.label)

        // Substring-only query has no prefix matches
        val noPrefixTopHit = AppSearchFilter.findTopHit(sampleApps, "deskclock")
        assertNull(noPrefixTopHit)
    }

    @Test
    fun findTopHit_withBlankQuery_returnsNull() {
        assertNull(AppSearchFilter.findTopHit(sampleApps, ""))
        assertNull(AppSearchFilter.findTopHit(sampleApps, "   "))
    }
}
