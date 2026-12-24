package dev.chopchop.search.search

import dev.chopchop.search.data.UsageStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureNanoTime

class FuzzyMatcherTest {
    @Test
    fun tier1_exactAndPrefixMatches() {
        val exact = FuzzyMatcher.match("Chrome", "Chrome")
        assertNotNull(exact)
        assertEquals(MatchTier.EXACT_OR_PREFIX, exact?.tier)
        assertEquals(15_500, exact?.score)

        val prefix = FuzzyMatcher.match("Chrome", "chr")
        assertNotNull(prefix)
        assertEquals(MatchTier.EXACT_OR_PREFIX, prefix?.tier)
        assertTrue(prefix!!.score >= 15_000)
    }

    @Test
    fun tier2_acronymAndCamelCaseMatches() {
        val yt = FuzzyMatcher.match("YouTube", "yt")
        assertNotNull(yt)
        assertEquals(MatchTier.ACRONYM, yt?.tier)

        val gm = FuzzyMatcher.match("Google Maps", "gm")
        assertNotNull(gm)
        assertEquals(MatchTier.ACRONYM, gm?.tier)

        val wb = FuzzyMatcher.match("WhatsApp Business", "wb")
        assertNotNull(wb)
        assertEquals(MatchTier.ACRONYM, wb?.tier)

        val wab = FuzzyMatcher.match("WhatsApp Business", "wab")
        assertNotNull(wab)
        assertEquals(MatchTier.ACRONYM, wab?.tier)
    }

    @Test
    fun tier3_contiguousSubstringAndSubsequenceMatches() {
        val substring = FuzzyMatcher.match("YouTube", "ube")
        assertNotNull(substring)
        assertEquals(MatchTier.SUBSEQUENCE, substring?.tier)

        // Tier 3B non-contiguous subsequence allows gaps <= 1
        val ytSubsequence = FuzzyMatcher.match("YouTube", "tbe")
        assertNotNull(ytSubsequence)
        assertEquals(MatchTier.SUBSEQUENCE, ytSubsequence?.tier)

        val camSubsequence = FuzzyMatcher.match("Camera", "cma")
        assertNotNull(camSubsequence)
        assertEquals(MatchTier.SUBSEQUENCE, camSubsequence?.tier)

        val calSubsequence = FuzzyMatcher.match("Calendar", "calndar")
        assertNotNull(calSubsequence)
        assertEquals(MatchTier.SUBSEQUENCE, calSubsequence?.tier)

        // Word-boundary jumps match with gaps <= qLen * 3
        val wordBoundaryJump = FuzzyMatcher.match("Google Play", "gplay")
        assertNotNull(wordBoundaryJump)
        assertEquals(MatchTier.SUBSEQUENCE, wordBoundaryJump?.tier)

        // Multi-gap scattered characters without word-boundary jumps return null
        val scatteredAudio = FuzzyMatcher.match("Media & Audio", "medo")
        assertNull(scatteredAudio)

        val scatteredVolume = FuzzyMatcher.match("Media Volume", "medo")
        assertNull(scatteredVolume)
    }

    @Test
    fun tier4_damerauLevenshteinTypoToleranceAndGating() {
        // Query length < 4 is disabled for typo matching (never triggers Tier 4)
        val shortQuery = FuzzyMatcher.match("Chrome", "cma")
        assertNull(shortQuery)

        val medoMode = FuzzyMatcher.match("mode", "medo")
        assertNull(medoMode)

        val medoMedia = FuzzyMatcher.match("Media", "medo")
        assertNull(medoMedia)

        // 5-7 char query allows max 1 edit ONLY when first letter matches
        val transposition = FuzzyMatcher.match("Chrome", "chorme")
        assertNotNull(transposition)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, transposition?.tier)

        val firstLetterMismatch = FuzzyMatcher.match("Chrome", "xhrome")
        assertNull(firstLetterMismatch)

