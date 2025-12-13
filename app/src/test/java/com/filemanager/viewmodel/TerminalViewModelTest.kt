package com.filemanager.viewmodel

import com.filemanager.util.MainDispatcherRule
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Unit tests for TerminalViewModel.
 * Tests tab management functionality.
 */
class TerminalViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var viewModel: TerminalViewModel

    @Before
    fun setup() {
        viewModel = TerminalViewModel()
    }

    @Test
    fun `init creates default tab`() {
        // When - ViewModel is initialized in setup

        // Then
        val tabs = viewModel.tabs.value
        assertEquals(1, tabs.size)
    }

    @Test
    fun `init selects first tab`() {
        // When - ViewModel is initialized in setup

        // Then
        val selectedId = viewModel.selectedTabId.value
        val tabs = viewModel.tabs.value
        assertNotNull(selectedId)
        assertEquals(tabs.first().id, selectedId)
    }

    @Test
    fun `addTab adds new terminal tab`() {
        // Given
        val initialCount = viewModel.tabs.value.size

        // When
        viewModel.addTab()

        // Then
        assertEquals(initialCount + 1, viewModel.tabs.value.size)
    }

    @Test
    fun `addTab selects the new tab`() {
        // When
        viewModel.addTab()

        // Then
        val newTab = viewModel.tabs.value.last()
        assertEquals(newTab.id, viewModel.selectedTabId.value)
    }

    @Test
    fun `addTab with working directory uses provided directory`() {
        // Given
        val customDir = "/custom/directory"

        // When
        viewModel.addTab(customDir)

        // Then
        val newTab = viewModel.tabs.value.last()
        assertEquals(customDir, newTab.workingDirectory)
    }

    @Test
    fun `selectTab updates selectedTabId`() {
        // Given
        viewModel.addTab()
        val firstTab = viewModel.tabs.value.first()

        // When
        viewModel.selectTab(firstTab.id)

        // Then
        assertEquals(firstTab.id, viewModel.selectedTabId.value)
    }

    @Test
    fun `closeTab removes tab when multiple tabs exist`() {
        // Given
        viewModel.addTab()
        val tabToClose = viewModel.tabs.value.first()
        val initialCount = viewModel.tabs.value.size

        // When
        viewModel.closeTab(tabToClose.id)

        // Then
        assertEquals(initialCount - 1, viewModel.tabs.value.size)
        assertFalse(viewModel.tabs.value.any { it.id == tabToClose.id })
    }

    @Test
    fun `closeTab does not remove last remaining tab`() {
        // Given - only one tab exists
        val singleTab = viewModel.tabs.value.first()

        // When
        viewModel.closeTab(singleTab.id)

        // Then
        assertEquals(1, viewModel.tabs.value.size)
        assertTrue(viewModel.tabs.value.any { it.id == singleTab.id })
    }

    @Test
    fun `closeTab selects another tab when selected tab is closed`() {
        // Given
        viewModel.addTab()
        viewModel.addTab()
        val tabToClose = viewModel.tabs.value[1]
        viewModel.selectTab(tabToClose.id)

        // When
        viewModel.closeTab(tabToClose.id)

        // Then
        assertNotEquals(tabToClose.id, viewModel.selectedTabId.value)
        assertNotNull(viewModel.selectedTabId.value)
    }

    @Test
    fun `getCurrentTab returns selected tab`() {
        // Given
        viewModel.addTab()
        val secondTab = viewModel.tabs.value.last()
        viewModel.selectTab(secondTab.id)

        // When
        val currentTab = viewModel.getCurrentTab()

        // Then
        assertNotNull(currentTab)
        assertEquals(secondTab.id, currentTab?.id)
    }

    @Test
    fun `updateTabTitle updates the title of specified tab`() {
        // Given
        val tab = viewModel.tabs.value.first()
        val newTitle = "Custom Title"

        // When
        viewModel.updateTabTitle(tab.id, newTitle)

        // Then
        val updatedTab = viewModel.tabs.value.find { it.id == tab.id }
        assertEquals(newTitle, updatedTab?.title)
    }
}
