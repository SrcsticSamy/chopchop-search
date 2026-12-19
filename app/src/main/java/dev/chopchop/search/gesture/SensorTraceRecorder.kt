package dev.chopchop.search.gesture

import java.io.BufferedWriter
import java.io.File
import java.io.StringWriter
import java.io.Writer
import java.util.Locale

internal data class SensorTraceSample(
    val timestampNs: Long,
    val accelX: Float,
    val accelY: Float,
    val accelZ: Float,
    val gyroX: Float,
    val gyroY: Float,
    val gyroZ: Float,
)

internal class SensorTraceRecorder {
    private val samples = mutableListOf<SensorTraceSample>()
    private var lastAccelX = 0f
    private var lastAccelY = 0f
    private var lastAccelZ = 0f
    private var lastGyroX = 0f
    private var lastGyroY = 0f
    private var lastGyroZ = 0f

    var isRecording: Boolean = false
        private set

    @Synchronized
    fun startRecording() {
        samples.clear()
        lastAccelX = 0f
        lastAccelY = 0f
        lastAccelZ = 0f
        lastGyroX = 0f
        lastGyroY = 0f
        lastGyroZ = 0f
        isRecording = true
    }

    @Synchronized
    fun finishRecording() {
        isRecording = false
    }

    @Synchronized
    fun stopRecording(): List<SensorTraceSample> {
        isRecording = false
        return samples.toList()
    }

    @Synchronized
    fun clear() {
        samples.clear()
        lastAccelX = 0f
        lastAccelY = 0f
        lastAccelZ = 0f
        lastGyroX = 0f
        lastGyroY = 0f
        lastGyroZ = 0f
    }

    @Synchronized
    fun onAccelSample(
        x: Float,
        y: Float,
        z: Float,
        timestampNs: Long,
    ) {
        if (!isRecording) return
        lastAccelX = x
        lastAccelY = y
        lastAccelZ = z
        if (samples.size < MAX_SAMPLES) {
            samples.add(
                SensorTraceSample(
                    timestampNs = timestampNs,
                    accelX = x,
                    accelY = y,
                    accelZ = z,
                    gyroX = lastGyroX,
                    gyroY = lastGyroY,
                    gyroZ = lastGyroZ,
                ),
            )
            if (samples.size >= MAX_SAMPLES) {
                isRecording = false
            }
        } else {
            isRecording = false
        }
    }

    @Synchronized
    fun onGyroSample(
        x: Float,
        y: Float,
        z: Float,
        timestampNs: Long,
    ) {
        if (!isRecording) return
        lastGyroX = x
        lastGyroY = y
        lastGyroZ = z
        if (samples.size < MAX_SAMPLES) {
            samples.add(
                SensorTraceSample(
                    timestampNs = timestampNs,
                    accelX = lastAccelX,
                    accelY = lastAccelY,
                    accelZ = lastAccelZ,
                    gyroX = x,
                    gyroY = y,
                    gyroZ = z,
                ),
            )
            if (samples.size >= MAX_SAMPLES) {
                isRecording = false
            }
        } else {
            isRecording = false
        }
    }

    @Synchronized
    fun sampleCount(): Int = samples.size

    @Synchronized
    fun toCsvString(): String {
        val sw = StringWriter()
        writeTo(sw)
        return sw.toString()
    }

    @Synchronized
    fun writeToFile(file: File): File {
        file.bufferedWriter().use { writer ->
            writeTo(writer)
        }
        return file
    }

    @Synchronized
    fun writeTo(writer: Writer) {
        val bw = (writer as? BufferedWriter) ?: BufferedWriter(writer)
        bw.write(CSV_HEADER)
        bw.write("\n")
        for (sample in samples) {
            bw.write(
                String.format(
                    Locale.US,
                    "%d,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f\n",
                    sample.timestampNs,
                    sample.accelX,
                    sample.accelY,
                    sample.accelZ,
                    sample.gyroX,
                    sample.gyroY,
                    sample.gyroZ,
                ),
            )
        }
        bw.flush()
    }

    companion object {
        const val CSV_HEADER = "timestamp_ns,accel_x,accel_y,accel_z,gyro_x,gyro_y,gyro_z"
        const val MAX_SAMPLES = 15_000

        fun parseCsv(csvText: String): List<SensorTraceSample> {
            val lines = csvText.lineSequence().filter { it.isNotBlank() }.toList()
            if (lines.isEmpty()) return emptyList()

            val startIndex = if (lines.first().startsWith("timestamp_ns")) 1 else 0
            val result = mutableListOf<SensorTraceSample>()

            for (i in startIndex until lines.size) {
                val parts = lines[i].split(',')
                if (parts.size >= 7) {
                    val timestamp = parts[0].trim().toLongOrNull() ?: continue
                    val ax = parts[1].trim().toFloatOrNull() ?: 0f
                    val ay = parts[2].trim().toFloatOrNull() ?: 0f
                    val az = parts[3].trim().toFloatOrNull() ?: 0f
                    val gx = parts[4].trim().toFloatOrNull() ?: 0f
                    val gy = parts[5].trim().toFloatOrNull() ?: 0f
                    val gz = parts[6].trim().toFloatOrNull() ?: 0f
                    result.add(SensorTraceSample(timestamp, ax, ay, az, gx, gy, gz))
                }
            }
            return result
        }
    }
}
