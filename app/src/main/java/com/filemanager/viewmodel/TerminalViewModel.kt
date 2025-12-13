package com.filemanager.viewmodel

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import com.filemanager.terminal.ShellEnvironment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Represents a terminal tab.
 *
 * @property id Unique identifier for the tab
 * @property title Display title for the tab
 * @property workingDirectory Initial working directory for the terminal
 */
data class TerminalTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Terminal",
    val workingDirectory: String = Environment.getExternalStorageDirectory().absolutePath
)

/**
 * UI state for the Terminal screen.
 *
 * @property tabs List of open terminal tabs
 * @property selectedTabId ID of the currently selected tab
 */
data class TerminalUiState(
    val tabs: List<TerminalTab> = emptyList(),
    val selectedTabId: String = ""
)

/**
 * ViewModel for the Terminal screen.
 * Manages terminal tabs and their state.
 *
 * Note: This is a simple ViewModel that doesn't require Application context.
 * Terminal sessions are created in the UI layer with proper context.
 */
class TerminalViewModel : ViewModel() {

    private val _tabs = MutableStateFlow<List<TerminalTab>>(listOf(TerminalTab()))
    val tabs: StateFlow<List<TerminalTab>> = _tabs.asStateFlow()

    private val _selectedTabId = MutableStateFlow("")
    val selectedTabId: StateFlow<String> = _selectedTabId.asStateFlow()

    // Legacy state for compatibility
    private val _uiState = MutableStateFlow(TerminalUiState())
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    init {
        _selectedTabId.value = _tabs.value.first().id
        syncUiState()
    }

    /**
     * Syncs the legacy uiState with current tabs state.
     */
    private fun syncUiState() {
        _uiState.value = TerminalUiState(
            tabs = _tabs.value,
            selectedTabId = _selectedTabId.value
        )
    }

    /**
     * Adds a new terminal tab.
     *
     * @param workingDirectory Initial working directory (defaults to external storage)
     */
    fun addTab(workingDirectory: String = Environment.getExternalStorageDirectory().absolutePath) {
        val newTab = TerminalTab(workingDirectory = workingDirectory)
        _tabs.value = _tabs.value + newTab
        _selectedTabId.value = newTab.id
        syncUiState()
    }

    /**
     * Selects a tab by ID.
     *
     * @param tabId ID of the tab to select
     */
    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _selectedTabId.value = tabId
            syncUiState()
        }
    }

    /**
     * Selects a tab (legacy method).
     *
     * @param tab The tab to select
     */
    fun selectTab(tab: TerminalTab) {
        selectTab(tab.id)
    }

    /**
     * Closes a tab. Does nothing if it's the last tab.
     *
     * @param tabId ID of the tab to close
     */
    fun closeTab(tabId: String) {
        if (_tabs.value.size <= 1) return

        val newTabs = _tabs.value.filter { it.id != tabId }
        val newSelectedId = if (_selectedTabId.value == tabId) {
            newTabs.first().id
        } else {
            _selectedTabId.value
        }

        _tabs.value = newTabs
        _selectedTabId.value = newSelectedId
        syncUiState()
    }

    /**
     * Closes a tab (legacy method).
     *
     * @param tab The tab to close
     */
    fun closeTab(tab: TerminalTab) {
        closeTab(tab.id)
    }

    /**
     * Updates the title of a tab.
     *
     * @param tabId ID of the tab to update
     * @param title New title
     */
    fun updateTabTitle(tabId: String, title: String) {
        _tabs.value = _tabs.value.map { tab ->
            if (tab.id == tabId) tab.copy(title = title) else tab
        }
        syncUiState()
    }

    /**
     * Gets the currently selected tab.
     *
     * @return The selected tab, or null if none
     */
    fun getCurrentTab(): TerminalTab? {
        return _tabs.value.find { it.id == _selectedTabId.value }
    }
}
