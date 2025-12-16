package com.filemanager.terminal

import android.content.Context
import android.os.Environment
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * Sealed class representing different shell environments.
 * Supports Termux, standard Android shell, and root shell environments.
 */
sealed class ShellEnvironment {
    abstract val shell: String
    abstract val home: String
    abstract val path: String
    abstract val isAvailable: Boolean
    abstract val isRoot: Boolean
    abstract val displayName: String

    /**
     * Termux shell environment with access to Termux utilities.
     */
    data class Termux(
        override val shell: String,
        override val home: String = "/data/data/com.termux/files/home",
        override val path: String = "/data/data/com.termux/files/usr/bin:/system/bin:/system/xbin"
    ) : ShellEnvironment() {
        override val isAvailable: Boolean
            get() = File(shell).exists() && File(home).exists()
        override val isRoot: Boolean = false
        override val displayName: String = "Termux"
    }

    /**
     * Standard Android system shell environment.
     */
    data class SystemShell(
        override val shell: String = "/system/bin/sh",
        override val home: String,
        override val path: String = "/system/bin:/system/xbin"
    ) : ShellEnvironment() {
        override val isAvailable: Boolean
            get() = File(shell).exists()
        override val isRoot: Boolean = false
        override val displayName: String = "System Shell"
    }

    /**
     * Root shell environment with superuser privileges.
     */
    data class RootShell(
        override val shell: String,
        override val home: String = "/root",
        override val path: String = "/sbin:/system/sbin:/system/bin:/system/xbin:/vendor/bin:/vendor/xbin"
    ) : ShellEnvironment() {
        override val isAvailable: Boolean
            get() = File(shell).exists() && testRootAccess()
        override val isRoot: Boolean = true
        override val displayName: String = "Root Shell"

        private fun testRootAccess(): Boolean {
            return try {
                val process = Runtime.getRuntime().exec(arrayOf(shell, "-c", "id"))
                val reader = BufferedReader(InputStreamReader(process.inputStream))
                val output = reader.readText()
                val exitCode = process.waitFor()
                reader.close()
                exitCode == 0 && output.contains("uid=0")
            } catch (e: Exception) {
                false
            }
        }
    }

    companion object {
        private const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"
        private const val TERMUX_SH = "/data/data/com.termux/files/usr/bin/sh"
        private const val SYSTEM_SH = "/system/bin/sh"

        // Common su binary locations
        private val SU_PATHS = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/magisk/.core/bin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/data/local/su"
        )

        /**
         * Detects the available shell environment.
         * Priority: Termux bash > Termux sh > System sh
         *
         * @param context Application context for determining app-specific directories
         * @return The detected ShellEnvironment
         */
        fun detect(context: Context): ShellEnvironment {
            // Priority 1: Termux bash
            if (File(TERMUX_BASH).exists()) {
                return Termux(shell = TERMUX_BASH)
            }

            // Priority 2: Termux sh
            if (File(TERMUX_SH).exists()) {
                return Termux(shell = TERMUX_SH)
            }

            // Priority 3: System shell with app-specific home
            val appHome = context.filesDir.absolutePath
            return SystemShell(home = appHome)
        }

        /**
         * Detects and returns a root shell environment if available.
         *
         * @param context Application context for determining directories
         * @return RootShell if available, null otherwise
         */
        fun detectRootShell(context: Context? = null): RootShell? {
            val suPath = findSuBinary()
            if (suPath != null) {
                val rootShell = RootShell(shell = suPath)
                if (rootShell.isAvailable) {
                    return rootShell
                }
            }
            return null
        }

        /**
         * Finds the su binary on the system.
         *
         * @return Path to su binary, or null if not found
         */
        private fun findSuBinary(): String? {
            for (path in SU_PATHS) {
                val file = File(path)
                if (file.exists()) {
                    return path
                }
            }

            // Also try using 'which' command
            try {
                val process = Runtime.getRuntime().exec(arrayOf("which", "su"))
                val reader = BufferedReader(InputStreamReader(process.inputStream))
                val result = reader.readLine()
                process.waitFor()
                reader.close()

                if (!result.isNullOrBlank() && File(result).exists()) {
                    return result
                }
            } catch (e: Exception) {
                // Ignore - su not found via which
            }

            return null
        }

        /**
         * Gets the default working directory based on detected environment.
         *
         * @param context Application context
         * @return Default working directory path
         */
        fun getDefaultWorkingDirectory(context: Context): String {
            val env = detect(context)
            return when (env) {
                is Termux -> env.home
                is RootShell -> "/"
                is SystemShell -> {
                    val externalStorage = Environment.getExternalStorageDirectory()
                    if (externalStorage.exists() && externalStorage.canRead()) {
                        externalStorage.absolutePath
                    } else {
                        env.home
                    }
                }
            }
        }

        /**
         * Gets the filesystem root working directory.
         * Used when root mode is enabled.
         *
         * @return Path to filesystem root
         */
        fun getFilesystemRoot(): String = "/"

        /**
         * Checks if Termux is available on the device.
         *
         * @return true if Termux shell is available
         */
        fun isTermuxAvailable(): Boolean {
            return File(TERMUX_BASH).exists() || File(TERMUX_SH).exists()
        }

        /**
         * Checks if root access is available on the device.
         * This is a quick check - use RootUtils for comprehensive detection.
         *
         * @return true if root shell appears to be available
         */
        fun isRootAvailable(): Boolean {
            return findSuBinary() != null
        }

        /**
         * Gets the path to the su binary if available.
         *
         * @return Path to su binary, or null if not found
         */
        fun getSuPath(): String? = findSuBinary()
    }
}
