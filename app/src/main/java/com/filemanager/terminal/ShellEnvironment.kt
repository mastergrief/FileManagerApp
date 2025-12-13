package com.filemanager.terminal

import android.content.Context
import android.os.Environment
import java.io.File

/**
 * Sealed class representing different shell environments.
 * Supports both Termux and standard Android shell environments.
 */
sealed class ShellEnvironment {
    abstract val shell: String
    abstract val home: String
    abstract val path: String
    abstract val isAvailable: Boolean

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
    }

    companion object {
        private const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"
        private const val TERMUX_SH = "/data/data/com.termux/files/usr/bin/sh"
        private const val SYSTEM_SH = "/system/bin/sh"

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
         * Gets the default working directory based on detected environment.
         *
         * @param context Application context
         * @return Default working directory path
         */
        fun getDefaultWorkingDirectory(context: Context): String {
            val env = detect(context)
            return when (env) {
                is Termux -> env.home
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
         * Checks if Termux is available on the device.
         *
         * @return true if Termux shell is available
         */
        fun isTermuxAvailable(): Boolean {
            return File(TERMUX_BASH).exists() || File(TERMUX_SH).exists()
        }
    }
}
