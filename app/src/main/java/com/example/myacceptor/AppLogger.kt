package com.example.myacceptor

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {

    private const val FILE_NAME = "app_log.txt"
    private const val MAX_LOG_LINES = 1000

    @Synchronized
    fun log(
        context: Context,
        message: String,
        type: String
    ) {
        try {
            val time = SimpleDateFormat(
                "HH:mm:ss",
                Locale.getDefault()
            ).format(Date())

            val line = "[$type] [$time] $message\n"

            context.openFileOutput(
                FILE_NAME,
                Context.MODE_APPEND
            ).use {
                it.write(line.toByteArray())
            }

            trimLogsIfNeeded(context)
        } catch (_: Exception) {
            // Fail gracefully if file operation cannot proceed
        }
    }

    fun readLogs(context: Context): String {
        return try {
            context.openFileInput(FILE_NAME)
                .bufferedReader()
                .use {
                    it.readText()
                }
        } catch (_: Exception) {
            ""
        }
    }

    fun clearLogs(context: Context) {
        try {
            context.deleteFile(FILE_NAME)
        } catch (_: Exception) {
        }
    }

    private fun trimLogsIfNeeded(context: Context) {
        try {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists() || file.length() < 100_000) return

            val lines = file.readLines()
            if (lines.size > MAX_LOG_LINES) {
                val trimmed = lines.takeLast(MAX_LOG_LINES)
                file.writeText(trimmed.joinToString("\n") + "\n")
            }
        } catch (_: Exception) {
        }
    }
}
