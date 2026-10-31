package dev.chopchop.search.diagnostics

import android.content.Context
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.atomic.AtomicLong

enum class LogLevel {
    INFO,
    WARN,
    ERROR,
}

data class DiagnosticsEntry(
    val id: Long,
    val timestampMs: Long,
    val tag: String,
    val message: String,
    val level: LogLevel = LogLevel.INFO,
)

object DiagnosticsLogger {
    private const val MAX_BUFFER_SIZE = 100
    private const val MAX_DISK_LINES = 200
    private const val MAX_DISK_BYTES = 64 * 1024L
    private const val LOG_FILE_NAME = "diagnostics.log"

    private val LOG_LINE_REGEX = Regex("""^(\d+)\s+\[(INFO|WARN|ERROR)\]\s+\[(.*?)\]\s*(.*)$""")

    private val _entries = MutableStateFlow<List<DiagnosticsEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticsEntry>> = _entries.asStateFlow()

    private val idCounter = AtomicLong(0L)
    private var logFile: File? = null
    private val diskLock = Any()

    @VisibleForTesting
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
        set(value) {
            field = value
            ioScope = CoroutineScope(SupervisorJob() + value)
        }

    private var ioScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    @Volatile
    private var lastDiskJob: Job? = null

    @Synchronized
    fun init(context: Context) {
        val file = getLogFile(context)
        logFile = file
        if (file.exists()) {
            loadFromDisk(file)
        }
    }

    fun getLogFile(context: Context): File = File(context.cacheDir, LOG_FILE_NAME)

    fun log(
        tag: String,
        message: String,
        level: LogLevel = LogLevel.INFO,
    ) {
        val newEntry: DiagnosticsEntry
        synchronized(this) {
            val id = idCounter.incrementAndGet()
            val timestamp = System.currentTimeMillis()
            newEntry =
                DiagnosticsEntry(
                    id = id,
                    timestampMs = timestamp,
                    tag = tag,
                    message = message,
                    level = level,
                )
            val current = _entries.value
            val updated =
                if (current.size >= MAX_BUFFER_SIZE) {
                    current.drop(current.size - MAX_BUFFER_SIZE + 1) + newEntry
                } else {
                    current + newEntry
                }
            _entries.value = updated
        }

        val targetFile = logFile
        if (targetFile != null) {
            lastDiskJob =
                ioScope.launch {
                    synchronized(diskLock) {
                        appendEntryToDisk(targetFile, newEntry)
                    }
                }
        }
    }

    fun info(
        tag: String,
        message: String,
    ) = log(tag, message, LogLevel.INFO)

    fun warn(
        tag: String,
        message: String,
    ) = log(tag, message, LogLevel.WARN)

    fun error(
        tag: String,
        message: String,
        throwable: Throwable? = null,
    ) {
        val formattedMessage =
            if (throwable != null) {
                val stack = throwable.stackTraceToString()
                if (message.isNotBlank()) "$message\n$stack" else stack
            } else {
                message
            }
        log(tag, formattedMessage, LogLevel.ERROR)
    }

    @Synchronized
    fun clear(context: Context) {
        _entries.value = emptyList()
        idCounter.set(0L)
        val file = getLogFile(context)
        synchronized(diskLock) {
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun exportLogText(): String {
        val current = _entries.value
        if (current.isNotEmpty()) {
            return current.joinToString("\n") { formatEntry(it) }
        }
        return synchronized(diskLock) {
            logFile
                ?.takeIf { it.exists() }
                ?.readText()
                ?.trimEnd()
                .orEmpty()
        }
    }

    fun formatEntry(entry: DiagnosticsEntry): String = "${entry.timestampMs} [${entry.level}] [${entry.tag}] ${entry.message}"

    private fun loadFromDisk(file: File) {
        runCatching {
            val lines = synchronized(diskLock) { file.readLines() }
            val loaded = mutableListOf<DiagnosticsEntry>()
            var nextId = 1L
            for (line in lines) {
                val match = LOG_LINE_REGEX.matchEntire(line)
                if (match != null) {
                    val timestamp = match.groupValues[1].toLongOrNull() ?: System.currentTimeMillis()
                    val levelStr = match.groupValues[2]
                    val level = runCatching { LogLevel.valueOf(levelStr) }.getOrDefault(LogLevel.INFO)
                    val tag = match.groupValues[3]
                    val msg = match.groupValues[4]
                    loaded.add(
                        DiagnosticsEntry(
                            id = nextId++,
                            timestampMs = timestamp,
                            tag = tag,
                            message = msg,
                            level = level,
                        ),
                    )
                } else if (loaded.isNotEmpty()) {
                    val last = loaded.removeAt(loaded.lastIndex)
                    loaded.add(last.copy(message = "${last.message}\n$line"))
                }
            }
            val retained =
                if (loaded.size > MAX_BUFFER_SIZE) {
                    loaded.takeLast(MAX_BUFFER_SIZE)
                } else {
                    loaded
                }
            _entries.value = retained
            idCounter.set(loaded.lastOrNull()?.id ?: 0L)
        }
    }

    private fun appendEntryToDisk(
        file: File,
        entry: DiagnosticsEntry,
    ) {
        runCatching {
            if (!file.exists()) {
                file.parentFile?.mkdirs()
                file.createNewFile()
            }

            val lines = file.readLines()
            if (lines.size >= MAX_DISK_LINES || file.length() >= MAX_DISK_BYTES) {
                val retained = lines.takeLast(MAX_DISK_LINES / 2)
                file.writeText(if (retained.isEmpty()) "" else retained.joinToString("\n") + "\n")
            }

            file.appendText(formatEntry(entry) + "\n")
        }
    }

    @VisibleForTesting
    internal fun flush() {
        runBlocking {
            lastDiskJob?.join()
        }
    }

    @VisibleForTesting
    internal fun resetForTesting() {
        _entries.value = emptyList()
        idCounter.set(0L)
        logFile = null
        lastDiskJob = null
    }
}
