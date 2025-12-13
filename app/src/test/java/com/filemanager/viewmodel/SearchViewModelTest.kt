package com.filemanager.viewmodel

import com.filemanager.util.MainDispatcherRule
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Unit tests for SearchViewModel.
 * Tests search functionality and state management.
 */
class SearchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var viewModel: SearchViewModel

    @Before
    fun setup() {
        viewModel = SearchViewModel()
    }

    @Test
    fun `initial state has empty query`() {
        // Then
        assertEquals("", viewModel.uiState.value.query)
    }

    @Test
    fun `initial state has empty results`() {
        // Then
        assertTrue(viewModel.uiState.value.results.isEmpty())
    }

    @Test
    fun `initial state is not searching`() {
        // Then
        assertFalse(viewModel.uiState.value.isSearching)
    }

    @Test
    fun `initial state has default search path`() {
        // Then
        assertNotNull(viewModel.uiState.value.searchPath)
    }

    @Test
    fun `search does not search when query is less than 2 characters`() {
        // When
        viewModel.search("a")

        // Then
        assertFalse(viewModel.uiState.value.isSearching)
        assertTrue(viewModel.uiState.value.results.isEmpty())
    }

    @Test
    fun `search does not search when query is empty`() {
        // When
        viewModel.search("")

        // Then
        assertFalse(viewModel.uiState.value.isSearching)
    }

    @Test
    fun `setSearchPath updates search path`() {
        // Given
        val newPath = "/storage/emulated/0/Documents"

        // When
        viewModel.setSearchPath(newPath)

        // Then
        assertEquals(newPath, viewModel.uiState.value.searchPath)
    }

    @Test
    fun `clearSearch resets query and results`() {
        // Given - perform a search first
        viewModel.search("test")

        // When
        viewModel.clearSearch()

        // Then
        assertEquals("", viewModel.uiState.value.query)
        assertTrue(viewModel.uiState.value.results.isEmpty())
        assertFalse(viewModel.uiState.value.isSearching)
    }
}
