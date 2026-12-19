package dev.chopchop.search.diagnostics

import android.content.Context
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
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
    private const val EXPORTS_DIR_NAME = "exports"

    private val LOG_LINE_REGEX = Regex("""^(\d+)\s+\[(INFO|WARN|ERROR)\]\s+\[(.*?)\]\s*(.*)$""")

    private val _entries = MutableStateFlow<List<DiagnosticsEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticsEntry>> = _entries.asStateFlow()

    private val memoryBuffer = ArrayDeque<DiagnosticsEntry>(MAX_BUFFER_SIZE)

    private val idCounter = AtomicLong(0L)
    private var logFile: File? = null
    private var isInitialized = false
    private val diskLock = Any()
    private val consumerLock = Any()

    private var diskLineCount: Int = 0
    private var diskByteCount: Long = 0L

    private sealed interface DiskCommand {
        data class Init(
            val file: File,
        ) : DiskCommand

        data class Write(
            val file: File,
            val entry: DiagnosticsEntry,
        ) : DiskCommand

        data class Flush(
            val ack: CompletableDeferred<Unit>,
        ) : DiskCommand
    }

    private var writeChannel = Channel<DiskCommand>(Channel.UNLIMITED)
    private var consumerJob: Job? = null

    @VisibleForTesting
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
        set(value) {
            field = value
            stopConsumer()
            ioScope = CoroutineScope(SupervisorJob() + value)
        }

    private var ioScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private fun ensureConsumerStarted() {
        synchronized(consumerLock) {
            if (consumerJob == null || consumerJob?.isActive != true) {
                consumerJob =
                    ioScope.launch {
                        for (command in writeChannel) {
                            try {
                                when (command) {
                                    is DiskCommand.Init -> loadFromDisk(command.file)
                                    is DiskCommand.Write -> appendEntryToDisk(command.file, command.entry)
                                    is DiskCommand.Flush -> command.ack.complete(Unit)
                                }
                            } catch (e: CancellationException) {
                                if (command is DiskCommand.Flush) {
                                    command.ack.cancel(e)
                                }
                                throw e
                            } catch (ignored: Throwable) {
                                if (command is DiskCommand.Flush) {
                                    command.ack.complete(Unit)
                                }
                            }
                        }
                    }
            }
        }
    }

    private fun stopConsumer() {
        synchronized(consumerLock) {
            consumerJob?.cancel()
            consumerJob = null
            writeChannel.close()
            writeChannel = Channel(Channel.UNLIMITED)
        }
    }

    private fun sendDiskCommand(command: DiskCommand) {
        ensureConsumerStarted()
        val result = writeChannel.trySend(command)
        if (result.isFailure && command is DiskCommand.Flush) {
            command.ack.complete(Unit)
        }
    }

    fun init(context: Context) {
        val file = getLogFile(context)
        synchronized(this) {
            if (logFile == file && isInitialized) {
                return
            }
            logFile = file
            isInitialized = true
        }
        sendDiskCommand(DiskCommand.Init(file))
    }

    fun getLogFile(context: Context): File = getLogFile(context.cacheDir)

    fun getLogFile(cacheDir: File): File = File(cacheDir, LOG_FILE_NAME)

    fun log(
        tag: String,
        message: String,
        level: LogLevel = LogLevel.INFO,
    ) {
        val newEntry: DiagnosticsEntry
        val targetFile: File?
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
            if (memoryBuffer.size >= MAX_BUFFER_SIZE) {
                memoryBuffer.removeFirst()
            }
            memoryBuffer.addLast(newEntry)
            _entries.value = memoryBuffer.toList()
            targetFile = logFile
        }

        if (targetFile != null) {
            sendDiskCommand(DiskCommand.Write(targetFile, newEntry))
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

    suspend fun clear(context: Context) = clear(context.cacheDir)

    suspend fun clear(cacheDir: File) {
        synchronized(this) {
            memoryBuffer.clear()
            _entries.value = emptyList()
            idCounter.set(0L)
            isInitialized = false
        }
        flushPendingWrites()
        withContext(ioDispatcher) {
            val file = getLogFile(cacheDir)
            synchronized(diskLock) {
                if (file.exists()) {
                    file.delete()
                }
                diskLineCount = 0
                diskByteCount = 0L
            }
        }
    }

    suspend fun exportToFile(cacheDir: File): File? =
        withContext(ioDispatcher) {
            try {
                val exportsDir = File(cacheDir, EXPORTS_DIR_NAME).apply { mkdirs() }
                val file = File(exportsDir, LOG_FILE_NAME)
                val logText = exportLogText()
                file.writeText(
                    if (logText.isNotBlank()) logText else "No diagnostics entries recorded.\n",
                )
                file
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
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
            val lines: List<String>
            synchronized(diskLock) {
                if (!file.exists()) {
                    diskLineCount = 0
                    diskByteCount = 0L
                    return
                }
                lines = file.readLines()
                diskLineCount = lines.size
                diskByteCount = file.length()
            }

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

            mergeLoadedEntries(loaded)
        }
    }

    private fun mergeLoadedEntries(loaded: List<DiagnosticsEntry>) {
        synchronized(this) {
            val maxLoadedId = loaded.lastOrNull()?.id ?: 0L
            val currentEntries = memoryBuffer.toList()

            val combined =
                if (currentEntries.isEmpty()) {
                    val retained =
                        if (loaded.size > MAX_BUFFER_SIZE) {
                            loaded.takeLast(MAX_BUFFER_SIZE)
                        } else {
                            loaded
                        }
                    idCounter.set(maxLoadedId)
                    retained
                } else {
                    var currentId = maxLoadedId
                    val reindexedCurrent =
                        currentEntries.map { entry ->
                            entry.copy(id = ++currentId)
                        }
                    idCounter.set(currentId)

                    val availableForLoaded = (MAX_BUFFER_SIZE - reindexedCurrent.size).coerceAtLeast(0)
                    val retainedLoaded =
                        if (loaded.size > availableForLoaded) {
                            loaded.takeLast(availableForLoaded)
                        } else {
                            loaded
                        }
                    retainedLoaded + reindexedCurrent
                }

            memoryBuffer.clear()
            memoryBuffer.addAll(combined)
            _entries.value = memoryBuffer.toList()
        }
    }

    private fun appendEntryToDisk(
        file: File,
        entry: DiagnosticsEntry,
    ) {
        runCatching {
            synchronized(diskLock) {
                if (!file.exists()) {
                    file.parentFile?.mkdirs()
                    file.createNewFile()
                    diskLineCount = 0
                    diskByteCount = 0L
                }

                if (diskLineCount >= MAX_DISK_LINES || diskByteCount >= MAX_DISK_BYTES) {
                    val lines = file.readLines()
                    val retained = lines.takeLast(MAX_DISK_LINES / 2)
                    file.writeText(if (retained.isEmpty()) "" else retained.joinToString("\n") + "\n")
                    diskLineCount = retained.size
                    diskByteCount = file.length()
                }

                val formatted = formatEntry(entry) + "\n"
                val bytes = formatted.toByteArray(Charsets.UTF_8)
                FileOutputStream(file, true).use { out ->
                    out.write(bytes)
                }
                diskLineCount += formatted.count { it == '\n' }
                diskByteCount += bytes.size
            }
        }
    }

    private suspend fun flushPendingWrites() {
        val ack = CompletableDeferred<Unit>()
        sendDiskCommand(DiskCommand.Flush(ack))
        ack.await()
    }

    @VisibleForTesting
    internal fun flush() {
        runBlocking {
            flushPendingWrites()
        }
    }

    @VisibleForTesting
    internal fun resetForTesting() {
        stopConsumer()
        synchronized(this) {
            memoryBuffer.clear()
            _entries.value = emptyList()
            idCounter.set(0L)
            logFile = null
            isInitialized = false
        }
        synchronized(diskLock) {
            diskLineCount = 0
            diskByteCount = 0L
        }
    }
}
