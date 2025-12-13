package com.filemanager.viewmodel

import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filemanager.data.model.FileItem
import com.filemanager.data.repository.FileOperationResult
import com.filemanager.data.repository.FileRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val results: List<FileItem> = emptyList(),
    val isSearching: Boolean = false,
    val searchPath: String = Environment.getExternalStorageDirectory().absolutePath
)

class SearchViewModel : ViewModel() {
    private val repository = FileRepository()

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    fun search(query: String) {
        searchJob?.cancel()
        if (query.length < 2) {
            _uiState.value = _uiState.value.copy(query = query, results = emptyList(), isSearching = false)
            return
        }

        _uiState.value = _uiState.value.copy(query = query, isSearching = true)

        searchJob = viewModelScope.launch {
            when (val result = repository.searchFiles(_uiState.value.searchPath, query)) {
                is FileOperationResult.Success -> {
                    _uiState.value = _uiState.value.copy(results = result.data, isSearching = false)
                }
                is FileOperationResult.Error -> {
                    _uiState.value = _uiState.value.copy(results = emptyList(), isSearching = false)
                }
            }
        }
    }

    fun setSearchPath(path: String) {
        _uiState.value = _uiState.value.copy(searchPath = path)
        if (_uiState.value.query.isNotEmpty()) {
            search(_uiState.value.query)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.value = SearchUiState(searchPath = _uiState.value.searchPath)
    }
}
