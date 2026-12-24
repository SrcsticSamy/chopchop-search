package dev.chopchop.search.search

import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.UsageStats
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEngineTest {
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

    private val sampleSettings = SystemSettingsCatalog.entries

    @Test
    fun zeroState_blankQuery_sortsAppsByFrequencyRecencyAndLabel_andCapsAllCategoriesAtFour() =
        runTest {
            val engine = SearchEngine()
            val apps =
                listOf(
                    AppItem("Alpha", "p.alpha", "c.Alpha"),
                    AppItem("Beta", "p.beta", "c.Beta"),
                    AppItem("Gamma", "p.gamma", "c.Gamma"),
                    AppItem("Delta", "p.delta", "c.Delta"),
                    AppItem("Epsilon", "p.epsilon", "c.Epsilon"),
                )
            val appUsage =
                mapOf(
                    // Gamma has highest launch count (20) -> 1st
                    "p.gamma" to UsageStats(launchCount = 20, lastLaunchedAtMillis = 1_000L),
                    // Beta and Alpha have launch count 5, but Beta is more recent (2000 > 1000) -> Beta 2nd, Alpha 3rd
                    "p.beta" to UsageStats(launchCount = 5, lastLaunchedAtMillis = 2_000L),
                    "p.alpha" to UsageStats(launchCount = 5, lastLaunchedAtMillis = 1_000L),
                    // Delta and Epsilon have 0 usage -> alphabetical label order ("delta" < "epsilon") -> Delta 4th
                )

            val request =
                SearchQueryRequest(
                    query = "   ",
                    apps = apps,
                    contacts = sampleContacts,
                    files = sampleFiles,
                    settings = sampleSettings,
                    appUsage = appUsage,
                )

            val snapshot = engine.search(request)

            assertTrue(snapshot.isZeroState)
            assertEquals("   ", snapshot.query)
            assertEquals(listOf("Gamma", "Beta", "Alpha", "Delta"), snapshot.zeroStateApps.map { it.label })
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, snapshot.zeroStateApps.size)
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, snapshot.zeroStateSettings.size)
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, snapshot.zeroStateContacts.size)
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, snapshot.zeroStateFiles.size)
            assertTrue(snapshot.appResults.isEmpty())
            assertTrue(snapshot.settingResults.isEmpty())
            assertTrue(snapshot.contactResults.isEmpty())
            assertTrue(snapshot.fileResults.isEmpty())
            assertNull(snapshot.topAppHit)
            assertNull(snapshot.topApp)
            assertNull(snapshot.topSetting)
            assertNull(snapshot.topContact)
            assertNull(snapshot.topFile)
            assertEquals(SearchCategory.APPS, snapshot.defaultCategory)
            assertEquals(SearchCategory.APPS, snapshot.autoJumpCategory)
        }

    @Test
    fun zeroState_disabledCategories_returnEmptyListsAndCanonicalDefaultCategory() =
        runTest {
            val engine = SearchEngine()
            val request =
                SearchQueryRequest(
                    query = "",
                    apps = sampleApps,
                    contacts = sampleContacts,
                    files = sampleFiles,
                    settings = sampleSettings,
                    enabledCategories = setOf(SearchCategory.SETTINGS, SearchCategory.FILES),
                )

            val snapshot = engine.search(request)

            assertTrue(snapshot.isZeroState)
            assertTrue(snapshot.zeroStateApps.isEmpty())
            assertTrue(snapshot.zeroStateContacts.isEmpty())
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, snapshot.zeroStateSettings.size)
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, snapshot.zeroStateFiles.size)
            assertEquals(SearchCategory.SETTINGS, snapshot.defaultCategory)
            assertEquals(SearchCategory.SETTINGS, snapshot.autoJumpCategory)

            val emptyCategoriesRequest =
                SearchQueryRequest(
                    query = "",
                    apps = sampleApps,
                    contacts = sampleContacts,
                    files = sampleFiles,
                    settings = sampleSettings,
                    enabledCategories = emptySet(),
                )
            val emptySnapshot = engine.search(emptyCategoriesRequest)
            assertTrue(emptySnapshot.isZeroState)
            assertTrue(emptySnapshot.zeroStateApps.isEmpty())
            assertTrue(emptySnapshot.zeroStateSettings.isEmpty())
            assertTrue(emptySnapshot.zeroStateContacts.isEmpty())
            assertTrue(emptySnapshot.zeroStateFiles.isEmpty())
            assertEquals(SearchCategory.APPS, emptySnapshot.defaultCategory)
            assertEquals(SearchCategory.APPS, emptySnapshot.autoJumpCategory)
        }

    @Test
    fun apps_ranksPrefixAheadOfSubstring_isCaseInsensitive_andSplitsHeroFromRemaining() =
        runTest {
            val engine = SearchEngine()
            val request =
                SearchQueryRequest(
                    query = "chrom",
                    apps = sampleApps,
                )

            val snapshot = engine.search(request)

            // Prefix matches: "Chrome", "Chromium"; Substring match: "Google Chrome"
            assertEquals(3, snapshot.appResults.size)
            assertEquals("Chrome", snapshot.appResults[0].label)
            assertEquals("Chromium", snapshot.appResults[1].label)
            assertEquals("Google Chrome", snapshot.appResults[2].label)

            // Hero extraction
            assertEquals("Chrome", snapshot.topAppHit?.label)
            assertEquals("Chrome", snapshot.topApp?.label)
            assertEquals(listOf("Chromium", "Google Chrome"), snapshot.remainingApps.map { it.label })
            assertEquals(3, snapshot.matchCountFor(SearchCategory.APPS))

            // Case insensitivity
            val lowerSnapshot = engine.search(request.copy(query = "calc"))
            val upperSnapshot = engine.search(request.copy(query = "CALC"))
            assertEquals(1, lowerSnapshot.appResults.size)
            assertEquals("Calculator", lowerSnapshot.appResults[0].label)
            assertEquals(lowerSnapshot.appResults, upperSnapshot.appResults)
        }

    @Test
    fun apps_topAppHit_requiresPrefixAcronymOr2000ScoreGap() =
        runTest {
            val engine = SearchEngine()

            // 1. Prefix query: "ch" gives prefix tier hit on "Chrome"
            val prefixSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "ch",
                        apps = sampleApps,
                    ),
                )
            assertEquals("Chrome", prefixSnapshot.topAppHit?.label)
            assertEquals("Chrome", prefixSnapshot.topApp?.label)

            // 2. Substring matches with score gap < 2000:
            // "Super Clock" and "Ultra Clock" both match "lock" as substring.
            // Neither is exact/prefix or acronym. Gap between them is small (< 2000).
            val clockApps =
                listOf(
                    AppItem(label = "Super Clock", packageName = "com.super.clock", className = "MainActivity"),
                    AppItem(label = "Ultra Clock", packageName = "com.ultra.clock", className = "MainActivity"),
                )
            val substringSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "lock",
                        apps = clockApps,
                    ),
                )
            assertEquals(2, substringSnapshot.appResults.size)
            // topAppHit is null because it lacks prefix/acronym and gap is < 2000
            assertNull(substringSnapshot.topAppHit)
            // But topApp falls back to appResults.firstOrNull()
            assertEquals("Super Clock", substringSnapshot.topApp?.label)
            assertEquals(listOf("Ultra Clock"), substringSnapshot.remainingApps.map { it.label })

            // 3. Substring match with score gap >= 2000 (single hit, secondScore is 0):
            val singleSubstringApp =
                listOf(
                    AppItem(label = "Super Clock", packageName = "com.super.clock", className = "MainActivity"),
                )
            val singleSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "lock",
                        apps = singleSubstringApp,
                    ),
                )
            assertEquals("Super Clock", singleSnapshot.topAppHit?.label)
            assertEquals("Super Clock", singleSnapshot.topApp?.label)
            assertTrue(singleSnapshot.remainingApps.isEmpty())
        }

    @Test
    fun contacts_matchesDisplayNameNicknameAndPhoneDigits_whileRejectingAlphanumericFalsePositives() =
        runTest {
            val engine = SearchEngine()

            // Display name match
            val nameSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Ali",
                        contacts = sampleContacts,
                    ),
                )
            assertTrue(nameSnapshot.contactResults.isNotEmpty())
            assertEquals("Alice Smith", nameSnapshot.contactResults[0].displayName)

            // Nickname match
            val nickSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Bobby",
                        contacts = sampleContacts,
                    ),
                )
            assertEquals(1, nickSnapshot.contactResults.size)
            assertEquals("Bob Jones", nickSnapshot.contactResults[0].displayName)
            assertEquals("Bobby", nickSnapshot.contactResults[0].nickname)

            // Phone digits match
            val phoneSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "1234567",
                        contacts = sampleContacts,
                    ),
                )
            assertEquals(1, phoneSnapshot.contactResults.size)
            assertEquals("Alice Smith", phoneSnapshot.contactResults[0].displayName)

            // Alphanumeric query "ps5" must NOT match single digit phone numbers containing '5'
            val alphanumericSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "ps5",
                        contacts = sampleContacts,
                    ),
                )
            assertTrue(alphanumericSnapshot.contactResults.isEmpty())
        }

    @Test
    fun files_matchesDisplayNameDotWordPrefixAndAcronym_andFallsBackToTypoWhenFewerThanThreeFastHits() =
        runTest {
            val engine = SearchEngine()

            // Display name prefix: "Resume" -> Resume.pdf
            val resumeSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Resume",
                        files = sampleFiles,
                    ),
                )
            assertEquals(1, resumeSnapshot.fileResults.size)
            assertEquals("Resume.pdf", resumeSnapshot.fileResults[0].displayName)

            // Word-start prefix after delimiter: "Report" -> Project_Report.docx
            val reportSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Report",
                        files = sampleFiles,
                    ),
                )
            assertTrue(reportSnapshot.fileResults.isNotEmpty())
            assertEquals("Project_Report.docx", reportSnapshot.fileResults[0].displayName)

            // Word-start prefix after dot (treatDotAsDelimiter = true): "pdf"
            val pdfSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "pdf",
                        files = sampleFiles,
                    ),
                )
            assertTrue(pdfSnapshot.fileResults.isNotEmpty())
            assertTrue(pdfSnapshot.fileResults.all { it.displayName.endsWith(".pdf") })

            // Acronym: "PR" -> Project_Report.docx
            val acronymSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "PR",
                        files = sampleFiles,
                    ),
                )
            assertTrue(acronymSnapshot.fileResults.isNotEmpty())
            assertEquals("Project_Report.docx", acronymSnapshot.fileResults[0].displayName)

            // Typo fallback when fewer than 3 fast hits:
            // "Resmue" (len 6 >= 4, Damerau distance 1 to "Resume")
            val typoSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Resmue",
                        files = sampleFiles,
                    ),
                )
            assertTrue(typoSnapshot.fileResults.isNotEmpty())
            assertEquals("Resume.pdf", typoSnapshot.fileResults[0].displayName)
        }

    @Test
    fun files_mergesAndDeduplicatesDeepFilesByPath_whenFilesCategoryEnabled() =
        runTest {
            val engine = SearchEngine()
            val shallowFiles =
                listOf(
                    FileItem(
                        id = 1L,
                        displayName = "FileA.pdf",
                        path = "/sdcard/FileA.pdf",
                        mimeType = "application/pdf",
                        sizeBytes = 100L,
                        parentDirectory = "sdcard",
                    ),
                    FileItem(
                        id = 2L,
                        displayName = "FileB.pdf",
                        path = "/sdcard/FileB.pdf",
                        mimeType = "application/pdf",
                        sizeBytes = 200L,
                        parentDirectory = "sdcard",
                    ),
                )
            val deepFiles =
                listOf(
                    // Duplicate path with shallow file
                    FileItem(
                        id = 99L,
                        displayName = "FileA Duplicate.pdf",
                        path = "/sdcard/FileA.pdf",
                        mimeType = "application/pdf",
                        sizeBytes = 100L,
                        parentDirectory = "sdcard",
                    ),
                    FileItem(
                        id = 3L,
                        displayName = "FileC.pdf",
                        path = "/sdcard/FileC.pdf",
                        mimeType = "application/pdf",
                        sizeBytes = 300L,
                        parentDirectory = "sdcard",
                    ),
                )

            val enabledSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "File",
                        files = shallowFiles,
                        deepFiles = deepFiles,
                        enabledCategories = setOf(SearchCategory.FILES),
                    ),
                )

            assertEquals(3, enabledSnapshot.fileResults.size)
            assertEquals(
                listOf("/sdcard/FileA.pdf", "/sdcard/FileB.pdf", "/sdcard/FileC.pdf"),
                enabledSnapshot.fileResults.map { it.path },
            )

            // When FILES category is disabled, files and deepFiles are ignored
            val disabledSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "File",
                        files = shallowFiles,
                        deepFiles = deepFiles,
                        enabledCategories = setOf(SearchCategory.APPS),
                    ),
                )
            assertTrue(disabledSnapshot.fileResults.isEmpty())
        }

    @Test
    fun filterFiles_respectsMaxResultsCap() {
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

        val capped = SearchEngine.filterFiles(manyFiles, "Document", maxResults = 5)
        assertEquals(5, capped.size)

        val defaultCapped = SearchEngine.filterFiles(manyFiles, "Document")
        assertEquals(15, defaultCapped.size)
        assertTrue(15 <= SearchEngine.MAX_DEEP_SEARCH_FILES)
    }

    @Test
    fun settings_prioritizesDirectTitleOverSynonyms_andToleratesTypos() =
        runTest {
            val engine = SearchEngine()

            // Direct title matches
            val wifiSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Wi-Fi",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(wifiSnapshot.settingResults.isNotEmpty())
            assertEquals("Wi-Fi", wifiSnapshot.settingResults[0].title)

            // Direct title prioritized over keywords/synonyms:
            val displaySnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Display",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(displaySnapshot.settingResults.isNotEmpty())
            assertEquals("Display", displaySnapshot.settingResults[0].title)

            // Synonyms: hotspot, tethering
            val hotspotSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "hotspot",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(hotspotSnapshot.settingResults.isNotEmpty())
            assertTrue(hotspotSnapshot.settingResults.any { it.title.contains("Hotspot", ignoreCase = true) })

            val tetheringSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "tethering",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(tetheringSnapshot.settingResults.isNotEmpty())
            assertTrue(tetheringSnapshot.settingResults.any { it.title.contains("Hotspot", ignoreCase = true) })

            // Synonym: dns
            val dnsSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "dns",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(dnsSnapshot.settingResults.isNotEmpty())
            assertTrue(dnsSnapshot.settingResults.any { it.title == "VPN" || it.title == "Network & Internet" })

            // Synonym: glyph
            val glyphSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "glyph",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(glyphSnapshot.settingResults.isNotEmpty())
            assertTrue(glyphSnapshot.settingResults.any { it.title.contains("Wallpaper", ignoreCase = true) })

            // Synonym: refresh rate -> Display
            val refreshSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "refresh rate",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(refreshSnapshot.settingResults.isNotEmpty())
            assertEquals("Display", refreshSnapshot.settingResults[0].title)

            // Tolerates typos: "blutooth" -> Bluetooth
            val typoSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "blutooth",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(typoSnapshot.settingResults.isNotEmpty())
            assertEquals("Bluetooth", typoSnapshot.settingResults[0].title)
        }

    @Test
    fun settings_secondaryTextUsesFastPassOnly_rejectsLooseTyposAndLooseSubsequencesOnKeywordsAndSummaries() =
        runTest {
            val engine = SearchEngine()

            // 1. Title typo matches: "bleutooth" -> Bluetooth (title typo tolerance remains)
            val titleTypoSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "bleutooth",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(titleTypoSnapshot.settingResults.isNotEmpty())
            assertEquals("Bluetooth", titleTypoSnapshot.settingResults[0].title)

            // 2. Direct prefix/substring on keywords works (fast pass):
            // "broadband" matches Wi-Fi
            val keywordFastSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "broadband",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(keywordFastSnapshot.settingResults.isNotEmpty())
            assertEquals("Wi-Fi", keywordFastSnapshot.settingResults[0].title)

            // 3. Typo on keyword: "broadbandd" (1 edit from "broadband", length 10)
            // MUST NOT match keywords because keywords use fastPassOnly = true!
            val keywordTypoSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "broadbandd",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(keywordTypoSnapshot.settingResults.isEmpty())

            // 4. Loose typo on summary: "prefrence" vs summary "System settings & configuration" / keywords
            val summaryTypoSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "prefrence",
                        settings = sampleSettings,
                    ),
                )
            assertTrue(summaryTypoSnapshot.settingResults.isEmpty())
        }

    @Test
    fun bestTierFor_returnsTopMatchTierPerCategory_andNullOnZeroStateOrNoMatch() =
        runTest {
            val engine = SearchEngine()

            // Query "Calculator":
            // Apps: "Calculator" -> EXACT_OR_PREFIX
            // Settings: none
            // Contacts: none
            // Files: none
            val calculatorSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Calculator",
                        apps = sampleApps,
                        contacts = sampleContacts,
                        files = sampleFiles,
                        settings = sampleSettings,
                    ),
                )
            assertEquals(MatchTier.EXACT_OR_PREFIX, calculatorSnapshot.topAppTier)
            assertEquals(MatchTier.EXACT_OR_PREFIX, calculatorSnapshot.bestTierFor(SearchCategory.APPS))
            assertNull(calculatorSnapshot.topSettingTier)
            assertNull(calculatorSnapshot.bestTierFor(SearchCategory.SETTINGS))
            assertNull(calculatorSnapshot.topContactTier)
            assertNull(calculatorSnapshot.bestTierFor(SearchCategory.CONTACTS))
            assertNull(calculatorSnapshot.topFileTier)
            assertNull(calculatorSnapshot.bestTierFor(SearchCategory.FILES))

            // Query "Wi-Fi":
            // Settings: "Wi-Fi" -> EXACT_OR_PREFIX
            val wifiSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Wi-Fi",
                        apps = sampleApps,
                        contacts = sampleContacts,
                        files = sampleFiles,
                        settings = sampleSettings,
                    ),
                )
            assertEquals(MatchTier.EXACT_OR_PREFIX, wifiSnapshot.topSettingTier)
            assertEquals(MatchTier.EXACT_OR_PREFIX, wifiSnapshot.bestTierFor(SearchCategory.SETTINGS))

            // Query "bleutooth":
            // Settings: "Bluetooth" -> TYPO_LEVENSHTEIN
            val bluetoothSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "bleutooth",
                        settings = sampleSettings,
                    ),
                )
            assertEquals(MatchTier.TYPO_LEVENSHTEIN, bluetoothSnapshot.topSettingTier)
            assertEquals(MatchTier.TYPO_LEVENSHTEIN, bluetoothSnapshot.bestTierFor(SearchCategory.SETTINGS))

            // Zero state: all best tiers are null
            val zeroSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "",
                        apps = sampleApps,
                        settings = sampleSettings,
                    ),
                )
            assertNull(zeroSnapshot.topAppTier)
            assertNull(zeroSnapshot.bestTierFor(SearchCategory.APPS))
            assertNull(zeroSnapshot.topSettingTier)
            assertNull(zeroSnapshot.bestTierFor(SearchCategory.SETTINGS))
            assertNull(zeroSnapshot.topContactTier)
            assertNull(zeroSnapshot.bestTierFor(SearchCategory.CONTACTS))
            assertNull(zeroSnapshot.topFileTier)
            assertNull(zeroSnapshot.bestTierFor(SearchCategory.FILES))
        }

    @Test
    fun autoJump_prefersAppsWhenAppMatchIsAtLeastSubsequenceTier() =
        runTest {
            val engine = SearchEngine()
            // App has substring match ("tube" in "YouTube" -> SUBSEQUENCE tier)
            // Contact has exact match ("tube" -> EXACT_OR_PREFIX tier with higher score)
            // Auto-jump MUST prefer Apps because app matches at SUBSEQUENCE tier!
            val apps = listOf(AppItem("YouTube", "com.google.android.youtube", "MainActivity"))
            val contacts = listOf(ContactItem(id = 1L, displayName = "tube", phoneNumber = "12345"))

            val snapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "tube",
                        apps = apps,
                        contacts = contacts,
                    ),
                )

            assertEquals(1, snapshot.appResults.size)
            assertEquals(1, snapshot.contactResults.size)
            assertEquals(SearchCategory.APPS, snapshot.autoJumpCategory)
        }

    @Test
    fun autoJump_jumpsToHighestScoringNonAppsCategory_whenAppsEmptyOrWeakTypoOnly() =
        runTest {
            val engine = SearchEngine()

            // Case A: apps empty, contact has exact match
            val emptyAppsSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Alice",
                        apps = emptyList(),
                        contacts = sampleContacts,
                        files = sampleFiles,
                        settings = sampleSettings,
                    ),
                )
            assertEquals(SearchCategory.CONTACTS, emptyAppsSnapshot.autoJumpCategory)

            // Case B: app has only weak typo (TYPO_LEVENSHTEIN tier), while contact has exact/prefix match
            // Query "calemdar" has typo match on "Calendar" app (TYPO_LEVENSHTEIN tier, score ~ 5500)
            // Contact "Calemdar Contact" has prefix match (EXACT_OR_PREFIX tier, score ~ 15000)
            val weakApp = listOf(AppItem("Calendar", "com.google.calendar", "MainActivity"))
            val strongContact = listOf(ContactItem(id = 10L, displayName = "Calemdar Contact", phoneNumber = "999"))

            val weakSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "calemdar",
                        apps = weakApp,
                        contacts = strongContact,
                    ),
                )
            assertEquals(1, weakSnapshot.appResults.size)
            assertEquals(1, weakSnapshot.contactResults.size)
            assertEquals(SearchCategory.CONTACTS, weakSnapshot.autoJumpCategory)
        }

    @Test
    fun autoJump_fallsBackToCanonicalEnabledCategory_whenNoMatchesExist() =
        runTest {
            val engine = SearchEngine()

            // Query with zero matches anywhere, all categories enabled -> falls back to APPS
            val allEnabledSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "zzzyyyxxxnonexistent",
                        apps = sampleApps,
                        contacts = sampleContacts,
                        files = sampleFiles,
                        settings = sampleSettings,
                    ),
                )
            assertEquals(SearchCategory.APPS, allEnabledSnapshot.autoJumpCategory)
            assertEquals(SearchCategory.APPS, allEnabledSnapshot.defaultCategory)

            // Zero matches, APPS disabled, SETTINGS and CONTACTS enabled -> falls back to canonical first (SETTINGS)
            val settingsFirstSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "zzzyyyxxxnonexistent",
                        apps = sampleApps,
                        contacts = sampleContacts,
                        files = sampleFiles,
                        settings = sampleSettings,
                        enabledCategories = setOf(SearchCategory.SETTINGS, SearchCategory.CONTACTS),
                    ),
                )
            assertEquals(SearchCategory.SETTINGS, settingsFirstSnapshot.autoJumpCategory)
            assertEquals(SearchCategory.SETTINGS, settingsFirstSnapshot.defaultCategory)
        }

    @Test
    fun search_reusesCachedResultsForIdenticalReferences_andInvalidatesWhenUsageOrDeepFilesChange() =
        runTest {
            val engine = SearchEngine()
            val initialRequest =
                SearchQueryRequest(
                    query = "chrom",
                    apps = sampleApps,
                    contacts = sampleContacts,
                    files = sampleFiles,
                    settings = sampleSettings,
                )

            val s1 = engine.search(initialRequest)

            // Repeat call with identical list references and same trimmed query (differing only in whitespace)
            val whitespaceRequest = initialRequest.copy(query = "  chrom  ")
            val s2 = engine.search(whitespaceRequest)

            // Result lists should be referentially identical (cached!)
            assertSame(s1.appResults, s2.appResults)
            assertSame(s1.contactResults, s2.contactResults)
            assertSame(s1.fileResults, s2.fileResults)
            assertSame(s1.settingResults, s2.settingResults)
            assertEquals("  chrom  ", s2.query)

            // Invalidation when appUsage changes
            val usageChangedRequest =
                initialRequest.copy(
                    appUsage = mapOf("com.android.chrome" to UsageStats(launchCount = 50)),
                )
            val s3 = engine.search(usageChangedRequest)
            assertNotSame(s1.appResults, s3.appResults)

            // Invalidation when deepFiles changes
            val deepFilesChangedRequest =
                initialRequest.copy(
                    deepFiles =
                        listOf(
                            FileItem(
                                id = 999L,
                                displayName = "Chromium_Logs.txt",
                                path = "/sdcard/Chromium_Logs.txt",
                                mimeType = "text/plain",
                                sizeBytes = 100L,
                                parentDirectory = "sdcard",
                            ),
                        ),
                )
            val s4 = engine.search(deepFilesChangedRequest)
            assertNotSame(s1.fileResults, s4.fileResults)
            assertTrue(s4.fileResults.any { it.displayName == "Chromium_Logs.txt" })
        }

    @Test
    fun domainHelpers_contactMonogram_fileType_andFileSizeFormatting() {
        // ContactItem.monogram
        val contact1 = ContactItem(id = 1L, displayName = "Alice", phoneNumber = "123")
        assertEquals("A", contact1.monogram)

        val contact2 = ContactItem(id = 2L, displayName = "  bob  ", phoneNumber = "456")
        assertEquals("B", contact2.monogram)

        val contact3 = ContactItem(id = 3L, displayName = "123 Person", phoneNumber = "789")
        assertEquals("#", contact3.monogram)

        val contact4 = ContactItem(id = 4L, displayName = "", phoneNumber = "000")
        assertEquals("#", contact4.monogram)

        // resolveFileType
        assertEquals(FileType.PDF, resolveFileType("doc.pdf", "application/pdf"))
        assertEquals(FileType.DOCUMENT, resolveFileType("notes.docx", "application/msword"))
        assertEquals(FileType.IMAGE, resolveFileType("photo.png", "image/png"))
        assertEquals(FileType.AUDIO, resolveFileType("song.mp3", "audio/mpeg"))
        assertEquals(FileType.VIDEO, resolveFileType("video.mp4", "video/mp4"))
        assertEquals(FileType.CODE, resolveFileType("Script.kt", "text/x-kotlin"))
        assertEquals(FileType.ARCHIVE, resolveFileType("backup.zip", "application/zip"))
        assertEquals(FileType.OTHER, resolveFileType("unknown.xyz", "application/octet-stream"))

        // formatFileSize
        assertEquals("500 B", formatFileSize(500L))
        assertEquals("2 KB", formatFileSize(2048L))
        assertEquals("1.5 MB", formatFileSize((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun zeroState_settings_sortsRecentlyUsedFirstAndFallsBackToCatalogOrder() =
        runTest {
            val engine = SearchEngine()
            val settings =
                listOf(
                    SettingItem(id = "s_wifi", title = "Wi-Fi", intentAction = "act_wifi"),
                    SettingItem(id = "s_bt", title = "Bluetooth", intentAction = "act_bt"),
                    SettingItem(id = "s_display", title = "Display", intentAction = "act_display"),
                    SettingItem(id = "s_sound", title = "Sound", intentAction = "act_sound"),
                    SettingItem(id = "s_battery", title = "Battery", intentAction = "act_battery"),
                    SettingItem(id = "s_storage", title = "Storage", intentAction = "act_storage"),
                )
            val settingUsage =
                mapOf(
                    "s_sound" to UsageStats(launchCount = 1, lastLaunchedAtMillis = 10_000L),
                    "s_battery" to UsageStats(launchCount = 1, lastLaunchedAtMillis = 5_000L),
                    "s_bt" to UsageStats(launchCount = 3, lastLaunchedAtMillis = 5_000L),
                )

            val request =
                SearchQueryRequest(
                    query = "",
                    settings = settings,
                    settingUsage = settingUsage,
                    enabledCategories = setOf(SearchCategory.SETTINGS),
                )

            val snapshot = engine.search(request)

            assertEquals(
                listOf("s_sound", "s_bt", "s_battery", "s_wifi"),
                snapshot.zeroStateSettings.map { it.id },
            )
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, snapshot.zeroStateSettings.size)
        }

    @Test
    fun zeroState_contacts_sortsStarredFirstThenUsageThenAlphabetical_andCapsAtFour() =
        runTest {
            val engine = SearchEngine()
            val contacts =
                listOf(
                    ContactItem(id = 1L, displayName = "Eve", phoneNumber = "111", isStarred = false),
                    ContactItem(id = 2L, displayName = "Zara", phoneNumber = "222", isStarred = true),
                    ContactItem(id = 3L, displayName = "Bob", phoneNumber = "333", isStarred = true),
                    ContactItem(id = 4L, displayName = "Alice", phoneNumber = "444", isStarred = false),
                    ContactItem(id = 5L, displayName = "Charlie", phoneNumber = "555", isStarred = false),
                    ContactItem(id = 6L, displayName = "Adam", phoneNumber = "666", isStarred = false),
                )
            val contactUsage =
                mapOf(
                    3L to UsageStats(launchCount = 5, lastLaunchedAtMillis = 1_000L),
                    1L to UsageStats(launchCount = 10, lastLaunchedAtMillis = 5_000L),
                    4L to UsageStats(launchCount = 10, lastLaunchedAtMillis = 2_000L),
                )

            val request =
                SearchQueryRequest(
                    query = "",
                    contacts = contacts,
                    contactUsage = contactUsage,
                    enabledCategories = setOf(SearchCategory.CONTACTS),
                )

            val snapshot = engine.search(request)

            assertEquals(
                listOf("Bob", "Zara", "Eve", "Alice"),
                snapshot.zeroStateContacts.map { it.displayName },
            )
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, snapshot.zeroStateContacts.size)
        }

    @Test
    fun activeSearch_contactsAndSettings_boostFrequentlyAndRecentlyUsedWithinSameTier() =
        runTest {
            val engine = SearchEngine()
            val contacts =
                listOf(
                    ContactItem(id = 10L, displayName = "Dan Alpha", phoneNumber = "1234567"),
                    ContactItem(id = 20L, displayName = "Dan Beta", phoneNumber = "1234568"),
                )
            val settings =
                listOf(
                    SettingItem(id = "opt_a", title = "Network Options", intentAction = "act_a"),
                    SettingItem(id = "opt_b", title = "Network Sharing", intentAction = "act_b"),
                )

            val contactUsage =
                mapOf(
                    20L to UsageStats(launchCount = 20, lastLaunchedAtMillis = System.currentTimeMillis()),
                )

            val settingUsage =
                mapOf(
                    "opt_b" to UsageStats(launchCount = 15, lastLaunchedAtMillis = System.currentTimeMillis()),
                )

            val snapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Dan",
                        contacts = contacts,
                        settings = settings,
                        contactUsage = contactUsage,
                        settingUsage = settingUsage,
                    ),
                )

            assertEquals(listOf("Dan Beta", "Dan Alpha"), snapshot.contactResults.map { it.displayName })

            val settingsSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Network",
                        contacts = contacts,
                        settings = settings,
                        contactUsage = contactUsage,
                        settingUsage = settingUsage,
                    ),
                )

            assertEquals(listOf("Network Sharing", "Network Options"), settingsSnapshot.settingResults.map { it.title })
        }

    @Test
    fun activeSearch_phoneQuery_boostsFrequentlyUsedContacts() =
        runTest {
            val engine = SearchEngine()
            val contacts =
                listOf(
                    ContactItem(id = 101L, displayName = "Person Alpha", phoneNumber = "5551111"),
                    ContactItem(id = 102L, displayName = "Person Beta", phoneNumber = "5552222"),
                )

            val contactUsage =
                mapOf(
                    102L to UsageStats(launchCount = 25, lastLaunchedAtMillis = System.currentTimeMillis()),
                )

            val snapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "555",
                        contacts = contacts,
                        contactUsage = contactUsage,
                    ),
                )

            assertEquals(listOf("Person Beta", "Person Alpha"), snapshot.contactResults.map { it.displayName })
        }

    @Test
    fun search_invalidatesCacheWhenSettingUsageOrContactUsageChanges() =
        runTest {
            val engine = SearchEngine()
            val baseRequest =
                SearchQueryRequest(
                    query = "Dan",
                    contacts =
                        listOf(
                            ContactItem(id = 1L, displayName = "Dan Alpha", phoneNumber = "111"),
                            ContactItem(id = 2L, displayName = "Dan Beta", phoneNumber = "222"),
                        ),
                    settings =
                        listOf(
                            SettingItem(id = "s1", title = "Dan Setting 1", intentAction = "a1"),
                            SettingItem(id = "s2", title = "Dan Setting 2", intentAction = "a2"),
                        ),
                )

            val s1 = engine.search(baseRequest)

            val s2 =
                engine.search(
                    baseRequest.copy(
                        contactUsage = mapOf(2L to UsageStats(launchCount = 10, lastLaunchedAtMillis = 1000L)),
                    ),
                )
            assertNotSame(s1.contactResults, s2.contactResults)

            val s3 =
                engine.search(
                    baseRequest.copy(
                        settingUsage = mapOf("s2" to UsageStats(launchCount = 10, lastLaunchedAtMillis = 1000L)),
                    ),
                )
            assertNotSame(s1.settingResults, s3.settingResults)
        }

    @Test
    fun zeroState_recentSwitcherApps_usesRecentPackagesWhenProvided_maintainsOrder_andExcludesZeroStateApps() =
        runTest {
            val engine = SearchEngine()
            val apps =
                (1..12).map { i ->
                    AppItem(
                        label = "App $i",
                        packageName = "pkg.$i",
                        className = "Activity$i",
                    )
                }
            val appUsage =
                mapOf(
                    "pkg.1" to UsageStats(launchCount = 100, lastLaunchedAtMillis = 10_000L),
                    "pkg.2" to UsageStats(launchCount = 90, lastLaunchedAtMillis = 9_000L),
                    "pkg.3" to UsageStats(launchCount = 80, lastLaunchedAtMillis = 8_000L),
                    "pkg.4" to UsageStats(launchCount = 70, lastLaunchedAtMillis = 7_000L),
                )
            val recentPackages =
                listOf("pkg.10", "pkg.1", "pkg.9", "pkg.2", "pkg.8", "pkg.7", "pkg.6", "pkg.5", "pkg.4", "pkg.3")

            val request =
                SearchQueryRequest(
                    query = "",
                    apps = apps,
                    appUsage = appUsage,
                    recentPackages = recentPackages,
                )

            val snapshot = engine.search(request)

            assertTrue(snapshot.isZeroState)
            assertEquals(listOf("pkg.1", "pkg.2", "pkg.3", "pkg.4"), snapshot.zeroStateApps.map { it.packageName })
            // Excludes pkg.1, pkg.2, pkg.3, pkg.4 because they are in zeroStateApps (Frequent), capped at MAX_RECENT_SWITCHER_APPS (4)
            assertEquals(
                listOf("pkg.10", "pkg.9", "pkg.8", "pkg.7"),
                snapshot.recentSwitcherApps.map { it.packageName },
            )
            assertEquals(SearchEngine.MAX_RECENT_SWITCHER_APPS, snapshot.recentSwitcherApps.size)
        }

    @Test
    fun zeroState_recentSwitcherApps_fallsBackToAppUsageWhenRecentPackagesEmpty_excludingZeroStateApps() =
        runTest {
            val engine = SearchEngine()
            val apps =
                (1..10).map { i ->
                    AppItem(
                        label = "App $i",
                        packageName = "pkg.$i",
                        className = "Activity$i",
                    )
                }
            val appUsage =
                mapOf(
                    "pkg.1" to UsageStats(launchCount = 100, lastLaunchedAtMillis = 1_000L),
                    "pkg.2" to UsageStats(launchCount = 1, lastLaunchedAtMillis = 9_000L),
                    "pkg.3" to UsageStats(launchCount = 2, lastLaunchedAtMillis = 5_000L),
                    "pkg.4" to UsageStats(launchCount = 5, lastLaunchedAtMillis = 8_000L),
                    "pkg.5" to UsageStats(launchCount = 10, lastLaunchedAtMillis = 2_000L),
                    "pkg.6" to UsageStats(launchCount = 3, lastLaunchedAtMillis = 7_000L),
                    "pkg.7" to UsageStats(launchCount = 4, lastLaunchedAtMillis = 6_000L),
                    "pkg.8" to UsageStats(launchCount = 8, lastLaunchedAtMillis = 4_000L),
                    "pkg.9" to UsageStats(launchCount = 9, lastLaunchedAtMillis = 3_000L),
                    "pkg.10" to UsageStats(launchCount = 50, lastLaunchedAtMillis = 0L),
                )

            val request =
                SearchQueryRequest(
                    query = "",
                    apps = apps,
                    appUsage = appUsage,
                    recentPackages = emptyList(),
                )

            val snapshot = engine.search(request)

            assertTrue(snapshot.isZeroState)
            // zeroStateApps: pkg.1, pkg.10, pkg.5, pkg.9
            // recentSwitcherApps: pkg.2, pkg.4, pkg.6, pkg.7 (excluding frequent apps, capped at 4)
            assertEquals(
                listOf("pkg.2", "pkg.4", "pkg.6", "pkg.7"),
                snapshot.recentSwitcherApps.map { it.packageName },
            )
            assertEquals(SearchEngine.MAX_RECENT_SWITCHER_APPS, snapshot.recentSwitcherApps.size)
        }

    @Test
    fun zeroState_recentSwitcherApps_emptyWhenAppsCategoryDisabled() =
        runTest {
            val engine = SearchEngine()
            val apps =
                listOf(
                    AppItem(label = "App 1", packageName = "pkg.1", className = "Activity1"),
                    AppItem(label = "App 2", packageName = "pkg.2", className = "Activity2"),
                )
            val appUsage =
                mapOf(
                    "pkg.1" to UsageStats(launchCount = 10, lastLaunchedAtMillis = 5_000L),
                )

            val requestWithRecentPackages =
                SearchQueryRequest(
                    query = "",
                    apps = apps,
                    appUsage = appUsage,
                    recentPackages = listOf("pkg.1"),
                    enabledCategories = setOf(SearchCategory.SETTINGS),
                )
            val snapshot1 = engine.search(requestWithRecentPackages)
            assertTrue(snapshot1.recentSwitcherApps.isEmpty())

            val requestWithFallback =
                SearchQueryRequest(
                    query = "",
                    apps = apps,
                    appUsage = appUsage,
                    recentPackages = emptyList(),
                    enabledCategories = setOf(SearchCategory.SETTINGS),
                )
            val snapshot2 = engine.search(requestWithFallback)
            assertTrue(snapshot2.recentSwitcherApps.isEmpty())
        }

    @Test
    fun hiddenApps_excludedFromZeroStateAppsRecentSwitcherAppsAndAppResults() =
        runTest {
            val engine = SearchEngine()
            val apps =
                listOf(
                    AppItem(label = "Camera", packageName = "pkg.camera", className = "CameraActivity"),
                    AppItem(label = "Calendar", packageName = "pkg.calendar", className = "CalendarActivity"),
                    AppItem(label = "Calculator", packageName = "pkg.calc", className = "CalcActivity"),
                    AppItem(label = "Clock", packageName = "pkg.clock", className = "ClockActivity"),
                    AppItem(label = "Contacts", packageName = "pkg.contacts", className = "ContactsActivity"),
                    AppItem(label = "Dialer", packageName = "pkg.dialer", className = "DialerActivity"),
                    AppItem(label = "Chrome", packageName = "pkg.chrome", className = "ChromeActivity"),
                )
            val appUsage =
                mapOf(
                    "pkg.camera" to UsageStats(launchCount = 50, lastLaunchedAtMillis = 5_000L),
                    "pkg.calendar" to UsageStats(launchCount = 40, lastLaunchedAtMillis = 4_000L),
                    "pkg.calc" to UsageStats(launchCount = 30, lastLaunchedAtMillis = 3_000L),
                    "pkg.clock" to UsageStats(launchCount = 20, lastLaunchedAtMillis = 2_000L),
                    "pkg.contacts" to UsageStats(launchCount = 10, lastLaunchedAtMillis = 1_000L),
                    "pkg.chrome" to UsageStats(launchCount = 15, lastLaunchedAtMillis = 6_000L),
                )
            val hidden = setOf("pkg.camera", "pkg.chrome")

            val zeroSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "",
                        apps = apps,
                        appUsage = appUsage,
                        recentPackages = listOf("pkg.chrome", "pkg.dialer", "pkg.camera"),
                        hiddenApps = hidden,
                    ),
                )
            assertEquals(
                listOf("pkg.calendar", "pkg.calc", "pkg.clock", "pkg.contacts"),
                zeroSnapshot.zeroStateApps.map { it.packageName },
            )
            assertEquals(listOf("pkg.dialer"), zeroSnapshot.recentSwitcherApps.map { it.packageName })

            // Also verify recentSwitcherApps fallback path excludes hiddenApps
            val fallbackZeroSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "",
                        apps = apps + AppItem(label = "Compass", packageName = "pkg.compass", className = "CompassActivity"),
                        appUsage = appUsage + ("pkg.compass" to UsageStats(launchCount = 1, lastLaunchedAtMillis = 9_000L)),
                        recentPackages = emptyList(),
                        hiddenApps = hidden,
                    ),
                )
            assertTrue(fallbackZeroSnapshot.zeroStateApps.none { it.packageName in hidden })
            assertEquals(listOf("pkg.compass"), fallbackZeroSnapshot.recentSwitcherApps.map { it.packageName })

            val activeSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "c",
                        apps = apps,
                        appUsage = appUsage,
                        hiddenApps = hidden,
                    ),
                )
            assertTrue(activeSnapshot.appResults.none { it.packageName in hidden })
            assertTrue(activeSnapshot.appResults.any { it.packageName == "pkg.calendar" })
        }

    @Test
    fun search_preservesCacheWhenAppsReferenceAndHiddenAppsUnchanged_andInvalidatesOnHiddenAppsChange() =
        runTest {
            val engine = SearchEngine()
            val initialRequest =
                SearchQueryRequest(
                    query = "chrom",
                    apps = sampleApps,
                    contacts = sampleContacts,
                    files = sampleFiles,
                    settings = sampleSettings,
                    hiddenApps = setOf("com.google.chrome"),
                )

            val s1 = engine.search(initialRequest)
            assertEquals(listOf("Chrome", "Chromium"), s1.appResults.map { it.label })

            val s2 = engine.search(initialRequest.copy(query = "  chrom  ", hiddenApps = setOf("com.google.chrome")))
            assertSame(s1.appResults, s2.appResults)
            assertSame(s1.contactResults, s2.contactResults)
            assertSame(s1.fileResults, s2.fileResults)
            assertSame(s1.settingResults, s2.settingResults)

            val s3 = engine.search(initialRequest.copy(hiddenApps = emptySet()))
            assertNotSame(s1.appResults, s3.appResults)
            assertEquals(listOf("Chrome", "Chromium", "Google Chrome"), s3.appResults.map { it.label })
        }

    @Test
    fun search_injectedClockDetermines48HourRecencyBoostBoundary() =
        runTest {
            val baseLaunchMillis = 1_000_000_000L
            val fortyEightHoursMs = 48L * 3600_000L
            var nowMillis = baseLaunchMillis + fortyEightHoursMs
            val engine = SearchEngine(clock = { nowMillis })

            val apps =
                listOf(
                    AppItem(label = "Alpha A", packageName = "pkg.a", className = "A"),
                    AppItem(label = "Alpha B", packageName = "pkg.b", className = "B"),
                )
            val appUsage =
                mapOf(
                    // Alpha A launched 1ms earlier -> at now = base + 48h, age is 48h + 1ms (expired)
                    "pkg.a" to UsageStats(launchCount = 1, lastLaunchedAtMillis = baseLaunchMillis - 1L),
                    // Alpha B launched at base -> at now = base + 48h, age is exactly 48h (eligible for +400)
                    "pkg.b" to UsageStats(launchCount = 1, lastLaunchedAtMillis = baseLaunchMillis),
                )

            val withinWindowSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "Alpha",
                        apps = apps,
                        appUsage = appUsage,
                    ),
                )
            assertEquals(listOf("Alpha B", "Alpha A"), withinWindowSnapshot.appResults.map { it.label })

            // Advance clock by 1ms so Alpha B crosses past 48h; clear cache via query change or usage change
            nowMillis += 1L
            val expiredWindowSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "alpha",
                        apps = apps,
                        appUsage = appUsage.toMap(),
                    ),
                )
            assertEquals(listOf("Alpha A", "Alpha B"), expiredWindowSnapshot.appResults.map { it.label })
        }

    @Test
    fun canonicalPhoneKey_normalizesFormattedAndCountryCodeVariants() {
        assertEquals("5551234567", canonicalPhoneKey("+1 (555) 123-4567"))
        assertEquals("5551234567", canonicalPhoneKey("555-123-4567"))
        assertEquals("5551234567", canonicalPhoneKey("(555) 123 4567"))
        assertEquals("5551234", canonicalPhoneKey("555-1234"))
        assertEquals("06", canonicalPhoneKey("*#06#"))
        assertEquals("abc", canonicalPhoneKey(" a b c "))
        assertEquals("", canonicalPhoneKey("   "))
    }

    @Test
    fun zeroState_contacts_deduplicatesMultiNumberContactsByIdPreferringPrimary_whileActiveSearchKeepsDistinctNumbers() =
        runTest {
            val engine = SearchEngine()
            val contacts =
                listOf(
                    ContactItem(id = 1L, displayName = "Alice", phoneNumber = "111-111-1111", isStarred = true, isPrimary = false),
                    ContactItem(id = 1L, displayName = "Alice", phoneNumber = "222-222-2222", isStarred = true, isPrimary = true),
                    ContactItem(id = 2L, displayName = "Bob", phoneNumber = "333-333-3333", isStarred = false),
                    ContactItem(id = 3L, displayName = "Charlie", phoneNumber = "444-444-4444", isStarred = false),
                    ContactItem(id = 4L, displayName = "Dana", phoneNumber = "555-555-5555", isStarred = false),
                )

            val zeroSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "",
                        contacts = contacts,
                        enabledCategories = setOf(SearchCategory.CONTACTS),
                    ),
                )

            assertEquals(listOf("Alice", "Bob", "Charlie", "Dana"), zeroSnapshot.zeroStateContacts.map { it.displayName })
            assertEquals("222-222-2222", zeroSnapshot.zeroStateContacts.first().phoneNumber)

            val activeSnapshot =
                engine.search(
                    SearchQueryRequest(
                        query = "111",
                        contacts = contacts,
                        enabledCategories = setOf(SearchCategory.CONTACTS),
                    ),
                )
            assertEquals(listOf("111-111-1111"), activeSnapshot.contactResults.map { it.phoneNumber })
        }

    @Test
    fun zeroState_cachesSnapshotWhenInputsUnchanged_andInvalidatesOnChange() =
        runTest {
            val engine = SearchEngine()
            val baseRequest =
                SearchQueryRequest(
                    query = "",
                    apps = sampleApps,
                    contacts = sampleContacts,
                    files = sampleFiles,
                    settings = sampleSettings,
                    recentPackages = listOf("com.android.camera"),
                )

            val s1 = engine.search(baseRequest)
            val s2 = engine.search(baseRequest.copy(query = "   "))
            assertSame(s1.zeroStateApps, s2.zeroStateApps)
            assertSame(s1.zeroStateContacts, s2.zeroStateContacts)
            assertSame(s1.zeroStateFiles, s2.zeroStateFiles)
            assertSame(s1.zeroStateSettings, s2.zeroStateSettings)

            val s3 = engine.search(baseRequest.copy(recentPackages = listOf("com.android.chrome")))
            assertNotSame(s1, s3)
        }
}
