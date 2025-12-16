package com.filemanager.terminal

import android.content.Context
import com.filemanager.util.Logger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.*

/**
 * Enum representing the type of shell session.
 */
enum class ShellType {
    STANDARD,   // Normal shell (Termux or system)
    ROOT        // Root shell (su)
}

/**
 * Wrapper class for managing a terminal session.
 * Handles shell process creation, command execution, and output management.
 * Supports both standard and root shell sessions.
 *
 * Features:
 * - Automatic shell detection (Termux, system shell, or root shell)
 * - Output buffering with configurable limits to prevent memory issues
 * - Asynchronous command execution
 * - Support for control characters (Ctrl+C)
 *
 * @param context Application context for shell environment detection
 * @param workingDirectory Initial working directory for the shell
 * @param shellType Type of shell to start (STANDARD or ROOT)
 * @param maxOutputLines Maximum number of output lines to keep (default 5000)
 * @param trimToLines Number of lines to keep after trimming (default 4000)
 */
class TerminalSessionWrapper(
    private val context: Context? = null,
    private val workingDirectory: String? = null,
    private val shellType: ShellType = ShellType.STANDARD,
    private val maxOutputLines: Int = 5000,
    private val trimToLines: Int = 4000
) {
    private var process: Process? = null
    private var outputStream: OutputStream? = null
    private var inputReader: BufferedReader? = null

    // Output buffer management
    private val outputBuffer = StringBuilder()
    private var lineCount = 0
    private val bufferLock = Any()

    private val _output = MutableStateFlow("")
    val output: StateFlow<String> = _output.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _isRootShell = MutableStateFlow(shellType == ShellType.ROOT)
    val isRootShell: StateFlow<Boolean> = _isRootShell.asStateFlow()

    private val _currentDir = MutableStateFlow(workingDirectory ?: getDefaultWorkingDir())
    val currentDir: StateFlow<String> = _currentDir.asStateFlow()

    private var outputJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // Shell environment detection
    private val shellEnv: ShellEnvironment by lazy {
        if (shellType == ShellType.ROOT) {
            ShellEnvironment.detectRootShell(context)
                ?: context?.let { ShellEnvironment.detect(it) }
                ?: ShellEnvironment.SystemShell(home = "/data/local/tmp")
        } else {
            context?.let { ShellEnvironment.detect(it) }
                ?: ShellEnvironment.SystemShell(home = "/data/local/tmp")
        }
    }

    /**
     * Starts the terminal session.
     * Detects available shell and configures environment variables.
     * For root shell, starts with su command.
     */
    fun start() {
        try {
            val isRoot = shellType == ShellType.ROOT
            val shell: String
            val displayShell: String

            if (isRoot) {
                // For root shell, we need to find su
                val suPath = ShellEnvironment.getSuPath()
                if (suPath == null) {
                    Logger.e("TerminalSession", "Root shell requested but su not found")
                    synchronized(bufferLock) {
                        outputBuffer.clear()
                        outputBuffer.append("Error: Root shell not available. su binary not found.\n")
                        _output.value = outputBuffer.toString()
                    }
                    _isRunning.value = false
                    return
                }
                shell = suPath
                displayShell = "su (root)"
            } else {
                shell = shellEnv.shell
                displayShell = when (shellEnv) {
                    is ShellEnvironment.Termux -> "Termux"
                    is ShellEnvironment.RootShell -> "Root Shell"
                    is ShellEnvironment.SystemShell -> "System Shell"
                }
            }

            val actualWorkingDir = workingDirectory ?: getDefaultWorkingDir()

            Logger.d("TerminalSession", "Starting $displayShell in $actualWorkingDir")

            val processBuilder = ProcessBuilder(shell)
            processBuilder.directory(File(actualWorkingDir))
            processBuilder.environment().apply {
                put("TERM", "xterm-256color")
                put("HOME", if (isRoot) "/root" else shellEnv.home)
                put("PATH", if (isRoot) {
                    "/sbin:/system/sbin:/system/bin:/system/xbin:/vendor/bin:/vendor/xbin"
                } else {
                    shellEnv.path
                })
                put("LANG", "en_US.UTF-8")
                put("PS1", if (isRoot) "# " else "$ ")
            }
            processBuilder.redirectErrorStream(true)

            process = processBuilder.start()
            outputStream = process?.outputStream
            inputReader = BufferedReader(InputStreamReader(process?.inputStream))

            _isRunning.value = true
            _isRootShell.value = isRoot

            val prompt = if (isRoot) "#" else "$"
            synchronized(bufferLock) {
                outputBuffer.clear()
                if (isRoot) {
                    outputBuffer.append("Root terminal started. Shell: $shell\n")
                    outputBuffer.append("WARNING: You have superuser privileges. Be careful!\n")
                } else {
                    outputBuffer.append("Terminal started. Shell: $shell\n")
                }
                outputBuffer.append("$prompt ")
                lineCount = if (isRoot) 3 else 2
                _output.value = outputBuffer.toString()
            }

            Logger.i("TerminalSession", "Terminal started successfully (root: $isRoot)")

            // Start output reading coroutine
            outputJob = scope.launch {
                try {
                    val buffer = CharArray(4096)
                    while (isActive && _isRunning.value) {
                        if (inputReader?.ready() == true) {
                            val count = inputReader?.read(buffer) ?: -1
                            if (count > 0) {
                                val text = String(buffer, 0, count)
                                appendOutput(text)
                            }
                        } else {
                            delay(100)
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("TerminalSession", "Output reading error", e)
                    appendOutput("\n[Session ended: ${e.message}]\n")
                }
            }
        } catch (e: Exception) {
            Logger.e("TerminalSession", "Error starting shell", e)
            synchronized(bufferLock) {
                outputBuffer.clear()
                outputBuffer.append("Error starting shell: ${e.message}\n")
                _output.value = outputBuffer.toString()
            }
            _isRunning.value = false
        }
    }

    /**
     * Appends text to the output buffer with automatic trimming.
     * Thread-safe operation.
     *
     * @param text Text to append to output
     */
    private fun appendOutput(text: String) {
        synchronized(bufferLock) {
            outputBuffer.append(text)
            lineCount += text.count { it == '\n' }

            // Trim output if it exceeds the maximum
            if (lineCount > maxOutputLines) {
                trimOutput()
            }

            _output.value = outputBuffer.toString()
        }
    }

    /**
     * Trims the output buffer to prevent memory issues.
     * Keeps the most recent lines and adds a truncation notice.
     */
    private fun trimOutput() {
        val content = outputBuffer.toString()
        val lines = content.lines()

        if (lines.size > trimToLines) {
            val removedCount = lines.size - trimToLines
            val trimmedLines = lines.takeLast(trimToLines)

            outputBuffer.clear()
            outputBuffer.append("[Output truncated - $removedCount lines removed]\n")
            outputBuffer.append(trimmedLines.joinToString("\n"))
            lineCount = trimToLines + 1

            Logger.d("TerminalSession", "Trimmed $removedCount lines from output")
        }
    }

    private fun getDefaultWorkingDir(): String {
        return if (shellType == ShellType.ROOT) {
            "/"
        } else {
            context?.let { ShellEnvironment.getDefaultWorkingDirectory(it) }
                ?: shellEnv.home
        }
    }

    /**
     * Sends a command to the terminal.
     *
     * @param command The command to execute
     */
    fun sendCommand(command: String) {
        scope.launch {
            try {
                appendOutput(command + "\n")
                outputStream?.write("$command\n".toByteArray())
                outputStream?.flush()
                Logger.d("TerminalSession", "Sent command: $command")
            } catch (e: Exception) {
                Logger.e("TerminalSession", "Error sending command", e)
                appendOutput("\nError: ${e.message}\n")
            }
        }
    }

    /**
     * Sends Ctrl+C (interrupt signal) to the terminal.
     * Byte value 3 is the ASCII code for ETX (End of Text), which is Ctrl+C.
     */
    fun sendCtrlC() {
        scope.launch {
            try {
                outputStream?.write(3) // ASCII ETX = Ctrl+C
                outputStream?.flush()
                appendOutput("^C\n")
                Logger.d("TerminalSession", "Sent Ctrl+C")
            } catch (e: Exception) {
                Logger.w("TerminalSession", "Error sending Ctrl+C", e)
            }
        }
    }

    /**
     * Clears the terminal output buffer.
     */
    fun clearOutput() {
        val prompt = if (_isRootShell.value) "#" else "$"
        synchronized(bufferLock) {
            outputBuffer.clear()
            outputBuffer.append("$prompt ")
            lineCount = 1
            _output.value = outputBuffer.toString()
        }
        Logger.d("TerminalSession", "Output cleared")
    }

    /**
     * Stops the terminal session and cleans up resources.
     */
    fun stop() {
        Logger.d("TerminalSession", "Stopping terminal session")
        _isRunning.value = false
        outputJob?.cancel()
        scope.cancel()
        try {
            outputStream?.close()
            inputReader?.close()
            process?.destroyForcibly()
        } catch (e: Exception) {
            Logger.w("TerminalSession", "Error during cleanup", e)
        }
        process = null
        Logger.i("TerminalSession", "Terminal session stopped")
    }

    /**
     * Returns the current shell environment information.
     */
    fun getShellEnvironment(): ShellEnvironment = shellEnv

    /**
     * Checks if this is a root shell session.
     */
    fun isRoot(): Boolean = _isRootShell.value
}
