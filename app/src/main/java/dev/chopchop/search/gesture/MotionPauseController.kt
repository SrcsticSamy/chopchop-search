package dev.chopchop.search.gesture

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Tracks temporary pause expiration and schedules automatic resume on [coroutineScope].
 * Callers synchronize pause/resume mutations via the owning session lock.
 */
internal class MotionPauseController(
    private val nowEpochMsProvider: () -> Long,
    private val coroutineScope: CoroutineScope,
    private val lock: Any,
    private val onAutoResume: () -> Unit,
) {
    private val _pausedUntilEpochMs = MutableStateFlow(0L)
    val pausedUntilEpochMs: StateFlow<Long> = _pausedUntilEpochMs.asStateFlow()

    private var autoResumeJob: Job? = null

    fun isPaused(): Boolean {
        val deadline = _pausedUntilEpochMs.value
        if (deadline <= 0L) return false
        return deadline > nowEpochMsProvider()
    }

    fun isPaused(nowEpochMs: Long): Boolean {
        val deadline = _pausedUntilEpochMs.value
        if (deadline <= 0L) return false
        return deadline > nowEpochMs
    }

    fun pauseUntil(untilEpochMs: Long): Boolean {
        val remainingMs = untilEpochMs - nowEpochMsProvider()
        if (remainingMs <= 0L) {
            resume()
            return false
        }
        synchronized(lock) {
            autoResumeJob?.cancel()
            _pausedUntilEpochMs.value = untilEpochMs
            autoResumeJob =
                coroutineScope.launch {
                    delay(remainingMs)
                    synchronized(lock) {
                        _pausedUntilEpochMs.value = 0L
                        autoResumeJob = null
                    }
                    onAutoResume()
                }
        }
        return true
    }

    fun resume() {
        synchronized(lock) {
            autoResumeJob?.cancel()
            autoResumeJob = null
            _pausedUntilEpochMs.value = 0L
        }
    }
}
