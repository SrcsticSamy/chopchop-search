package dev.chopchop.search.diagnostics

import android.content.Context
import android.content.ContextWrapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticsLoggerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var mockContext: Context

    private class TestContext(
        private val cache: File,
    ) : ContextWrapper(null) {
        override fun getCacheDir(): File = cache
    }

    @Before
    fun setUp() {
        mockContext = TestContext(tempFolder.root)
        DiagnosticsLogger.resetForTesting()
        DiagnosticsLogger.ioDispatcher = Dispatchers.Unconfined
    }

    @After
    fun tearDown() {
        runBlocking {
            DiagnosticsLogger.clear(mockContext)
        }
        DiagnosticsLogger.resetForTesting()
        DiagnosticsLogger.ioDispatcher = Dispatchers.IO
    }

    @Test
    fun circularBufferLimit_capsAtOneHundredEntries() {
        for (i in 1..150) {
            DiagnosticsLogger.info("BufferTest", "Message $i")
        }

        val entries = DiagnosticsLogger.entries.value
        assertEquals(100, entries.size)
        assertEquals("Message 51", entries.first().message)
        assertEquals("Message 150", entries.last().message)
    }

    @Test
    fun logFormattingAndLevels() {
        DiagnosticsLogger.info("TestTag", "Info message")
        DiagnosticsLogger.warn("TestTag", "Warn message")
        val exception = IllegalStateException("Test failure")
        DiagnosticsLogger.error("TestTag", "Error occurred", exception)

        val entries = DiagnosticsLogger.entries.value
        assertEquals(3, entries.size)

        assertEquals(LogLevel.INFO, entries[0].level)
        assertEquals("Info message", entries[0].message)
        assertEquals("TestTag", entries[0].tag)

        assertEquals(LogLevel.WARN, entries[1].level)
        assertEquals("Warn message", entries[1].message)

        assertEquals(LogLevel.ERROR, entries[2].level)
        assertTrue(entries[2].message.startsWith("Error occurred"))
        assertTrue(entries[2].message.contains("IllegalStateException: Test failure"))

        val exported = DiagnosticsLogger.exportLogText()
        assertTrue(exported.contains("[INFO] [TestTag] Info message"))
        assertTrue(exported.contains("[WARN] [TestTag] Warn message"))
        assertTrue(exported.contains("[ERROR] [TestTag] Error occurred"))
    }

    @Test
    fun clear_removesEntriesAndDeletesFile() =
        runTest {
            DiagnosticsLogger.init(mockContext)
            DiagnosticsLogger.info("ClearTest", "Persisted entry")
            DiagnosticsLogger.flush()

            val logFile = DiagnosticsLogger.getLogFile(mockContext)
            assertTrue(logFile.exists())
            assertEquals(1, DiagnosticsLogger.entries.value.size)

            DiagnosticsLogger.clear(mockContext)

            assertEquals(0, DiagnosticsLogger.entries.value.size)
            assertFalse(logFile.exists())
            assertEquals("", DiagnosticsLogger.exportLogText())
        }

    @Test
    fun exportToFile_writesIntoExportsSubdirectory() =
        runTest {
            DiagnosticsLogger.init(mockContext)
            DiagnosticsLogger.info("ExportTag", "Exported entry")
            DiagnosticsLogger.flush()

            val exported = DiagnosticsLogger.exportToFile(tempFolder.root)
            assertTrue(exported != null && exported.exists())
            assertEquals("exports", exported?.parentFile?.name)
            assertTrue(exported!!.readText().contains("Exported entry"))
        }

    @Test
    fun diskPersistenceAndReloadOnReinit() {
        DiagnosticsLogger.init(mockContext)
        DiagnosticsLogger.info("DiskTag", "Line 1")
        DiagnosticsLogger.warn("DiskTag", "Line 2")
        DiagnosticsLogger.flush()

        val logFile = DiagnosticsLogger.getLogFile(mockContext)
        assertTrue(logFile.exists())
        val fileLines = logFile.readLines()
        assertEquals(2, fileLines.size)
        assertTrue(fileLines[0].contains("[INFO] [DiskTag] Line 1"))
        assertTrue(fileLines[1].contains("[WARN] [DiskTag] Line 2"))

        // Reset in-memory buffer
        DiagnosticsLogger.resetForTesting()
        assertEquals(0, DiagnosticsLogger.entries.value.size)

        // Re-initialize and verify loaded from disk
        DiagnosticsLogger.init(mockContext)
        val loaded = DiagnosticsLogger.entries.value
        assertEquals(2, loaded.size)
        assertEquals(LogLevel.INFO, loaded[0].level)
        assertEquals("DiskTag", loaded[0].tag)
        assertEquals("Line 1", loaded[0].message)
        assertEquals(LogLevel.WARN, loaded[1].level)
        assertEquals("Line 2", loaded[1].message)
    }

    @Test
    fun rollingDiskFile_keepsCappedLineCount() {
        DiagnosticsLogger.init(mockContext)
        for (i in 1..250) {
            DiagnosticsLogger.info("RollingTest", "Rolling line $i")
            DiagnosticsLogger.flush()
        }

        val logFile = DiagnosticsLogger.getLogFile(mockContext)
        assertTrue(logFile.exists())
        val lines = logFile.readLines()
        assertTrue(lines.size in 100..200)
        assertTrue(lines.last().contains("Rolling line 250"))
    }

    @Test
    fun entriesLoggedBeforeInitCompletes_areMergedCorrectly() {
        // Pre-populate disk file with 2 entries
        DiagnosticsLogger.init(mockContext)
        DiagnosticsLogger.info("DiskTag", "Disk Line 1")
        DiagnosticsLogger.info("DiskTag", "Disk Line 2")
        DiagnosticsLogger.flush()

        // Reset in-memory state, leaving file on disk
        DiagnosticsLogger.resetForTesting()
        DiagnosticsLogger.ioDispatcher = Dispatchers.Unconfined

        // Log in memory before re-init
        DiagnosticsLogger.info("MemTag", "Mem Line 1")
        assertEquals(1, DiagnosticsLogger.entries.value.size)

        // Now init: loaded disk entries should merge ahead of Mem Line 1
        DiagnosticsLogger.init(mockContext)
        DiagnosticsLogger.flush()

        val merged = DiagnosticsLogger.entries.value
        assertEquals(3, merged.size)
        assertEquals("Disk Line 1", merged[0].message)
        assertEquals("Disk Line 2", merged[1].message)
        assertEquals("Mem Line 1", merged[2].message)
        assertEquals(1L, merged[0].id)
        assertEquals(2L, merged[1].id)
        assertEquals(3L, merged[2].id)
    }

    @Test
    fun serializedWrites_preservesOrderAcrossMultipleLogs() {
        DiagnosticsLogger.init(mockContext)
        for (i in 1..50) {
            DiagnosticsLogger.info("Tag", "Item $i")
        }
        DiagnosticsLogger.flush()

        val logFile = DiagnosticsLogger.getLogFile(mockContext)
        val lines = logFile.readLines()
        assertEquals(50, lines.size)
        for (i in 1..50) {
            assertTrue(lines[i - 1].contains("Item $i"))
        }
    }

    @Test
    fun diskFileTruncation_triggersWhen64KbByteBudgetExceeded() {
        DiagnosticsLogger.init(mockContext)
        val bigPayload = "X".repeat(600)
        for (i in 1..130) {
            DiagnosticsLogger.info("ByteCap", "Msg-$i $bigPayload")
        }
        DiagnosticsLogger.flush()

        val logFile = DiagnosticsLogger.getLogFile(mockContext)
        assertTrue(logFile.exists())
        val lines = logFile.readLines()
        // 130 * ~635B = ~82KB > 64KB while < MAX_DISK_LINES (200), so 64KB cap triggers takeLast(100)
        assertTrue("Expected byte-cap truncation below 120 lines, was ${lines.size}", lines.size < 120)
        assertTrue(lines.last().contains("Msg-130"))
    }

    @Test
    fun multilineStacktrace_reloadsIntactAsSingleEntry() {
        DiagnosticsLogger.init(mockContext)
        DiagnosticsLogger.error("CrashTag", "Unhandled boom", IllegalStateException("Root cause"))
        DiagnosticsLogger.info("CrashTag", "After boom")
        DiagnosticsLogger.flush()

        DiagnosticsLogger.resetForTesting()
        DiagnosticsLogger.ioDispatcher = Dispatchers.Unconfined
        DiagnosticsLogger.init(mockContext)

        val entries = DiagnosticsLogger.entries.value
        assertEquals(2, entries.size)
        assertEquals(LogLevel.ERROR, entries[0].level)
        assertTrue(entries[0].message.startsWith("Unhandled boom\n"))
        assertTrue(entries[0].message.contains("IllegalStateException: Root cause"))
        assertTrue(entries[0].message.contains("\n"))
        assertEquals(LogLevel.INFO, entries[1].level)
        assertEquals("After boom", entries[1].message)
    }
}
