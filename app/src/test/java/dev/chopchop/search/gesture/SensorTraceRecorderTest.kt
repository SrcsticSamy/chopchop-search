package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SensorTraceRecorderTest {
    @Test
    fun recordAndFormatCsv_producesValidHeaderAndRows() {
        val recorder = SensorTraceRecorder()
        recorder.startRecording()

        recorder.onAccelSample(1.2345f, 2.3456f, 3.4567f, 100_000_000L)
        recorder.onGyroSample(0.1234f, -1.2345f, 0.5678f, 120_000_000L)

        val csv = recorder.toCsvString()
        assertTrue(csv.startsWith(SensorTraceRecorder.CSV_HEADER))

        val lines = csv.lineSequence().filter { it.isNotBlank() }.toList()
        assertEquals(3, lines.size)
        assertEquals(2, recorder.sampleCount())

        val parsed = SensorTraceRecorder.parseCsv(csv)
        assertEquals(2, parsed.size)
        assertEquals(100_000_000L, parsed[0].timestampNs)
        assertEquals(1.2345f, parsed[0].accelX, 0.0001f)
        assertEquals(2.3456f, parsed[0].accelY, 0.0001f)
        assertEquals(3.4567f, parsed[0].accelZ, 0.0001f)
        assertEquals(0f, parsed[0].gyroX, 0.0001f)

        assertEquals(120_000_000L, parsed[1].timestampNs)
        assertEquals(1.2345f, parsed[1].accelX, 0.0001f)
        assertEquals(0.1234f, parsed[1].gyroX, 0.0001f)
        assertEquals(-1.2345f, parsed[1].gyroY, 0.0001f)
        assertEquals(0.5678f, parsed[1].gyroZ, 0.0001f)
    }

    @Test
    fun parseCsv_roundTripsRecordedSamplesAndReplaysThroughDetectors() {
        var chopCount = 0
        val chopDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        var twistCount = 0
        val twistDetector = WristTwistDetector(sensitivity = GestureSensitivity.MEDIUM)

        val chopRecorder = SensorTraceRecorder()
        chopRecorder.startRecording()
        // Baseline gravity sample at -100ms (9.81 m/s² Y)
        chopRecorder.onAccelSample(0f, 9.81f, 0f, 1_000_000_000L)
        // Chop 1: Downward peak at 100ms
        chopRecorder.onAccelSample(0f, 24f, 0f, 1_100_000_000L)
        // Chop 1: Upward recoil at 180ms
        chopRecorder.onAccelSample(0f, 0f, 0f, 1_180_000_000L)
        // Chop 2: Downward peak at 360ms
        chopRecorder.onAccelSample(0f, 24f, 0f, 1_360_000_000L)
        // Chop 2: Upward recoil at 440ms
        chopRecorder.onAccelSample(0f, 0f, 0f, 1_440_000_000L)

        val chopCsv = chopRecorder.toCsvString()
        val parsedChopSamples = SensorTraceRecorder.parseCsv(chopCsv)
        for (sample in parsedChopSamples) {
            if (
                chopDetector.onSample(
                    sample.accelX,
                    sample.accelY,
                    sample.accelZ,
                    sample.timestampNs,
                )
            ) {
                chopCount++
            }
        }
        assertEquals(1, chopCount)

        val twistRecorder = SensorTraceRecorder()
        twistRecorder.startRecording()
        var timeNs = 2_000_000_000L
        val dtNs = 40_000_000L

        // Stroke 1: Positive roll
        twistRecorder.onGyroSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        twistRecorder.onGyroSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        twistRecorder.onGyroSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 1: Negative roll
        twistRecorder.onGyroSample(0.1f, -4.5f, 0.1f, timeNs)
        timeNs += 130_000_000L

        // Stroke 2: Positive roll
        twistRecorder.onGyroSample(0.1f, 6.5f, 0.1f, timeNs)
        timeNs += dtNs
        twistRecorder.onGyroSample(0.1f, 6.5f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 2: Negative roll (triggers twist)
        twistRecorder.onGyroSample(0.1f, -4.5f, 0.1f, timeNs)

        val twistCsv = twistRecorder.toCsvString()
        val parsedTwistSamples = SensorTraceRecorder.parseCsv(twistCsv)
        for (sample in parsedTwistSamples) {
            if (
                twistDetector.onSample(
                    sample.gyroX,
                    sample.gyroY,
                    sample.gyroZ,
                    sample.timestampNs,
                )
            ) {
                twistCount++
            }
        }
        assertEquals(1, twistCount)
    }

    @Test
    fun stopRecording_freezesFurtherSampleIngestion() {
        val recorder = SensorTraceRecorder()
        assertFalse(recorder.isRecording)

        recorder.startRecording()
        assertTrue(recorder.isRecording)

        recorder.onAccelSample(1f, 2f, 3f, 100L)
        assertEquals(1, recorder.sampleCount())

        val exportedSamples = recorder.stopRecording()
        assertFalse(recorder.isRecording)
        assertEquals(1, exportedSamples.size)

        recorder.onAccelSample(4f, 5f, 6f, 200L)
        recorder.onGyroSample(1f, 1f, 1f, 300L)
        assertEquals(1, recorder.sampleCount())
    }

    @Test
    fun clear_removesAllRecordedSamples() {
        val recorder = SensorTraceRecorder()
        recorder.startRecording()
        recorder.onAccelSample(1f, 2f, 3f, 100L)
        assertEquals(1, recorder.sampleCount())

        recorder.clear()
        assertEquals(0, recorder.sampleCount())
        assertEquals(listOf(SensorTraceRecorder.CSV_HEADER), recorder.toCsvString().lines().filter { it.isNotBlank() })
    }

    @Test
    fun writeToFile_streamsValidCsv() {
        val recorder = SensorTraceRecorder()
        recorder.startRecording()
        recorder.onAccelSample(1.5f, 2.5f, 3.5f, 100_000_000L)
        recorder.onGyroSample(0.1f, 0.2f, 0.3f, 120_000_000L)

        val tempFile = File.createTempFile("sensor_trace_test", ".csv")
        try {
            recorder.writeToFile(tempFile)
            val parsed = SensorTraceRecorder.parseCsv(tempFile.readText())
            assertEquals(2, parsed.size)
            assertEquals(100_000_000L, parsed[0].timestampNs)
            assertEquals(1.5f, parsed[0].accelX, 0.0001f)
            assertEquals(2.5f, parsed[0].accelY, 0.0001f)
            assertEquals(3.5f, parsed[0].accelZ, 0.0001f)
            assertEquals(0.1f, parsed[1].gyroX, 0.0001f)
            assertEquals(0.2f, parsed[1].gyroY, 0.0001f)
            assertEquals(0.3f, parsed[1].gyroZ, 0.0001f)
        } finally {
            tempFile.delete()
        }
    }
}