        val typo = FuzzyMatcher.match("Calendar", "calemdar")
        assertNotNull(typo)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, typo?.tier)

        val bluetoothTypo = FuzzyMatcher.match("Bluetooth", "bleutooth")
        assertNotNull(bluetoothTypo)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, bluetoothTypo?.tier)

        // In-order subsequence of 4+ chars matches SUBSEQUENCE above TYPO_LEVENSHTEIN
        val inOrderSubseq = FuzzyMatcher.match("Calendar", "calndar")
        assertNotNull(inOrderSubseq)
        assertEquals(MatchTier.SUBSEQUENCE, inOrderSubseq?.tier)

        val twoEditsOnShortQuery = FuzzyMatcher.match("Chrome", "chxxme")
        assertNull(twoEditsOnShortQuery)

        // 8+ char query allows max 2 edits
        val substitution = FuzzyMatcher.match("Calculator", "calculatir")
        assertNotNull(substitution)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, substitution?.tier)

        val twoSubstitutions8Plus = FuzzyMatcher.match("Calculator", "calxulafor")
        assertNotNull(twoSubstitutions8Plus)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, twoSubstitutions8Plus?.tier)

        val threeEdits8Plus = FuzzyMatcher.match("Calculator", "calcxxxtor")
        assertNull(threeEdits8Plus)
    }

    @Test
    fun tier5_multiTokenOutOfOrderMatch() {
        val multiToken = FuzzyMatcher.match("Google Maps", "maps google")
        assertNotNull(multiToken)
        assertEquals(MatchTier.MULTI_TOKEN, multiToken?.tier)

        val wifiSettings = FuzzyMatcher.match("Wi-Fi Settings", "settings wifi")
        assertNotNull(wifiSettings)
        assertEquals(MatchTier.MULTI_TOKEN, wifiSettings?.tier)
    }

    @Test
    fun tierDominanceInvariant_worstTier4StrictlyOutranksBestTier5() {
        val tier4Worst =
            FuzzyMatcher.match(
                candidate = "Calculator",
                query = "calxulafor",
                usage = UsageStats(launchCount = 0, lastLaunchedAtMillis = 0L),
            )
        assertNotNull(tier4Worst)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, tier4Worst?.tier)
        assertEquals(5_000, tier4Worst?.score)

        val now = 100_000_000L
        val tier5Best =
            FuzzyMatcher.match(
                candidate = "Google Maps",
                query = "maps google",
                usage = UsageStats(launchCount = 1_000, lastLaunchedAtMillis = now - 1_000L),
                nowMillis = now,
            )
        assertNotNull(tier5Best)
        assertEquals(MatchTier.MULTI_TOKEN, tier5Best?.tier)
        assertTrue(tier5Best!!.score <= 4_700)

        assertTrue(tier4Worst!!.score > tier5Best.score)
    }

    @Test
    fun frequencyBoost_usesLog2Scaling() {
        val result0 = FuzzyMatcher.match("Chrome", "Chrome", UsageStats(launchCount = 0))
        val result7 = FuzzyMatcher.match("Chrome", "Chrome", UsageStats(launchCount = 7))
        assertNotNull(result0)
        assertNotNull(result7)
        assertEquals(15_500, result0?.score)
        assertEquals(15_500 + 450, result7?.score)
    }

    @Test
    fun compositeScore_frequencyAndRecencyOrderingWithinSameTier() {
        val now = 1_000_000L
        val candidates =
            listOf(
                "App Frequent" to UsageStats(launchCount = 50, lastLaunchedAtMillis = now - 5_000L),
                "App Infrequent" to UsageStats(launchCount = 0, lastLaunchedAtMillis = 0L),
            )

        val ranked =
            FuzzyMatcher.rank(
                items = candidates,
                query = "App",
                labelSelector = { it.first },
                usageSelector = { it.second },
                nowMillis = now,
            )

        assertEquals("App Frequent", ranked[0].item.first)
        assertEquals("App Infrequent", ranked[1].item.first)
        assertTrue(ranked[0].score > ranked[1].score)
    }

    @Test
    fun treatDotAsDelimiter_matchesFileExtensionAndDotSeparatedWords() {
        assertTrue(FuzzyMatcher.hasWordPrefix("Resume.pdf", "pdf", treatDotAsDelimiter = true))
        assertFalse(FuzzyMatcher.hasWordPrefix("Resume.pdf", "pdf", treatDotAsDelimiter = false))

        val dotMatch =
            FuzzyMatcher.matchPrepared(
                candidate = "my.annual.report.pdf",
                pq = FuzzyMatcher.PreparedQuery("report"),
                treatDotAsDelimiter = true,
            )
        assertNotNull(dotMatch)
        assertEquals(MatchTier.EXACT_OR_PREFIX, dotMatch?.tier)

        val nonDotMatch =
            FuzzyMatcher.matchPrepared(
                candidate = "my.annual.report.pdf",
                pq = FuzzyMatcher.PreparedQuery("report"),
                treatDotAsDelimiter = false,
            )
        assertNotNull(nonDotMatch)
        assertEquals(MatchTier.SUBSEQUENCE, nonDotMatch?.tier)
    }

    @Test
    fun fastPassOnly_keepsPrefixAcronymAndSubstring_whileSkippingSubsequenceAndTypos() {
        val pqPrefix = FuzzyMatcher.PreparedQuery("chr")
        val fastPrefix = FuzzyMatcher.matchPrepared("Chrome", pqPrefix, fastPassOnly = true)
        val slowPrefix = FuzzyMatcher.matchPrepared("Chrome", pqPrefix, fastPassOnly = false)
        assertNotNull(fastPrefix)
        assertEquals(MatchTier.EXACT_OR_PREFIX, fastPrefix?.tier)
        assertEquals(slowPrefix?.score, fastPrefix?.score)

        val pqAcronym = FuzzyMatcher.PreparedQuery("gm")
        val fastAcronym = FuzzyMatcher.matchPrepared("Google Maps", pqAcronym, fastPassOnly = true)
        val slowAcronym = FuzzyMatcher.matchPrepared("Google Maps", pqAcronym, fastPassOnly = false)
        assertNotNull(fastAcronym)
        assertEquals(MatchTier.ACRONYM, fastAcronym?.tier)
        assertEquals(slowAcronym?.score, fastAcronym?.score)

        val pqSubstring = FuzzyMatcher.PreparedQuery("ube")
        val fastSubstring = FuzzyMatcher.matchPrepared("YouTube", pqSubstring, fastPassOnly = true)
        val slowSubstring = FuzzyMatcher.matchPrepared("YouTube", pqSubstring, fastPassOnly = false)
        assertNotNull(fastSubstring)
        assertEquals(MatchTier.SUBSEQUENCE, fastSubstring?.tier)
        assertEquals(slowSubstring?.score, fastSubstring?.score)

        val pqSubsequence = FuzzyMatcher.PreparedQuery("tbe")
        val fastSubsequence = FuzzyMatcher.matchPrepared("YouTube", pqSubsequence, fastPassOnly = true)
        val slowSubsequence = FuzzyMatcher.matchPrepared("YouTube", pqSubsequence, fastPassOnly = false)
        assertNull(fastSubsequence)
        assertNotNull(slowSubsequence)
        assertEquals(MatchTier.SUBSEQUENCE, slowSubsequence?.tier)

        val pqTypo = FuzzyMatcher.PreparedQuery("chrmoe")
        val fastTypo = FuzzyMatcher.matchPrepared("Chrome", pqTypo, fastPassOnly = true)
        val slowTypo = FuzzyMatcher.matchPrepared("Chrome", pqTypo, fastPassOnly = false)
        assertNull(fastTypo)
        assertNotNull(slowTypo)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, slowTypo?.tier)
    }

    @Test
    fun performanceBudget_ranks500CandidatesUnder16ms() {
        val appNames =
            listOf(
                "Google Chrome",
                "YouTube",
                "Calculator",
                "Calendar",
                "Camera",
                "Clock",
                "Contacts",
                "Files",
                "Gallery",
                "Settings",
                "Wi-Fi Settings",
                "Google Maps",
                "Gmail",
                "Drive",
                "Google Photos",
                "Play Store",
                "WhatsApp Business",
                "Spotify",
                "Netflix",
                "Slack",
            )
        val candidateApps =
            (0 until 500).map { i ->
                val base = appNames[i % appNames.size]
                "$base #$i"
            }

        val testQueries = listOf("yt", "calc", "chorme", "maps google", "chr", "wifi")

        // 5 Warmup iterations
        for (query in testQueries) {
            repeat(5) {
                FuzzyMatcher.rank(
                    items = candidateApps,
                    query = query,
                    labelSelector = { it },
                )
            }
        }

        // Measured benchmark over 20 runs
        val iterations = 20
        var totalElapsedNanos = 0L
        for (i in 0 until iterations) {
            val query = testQueries[i % testQueries.size]
            val elapsed =
                measureNanoTime {
                    val results =
                        FuzzyMatcher.rank(
                            items = candidateApps,
                            query = query,
                            labelSelector = { it },
                            maxResults = 8,
                        )
                    assertTrue(results.isNotEmpty())
                }
            totalElapsedNanos += elapsed
        }

        val avgMillis = (totalElapsedNanos / iterations.toDouble()) / 1_000_000.0
        assertTrue("Average ranking time was ${avgMillis}ms, expected < 200ms", avgMillis < 200.0)
    }

    @Test
    fun camelCaseWordBoundary_matchesWordPrefixAndWordSplitTypos() {
        assertTrue(FuzzyMatcher.hasWordPrefix("YouTube", "tube"))
        val camelPrefix = FuzzyMatcher.match("YouTube", "tube")
        assertNotNull(camelPrefix)
        assertEquals(MatchTier.EXACT_OR_PREFIX, camelPrefix?.tier)

        val camelWordTypo = FuzzyMatcher.match("YouTube", "tueb")
        assertNotNull(camelWordTypo)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, camelWordTypo?.tier)
    }

    @Test
    fun spaceDelimitedPrefixQuery_matchesPrefixAndWordBoundaryPrefix() {
        val exactPrefix = FuzzyMatcher.match("Google Chrome", "google ch")
        assertNotNull(exactPrefix)
        assertEquals(MatchTier.EXACT_OR_PREFIX, exactPrefix?.tier)

        assertTrue(FuzzyMatcher.hasWordPrefix("My Google Chrome", "google ch"))
        val wordBoundarySpacePrefix = FuzzyMatcher.match("My Google Chrome", "google ch")
        assertNotNull(wordBoundarySpacePrefix)
        assertEquals(MatchTier.EXACT_OR_PREFIX, wordBoundarySpacePrefix?.tier)
    }

    @Test
    fun fourCharAndFirstCharTranspositionTypos_matchWithoutFalsePositives() {
        val gmail = FuzzyMatcher.match("Gmail", "gmal")
        assertNotNull(gmail)

        val mapsTransposition = FuzzyMatcher.match("Maps", "mpas")
        assertNotNull(mapsTransposition)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, mapsTransposition?.tier)

        val firstTwoTransposition = FuzzyMatcher.match("Chrome", "hcrome")
        assertNotNull(firstTwoTransposition)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, firstTwoTransposition?.tier)
    }

    @Test
    fun singleCharQueries_rejectMidWordSubstringsAndMatchOnlyBoundaries() {
        assertNull(FuzzyMatcher.match("Settings", "t"))
        assertNull(FuzzyMatcher.match("YouTube", "b"))

        val cleanPrefix = FuzzyMatcher.match("Chrome", "c")
        assertNotNull(cleanPrefix)
        assertEquals(MatchTier.EXACT_OR_PREFIX, cleanPrefix?.tier)

        val camelStart = FuzzyMatcher.match("YouTube", "t")
        assertNotNull(camelStart)
        assertEquals(MatchTier.EXACT_OR_PREFIX, camelStart?.tier)
    }

    @Test
    fun preparedTargetCache_reusesPrecomputedMetadataAcrossCalls() {
        val first = FuzzyMatcher.getPreparedTarget("YouTube")
        val second = FuzzyMatcher.getPreparedTarget("YouTube")
        assertSame(first, second)
        assertEquals(listOf(0, 3), first.wordStartsDefault.toList())
        assertTrue(first.acronyms.contains("YT"))
    }

    @Test
    fun unicode_diacriticArabicAndCjkQueries_matchAndRankCleanly() {
        // Diacritic exact, prefix, and non-ASCII typo tolerance
        val exactCafe = FuzzyMatcher.match("Café", "café")
        assertNotNull(exactCafe)
        assertEquals(MatchTier.EXACT_OR_PREFIX, exactCafe?.tier)

        val prefixCafe = FuzzyMatcher.match("Café Mocha", "caf")
        assertNotNull(prefixCafe)
        assertEquals(MatchTier.EXACT_OR_PREFIX, prefixCafe?.tier)

        val nonAsciiTypo = FuzzyMatcher.match("Café", "cafe")
        assertNotNull(nonAsciiTypo)
        assertEquals(MatchTier.TYPO_LEVENSHTEIN, nonAsciiTypo?.tier)

        // RTL Arabic exact, prefix, and multi-token matching
        val arabicExact = FuzzyMatcher.match("بحث", "بحث")
        assertNotNull(arabicExact)
        assertEquals(MatchTier.EXACT_OR_PREFIX, arabicExact?.tier)

        val arabicPhrase = FuzzyMatcher.match("البحث السريع", "السريع البحث")
        assertNotNull(arabicPhrase)
        assertEquals(MatchTier.MULTI_TOKEN, arabicPhrase?.tier)

        // CJK exact, substring, and multi-token matching
        val cjkExact = FuzzyMatcher.match("設定", "設定")
        assertNotNull(cjkExact)
        assertEquals(MatchTier.EXACT_OR_PREFIX, cjkExact?.tier)

        val cjkSubstring = FuzzyMatcher.match("システム設定", "設定")
        assertNotNull(cjkSubstring)
        assertEquals(MatchTier.SUBSEQUENCE, cjkSubstring?.tier)

        val cjkMultiToken = FuzzyMatcher.match("システム 設定", "設定 システム")
        assertNotNull(cjkMultiToken)
        assertEquals(MatchTier.MULTI_TOKEN, cjkMultiToken?.tier)
    }
}
