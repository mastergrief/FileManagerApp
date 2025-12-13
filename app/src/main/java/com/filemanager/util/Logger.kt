package com.filemanager.util

import android.util.Log
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Centralized logging utility for the FileManager app.
 * Provides structured logging with in-memory buffer for debugging.
 */
object Logger {
    private const val TAG_PREFIX = "FileManager"
    private const val MAX_LOG_ENTRIES = 1000

    enum class Level { VERBOSE, DEBUG, INFO, WARN, ERROR }

    data class LogEntry(
        val timestamp: Long,
        val level: Level,
        val tag: String,
        val message: String,
        val throwable: Throwable? = null
    )

    private val logBuffer = ConcurrentLinkedQueue<LogEntry>()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    var minLevel: Level = Level.DEBUG

    fun v(tag: String, message: String) = log(Level.VERBOSE, tag, message)
    fun d(tag: String, message: String) = log(Level.DEBUG, tag, message)
    fun i(tag: String, message: String) = log(Level.INFO, tag, message)
    fun w(tag: String, message: String, throwable: Throwable? = null) = log(Level.WARN, tag, message, throwable)
    fun e(tag: String, message: String, throwable: Throwable? = null) = log(Level.ERROR, tag, message, throwable)

    private fun log(level: Level, tag: String, message: String, throwable: Throwable? = null) {
        if (level.ordinal < minLevel.ordinal) return

        val fullTag = "$TAG_PREFIX:$tag"
        val entry = LogEntry(System.currentTimeMillis(), level, tag, message, throwable)

        // Add to buffer with size limit
        logBuffer.add(entry)
        while (logBuffer.size > MAX_LOG_ENTRIES) {
            logBuffer.poll()
        }

        // Log to Android logcat
        when (level) {
            Level.VERBOSE -> Log.v(fullTag, message, throwable)
            Level.DEBUG -> Log.d(fullTag, message, throwable)
            Level.INFO -> Log.i(fullTag, message, throwable)
            Level.WARN -> Log.w(fullTag, message, throwable)
            Level.ERROR -> Log.e(fullTag, message, throwable)
        }
    }

    /**
     * Gets the most recent log entries.
     *
     * @param count Maximum number of entries to return
     * @return List of recent log entries
     */
    fun getRecentLogs(count: Int = 100): List<LogEntry> {
        return logBuffer.toList().takeLast(count)
    }

    /**
     * Exports all logs as a formatted string.
     *
     * @return Formatted log string suitable for sharing/saving
     */
    fun exportLogs(): String {
        return logBuffer.joinToString("\n") { entry ->
            val time = dateFormat.format(Date(entry.timestamp))
            val level = entry.level.name.first()
            val throwableInfo = entry.throwable?.let { "\n${it.stackTraceToString()}" } ?: ""
            "[$time] $level/${entry.tag}: ${entry.message}$throwableInfo"
        }
    }

    /**
     * Clears all buffered log entries.
     */
    fun clear() {
        logBuffer.clear()
    }
}
