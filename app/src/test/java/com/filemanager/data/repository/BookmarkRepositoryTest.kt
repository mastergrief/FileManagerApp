package com.filemanager.data.repository

import com.filemanager.data.database.BookmarkDao
import com.filemanager.data.model.Bookmark
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for BookmarkRepository.
 * Uses MockK to mock the BookmarkDao dependency.
 */
class BookmarkRepositoryTest {

    private lateinit var bookmarkDao: BookmarkDao
    private lateinit var repository: BookmarkRepository

    @Before
    fun setup() {
        bookmarkDao = mockk(relaxed = true)
        repository = BookmarkRepository(bookmarkDao)
    }

    @Test
    fun `getAllBookmarks returns flow of bookmarks from dao`() = runTest {
        // Given
        val bookmarks = listOf(
            Bookmark(1, "Home", "/storage/emulated/0", System.currentTimeMillis()),
            Bookmark(2, "Downloads", "/storage/emulated/0/Download", System.currentTimeMillis())
        )
        coEvery { bookmarkDao.getAllBookmarks() } returns flowOf(bookmarks)

        // When
        val result = repository.getAllBookmarks().first()

        // Then
        assertEquals(2, result.size)
        assertEquals("Home", result[0].name)
        assertEquals("Downloads", result[1].name)
    }

    @Test
    fun `getAllBookmarks returns empty list when no bookmarks exist`() = runTest {
        // Given
        coEvery { bookmarkDao.getAllBookmarks() } returns flowOf(emptyList())

        // When
        val result = repository.getAllBookmarks().first()

        // Then
        assertTrue(result.isEmpty())
    }

    @Test
    fun `addBookmark calls dao insertBookmark with correct bookmark`() = runTest {
        // Given
        val bookmark = Bookmark(0, "Test", "/test/path", System.currentTimeMillis())

        // When
        repository.addBookmark(bookmark)

        // Then
        coVerify { bookmarkDao.insertBookmark(bookmark) }
    }

    @Test
    fun `removeBookmark calls dao deleteBookmark with correct bookmark`() = runTest {
        // Given
        val bookmark = Bookmark(1, "Test", "/test/path", System.currentTimeMillis())

        // When
        repository.removeBookmark(bookmark)

        // Then
        coVerify { bookmarkDao.deleteBookmark(bookmark) }
    }

    @Test
    fun `isBookmarked returns true when path exists`() = runTest {
        // Given
        val path = "/test/path"
        coEvery { bookmarkDao.isBookmarked(path) } returns true

        // When
        val result = repository.isBookmarked(path)

        // Then
        assertTrue(result)
    }

    @Test
    fun `isBookmarked returns false when path does not exist`() = runTest {
        // Given
        val path = "/nonexistent/path"
        coEvery { bookmarkDao.isBookmarked(path) } returns false

        // When
        val result = repository.isBookmarked(path)

        // Then
        assertFalse(result)
    }
}
