package com.filemanager.viewmodel

import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filemanager.data.model.FileItem
import com.filemanager.data.model.Tab
import com.filemanager.data.repository.FileOperationResult
import com.filemanager.data.repository.FileRepository
import com.filemanager.util.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * UI state for the Files screen.
 *
 * @property tabs List of open tabs
 * @property selectedTabId ID of the currently selected tab
 * @property currentPath Current directory path
 * @property files List of files in the current directory
 * @property selectedFiles Set of selected file paths
 * @property isLoading Whether files are being loaded
 * @property showHidden Whether hidden files are visible
 * @property isSelectionMode Whether selection mode is active
 * @property sortBy Current sort criteria
 * @property sortAscending Whether sort order is ascending
 * @property clipboard Data in clipboard for copy/paste
 * @property error Current error message, if any
 */
data class FilesUiState(
    val tabs: List<Tab> = listOf(Tab(path = Environment.getExternalStorageDirectory().absolutePath, title = "Home")),
    val selectedTabId: String = "",
    val currentPath: String = Environment.getExternalStorageDirectory().absolutePath,
    val files: List<FileItem> = emptyList(),
    val selectedFiles: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val showHidden: Boolean = false,
    val isSelectionMode: Boolean = false,
    val sortBy: SortBy = SortBy.NAME,
    val sortAscending: Boolean = true,
    val clipboard: ClipboardData? = null,
    val error: String? = null
)

/**
 * Sort criteria for file listing.
 */
enum class SortBy { NAME, SIZE, DATE, TYPE }

/**
 * Data class representing clipboard contents.
 *
 * @property files List of files in clipboard
 * @property isCut Whether files should be moved (cut) or copied
 */
data class ClipboardData(
    val files: List<FileItem>,
    val isCut: Boolean
)

/**
 * ViewModel for the Files screen.
 * Manages file browsing, selection, and file operations.
 */
class FilesViewModel : ViewModel() {
    private val repository = FileRepository()

    private val _uiState = MutableStateFlow(FilesUiState())
    val uiState: StateFlow<FilesUiState> = _uiState.asStateFlow()

    companion object {
        private const val TAG = "FilesViewModel"
    }

    init {
        _uiState.value = _uiState.value.copy(selectedTabId = _uiState.value.tabs.first().id)
        loadFiles()
    }

