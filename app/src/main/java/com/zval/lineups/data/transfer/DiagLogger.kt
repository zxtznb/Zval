package com.zval.lineups.data.transfer

import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 1MB ring diagnostic logger stored in filesDir/logs/zval_diag.log.
 * Constructor accepts plain File so JVM unit tests run without Android Context.
 */
class DiagLogger(
    val logFile: File,
    private val maxBytes: Long = 1024L * 1024L,
    private val keepBytes: Long = 512L * 1024L,
    private val deviceHeaderProvider: () -> String = { defaultDeviceHeader() },
) {
    private val lock = Any()
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun log(tag: String, message: String, throwable: Throwable? = null) {
        val ts = synchronized(dateFmt) { dateFmt.format(Date()) }
        val line = buildString {
            append(ts)
            append(" [")
            append(tag)
            append("] ")
            append(message)
            if (throwable != null) {
                append(" | ")
                append(throwable::class.java.simpleName)
                append(": ")
                append(throwable.message ?: "")
            }
            append('\n')
        }
        synchronized(lock) {
            logFile.parentFile?.mkdirs()
            if (!logFile.exists()) {
                logFile.writeText("# Zval Diagnostic Log | ${deviceHeaderProvider()}\n", Charsets.UTF_8)
            }
            logFile.appendText(line, Charsets.UTF_8)
            rotateIfNeeded()
        }
    }

    fun readAll(): String = synchronized(lock) {
        if (!logFile.exists()) "" else logFile.readText(Charsets.UTF_8)
    }

    private fun rotateIfNeeded() {
        val len = logFile.length()
        if (len <= maxBytes) return
        val bytes = logFile.readBytes()
        val tailStart = (bytes.size - keepBytes.toInt()).coerceAtLeast(0)
        // Align to next newline to keep lines intact
        var aligned = tailStart
        while (aligned < bytes.size && bytes[aligned] != '\n'.code.toByte()) {
            aligned++
        }
        val sliceStart = if (aligned + 1 < bytes.size) aligned + 1 else tailStart
        val header = "# Zval Diagnostic Log (Rotated) | ${deviceHeaderProvider()}\n".toByteArray(Charsets.UTF_8)
        val trimmed = bytes.copyOfRange(sliceStart, bytes.size)
        logFile.writeBytes(header + trimmed)
    }

    companion object {
        private fun defaultDeviceHeader(): String = try {
            "${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})"
        } catch (_: Throwable) {
            "JVM-Test"
        }
    }
}
