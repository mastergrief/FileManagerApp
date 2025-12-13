package com.filemanager.terminal

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

object ShellUtils {

    fun executeCommand(command: String, workingDir: String? = null): CommandResult {
        return try {
            val processBuilder = ProcessBuilder("/system/bin/sh", "-c", command)
            workingDir?.let { processBuilder.directory(File(it)) }

            processBuilder.environment().apply {
                put("PATH", "/data/data/com.termux/files/usr/bin:/system/bin:/system/xbin")
                put("HOME", "/data/data/com.termux/files/home")
            }

            processBuilder.redirectErrorStream(true)
            val process = processBuilder.start()

            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val output = StringBuilder()
            var line: String?

            while (reader.readLine().also { line = it } != null) {
                output.appendLine(line)
            }

            val exitCode = process.waitFor()
            CommandResult(exitCode == 0, output.toString().trim(), exitCode)
        } catch (e: Exception) {
            CommandResult(false, e.message ?: "Error executing command", -1)
        }
    }

    fun isRootAvailable(): Boolean {
        val result = executeCommand("su -c 'id'")
        return result.success && result.output.contains("uid=0")
    }

    fun executeAsRoot(command: String): CommandResult {
        return executeCommand("su -c '$command'")
    }
}

data class CommandResult(
    val success: Boolean,
    val output: String,
    val exitCode: Int
)