    /**
     * Loads files from the specified path.
     * Updates UI state with loaded files or error.
     *
     * @param path Directory path to load (defaults to current path)
     */
    fun loadFiles(path: String = _uiState.value.currentPath) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)

            when (val result = repository.listFiles(path, _uiState.value.showHidden)) {
                is FileOperationResult.Success -> {
                    val sortedFiles = sortFiles(result.data)
                    _uiState.value = _uiState.value.copy(
                        currentPath = path,
                        files = sortedFiles,
                        isLoading = false,
                        selectedFiles = emptySet(),
                        isSelectionMode = false
                    )
                    updateCurrentTab(path)
                    Logger.d(TAG, "Loaded ${sortedFiles.size} files from $path")
                }
                is FileOperationResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = result.error.toUserMessage()
                    )
                    Logger.e(TAG, "Error loading files: ${result.error.toUserMessage()}")
                }
            }
        }
    }

    /**
     * Sorts files according to current sort settings.
     * Directories are always listed before files.
     */
    private fun sortFiles(files: List<FileItem>): List<FileItem> {
        val state = _uiState.value
        val sorted = when (state.sortBy) {
            SortBy.NAME -> files.sortedBy { it.name.lowercase() }
            SortBy.SIZE -> files.sortedBy { it.size }
            SortBy.DATE -> files.sortedBy { it.lastModified }
            SortBy.TYPE -> files.sortedBy { it.extension }
        }
        val withDirs = sorted.sortedByDescending { it.isDirectory }
        return if (state.sortAscending) withDirs else withDirs.reversed()
    }

    /**
     * Updates the current tab's path and title.
     */
    private fun updateCurrentTab(path: String) {
        val tabs = _uiState.value.tabs.map { tab ->
            if (tab.id == _uiState.value.selectedTabId) {
                tab.copy(path = path, title = path.substringAfterLast("/").ifEmpty { "Root" })
            } else tab
        }
        _uiState.value = _uiState.value.copy(tabs = tabs)
    }

    /**
     * Navigates to the parent directory.
     *
     * @return true if navigation occurred, false if already at root
     */
    fun navigateUp(): Boolean {
        val parent = _uiState.value.currentPath.substringBeforeLast("/")
        return if (parent.isNotEmpty()) {
            loadFiles(parent)
            true
        } else if (_uiState.value.currentPath != "/") {
            loadFiles("/")
            true
        } else {
            false
        }
    }

    /**
     * Opens a file or navigates into a directory.
     *
     * @param file The file to open
     */
    fun openFile(file: FileItem) {
        if (file.isDirectory) {
            loadFiles(file.path)
        }
    }

    /**
     * Toggles selection state of a file.
     *
     * @param file The file to toggle
     */
    fun toggleSelection(file: FileItem) {
        val selected = _uiState.value.selectedFiles.toMutableSet()
        if (selected.contains(file.path)) {
            selected.remove(file.path)
        } else {
            selected.add(file.path)
        }
        _uiState.value = _uiState.value.copy(
            selectedFiles = selected,
            isSelectionMode = selected.isNotEmpty()
        )
    }

    /**
     * Selects all files in the current directory.
     */
    fun selectAll() {
        _uiState.value = _uiState.value.copy(
            selectedFiles = _uiState.value.files.map { it.path }.toSet(),
            isSelectionMode = true
        )
    }

    /**
     * Clears all selections.
     */
    fun clearSelection() {
        _uiState.value = _uiState.value.copy(
            selectedFiles = emptySet(),
            isSelectionMode = false
        )
    }

    /**
     * Copies selected files to clipboard.
     */
    fun copySelected() {
        val selectedItems = _uiState.value.files.filter { _uiState.value.selectedFiles.contains(it.path) }
        _uiState.value = _uiState.value.copy(
            clipboard = ClipboardData(selectedItems, isCut = false)
        )
        clearSelection()
        Logger.d(TAG, "Copied ${selectedItems.size} files to clipboard")
    }

    /**
     * Cuts selected files to clipboard.
     */
    fun cutSelected() {
        val selectedItems = _uiState.value.files.filter { _uiState.value.selectedFiles.contains(it.path) }
        _uiState.value = _uiState.value.copy(
            clipboard = ClipboardData(selectedItems, isCut = true)
        )
        clearSelection()
        Logger.d(TAG, "Cut ${selectedItems.size} files to clipboard")
    }

    /**
     * Pastes files from clipboard to current directory.
     */
    fun paste() {
        val clipboard = _uiState.value.clipboard ?: return
        viewModelScope.launch {
            var hasErrors = false

            clipboard.files.forEach { file ->
                val result = if (clipboard.isCut) {
                    repository.moveFile(file.path, _uiState.value.currentPath)
                } else {
                    repository.copyFile(file.path, _uiState.value.currentPath)
                }

                if (result is FileOperationResult.Error) {
                    Logger.e(TAG, "Paste error: ${result.error.toUserMessage()}")
                    hasErrors = true
                }
            }

            _uiState.value = _uiState.value.copy(
                clipboard = null,
                error = if (hasErrors) "Some files could not be pasted" else null
            )
            loadFiles()
        }
    }

    /**
     * Deletes all selected files.
     */
    fun deleteSelected() {
        viewModelScope.launch {
            var hasErrors = false

            _uiState.value.selectedFiles.forEach { path ->
                val result = repository.deleteFile(path)
                if (result is FileOperationResult.Error) {
                    Logger.e(TAG, "Delete error: ${result.error.toUserMessage()}")
                    hasErrors = true
                }
            }

            clearSelection()

            if (hasErrors) {
                _uiState.value = _uiState.value.copy(
                    error = "Some files could not be deleted"
                )
            }

            loadFiles()
        }
    }

    /**
     * Creates a new folder in the current directory.
     *
     * @param name Name of the new folder
     */
    fun createFolder(name: String) {
        viewModelScope.launch {
            when (val result = repository.createFolder(_uiState.value.currentPath, name)) {
                is FileOperationResult.Success -> {
                    Logger.i(TAG, "Created folder: $name")
                    loadFiles()
                }
                is FileOperationResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        error = result.error.toUserMessage()
                    )
                }
            }
        }
    }

    /**
     * Creates a new file in the current directory.
     *
     * @param name Name of the new file
     */
    fun createFile(name: String) {
        viewModelScope.launch {
            when (val result = repository.createFile(_uiState.value.currentPath, name)) {
                is FileOperationResult.Success -> {
                    Logger.i(TAG, "Created file: $name")
                    loadFiles()
                }
                is FileOperationResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        error = result.error.toUserMessage()
                    )
                }
            }
        }
    }

    /**
     * Renames a file.
     *
     * @param oldPath Current path of the file
     * @param newName New name for the file
     */
    fun renameFile(oldPath: String, newName: String) {
        viewModelScope.launch {
            when (val result = repository.renameFile(oldPath, newName)) {
                is FileOperationResult.Success -> {
                    Logger.i(TAG, "Renamed to: $newName")
                    loadFiles()
                }
                is FileOperationResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        error = result.error.toUserMessage()
                    )
                }
            }
        }
    }

    /**
     * Toggles visibility of hidden files.
     */
    fun toggleShowHidden() {
        _uiState.value = _uiState.value.copy(showHidden = !_uiState.value.showHidden)
        loadFiles()
    }

    /**
     * Sets the sort criteria.
     *
     * @param sortBy New sort criteria
     */
    fun setSortBy(sortBy: SortBy) {
        _uiState.value = _uiState.value.copy(sortBy = sortBy)
        loadFiles()
    }

    /**
     * Toggles sort order between ascending and descending.
     */
    fun toggleSortOrder() {
        _uiState.value = _uiState.value.copy(sortAscending = !_uiState.value.sortAscending)
        loadFiles()
    }

    /**
     * Adds a new tab at the current path.
     */
    fun addTab() {
        val newTab = Tab(path = _uiState.value.currentPath, title = "New Tab")
        _uiState.value = _uiState.value.copy(
            tabs = _uiState.value.tabs + newTab,
            selectedTabId = newTab.id
        )
    }

    /**
     * Selects a tab and loads its path.
     *
     * @param tab The tab to select
     */
    fun selectTab(tab: Tab) {
        _uiState.value = _uiState.value.copy(selectedTabId = tab.id)
        loadFiles(tab.path)
    }

    /**
     * Closes a tab. Does nothing if it's the last tab.
     *
     * @param tab The tab to close
     */
    fun closeTab(tab: Tab) {
        if (_uiState.value.tabs.size <= 1) return
        val newTabs = _uiState.value.tabs.filter { it.id != tab.id }
        val newSelectedId = if (_uiState.value.selectedTabId == tab.id) {
            newTabs.first().id
        } else {
            _uiState.value.selectedTabId
        }
        _uiState.value = _uiState.value.copy(tabs = newTabs, selectedTabId = newSelectedId)
        val selectedTab = newTabs.find { it.id == newSelectedId }
        selectedTab?.let { loadFiles(it.path) }
    }

    /**
     * Clears the current error message.
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
