package com.filemanager.data.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.filemanager.data.model.Bookmark
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Integration tests for BookmarkDao.
 * Uses an in-memory Room database for testing.
 */
@RunWith(AndroidJUnit4::class)
class BookmarkDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var bookmarkDao: BookmarkDao

    @Before
    fun setup() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        bookmarkDao = database.bookmarkDao()
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun insertBookmark_insertsBookmark() = runTest {
        // Given
        val bookmark = Bookmark(0, "Test", "/test/path", System.currentTimeMillis())

        // When
        bookmarkDao.insertBookmark(bookmark)
        val bookmarks = bookmarkDao.getAllBookmarks().first()

        // Then
        assertEquals(1, bookmarks.size)
        assertEquals("Test", bookmarks[0].name)
        assertEquals("/test/path", bookmarks[0].path)
    }

    @Test
    fun insertBookmark_generatesAutoIncrementId() = runTest {
        // Given
        val bookmark1 = Bookmark(0, "First", "/first", System.currentTimeMillis())
        val bookmark2 = Bookmark(0, "Second", "/second", System.currentTimeMillis())

        // When
        bookmarkDao.insertBookmark(bookmark1)
        bookmarkDao.insertBookmark(bookmark2)
        val bookmarks = bookmarkDao.getAllBookmarks().first()

        // Then
        assertNotEquals(bookmarks[0].id, bookmarks[1].id)
        assertTrue(bookmarks[0].id > 0)
        assertTrue(bookmarks[1].id > 0)
    }

    @Test
    fun getAllBookmarks_returnsAllBookmarks() = runTest {
        // Given
        val bookmark1 = Bookmark(0, "First", "/first", System.currentTimeMillis())
        val bookmark2 = Bookmark(0, "Second", "/second", System.currentTimeMillis())
        val bookmark3 = Bookmark(0, "Third", "/third", System.currentTimeMillis())

        bookmarkDao.insertBookmark(bookmark1)
        bookmarkDao.insertBookmark(bookmark2)
        bookmarkDao.insertBookmark(bookmark3)

        // When
        val bookmarks = bookmarkDao.getAllBookmarks().first()

        // Then
        assertEquals(3, bookmarks.size)
    }

    @Test
    fun getAllBookmarks_returnsOrderedByCreatedAtDesc() = runTest {
        // Given
        val now = System.currentTimeMillis()
        val bookmark1 = Bookmark(0, "Old", "/old", now - 1000)
        val bookmark2 = Bookmark(0, "New", "/new", now)

        bookmarkDao.insertBookmark(bookmark1)
        bookmarkDao.insertBookmark(bookmark2)

        // When
        val bookmarks = bookmarkDao.getAllBookmarks().first()

        // Then
        assertEquals("New", bookmarks[0].name)
        assertEquals("Old", bookmarks[1].name)
    }

    @Test
    fun getAllBookmarks_returnsEmptyListWhenNoBookmarks() = runTest {
        // When
        val bookmarks = bookmarkDao.getAllBookmarks().first()

        // Then
        assertTrue(bookmarks.isEmpty())
    }

    @Test
    fun deleteBookmark_removesBookmark() = runTest {
        // Given
        val bookmark = Bookmark(0, "Test", "/test/path", System.currentTimeMillis())
        bookmarkDao.insertBookmark(bookmark)
        val inserted = bookmarkDao.getAllBookmarks().first().first()

        // When
        bookmarkDao.deleteBookmark(inserted)
        val bookmarks = bookmarkDao.getAllBookmarks().first()

        // Then
        assertTrue(bookmarks.isEmpty())
    }

    @Test
    fun deleteBookmark_doesNotAffectOtherBookmarks() = runTest {
        // Given
        val bookmark1 = Bookmark(0, "Keep", "/keep", System.currentTimeMillis())
        val bookmark2 = Bookmark(0, "Delete", "/delete", System.currentTimeMillis())

        bookmarkDao.insertBookmark(bookmark1)
        bookmarkDao.insertBookmark(bookmark2)

        val bookmarks = bookmarkDao.getAllBookmarks().first()
        val toDelete = bookmarks.find { it.name == "Delete" }!!

        // When
        bookmarkDao.deleteBookmark(toDelete)
        val remaining = bookmarkDao.getAllBookmarks().first()

        // Then
        assertEquals(1, remaining.size)
        assertEquals("Keep", remaining[0].name)
    }

    @Test
    fun isBookmarked_returnsTrueWhenPathExists() = runTest {
        // Given
        val path = "/test/path"
        val bookmark = Bookmark(0, "Test", path, System.currentTimeMillis())
        bookmarkDao.insertBookmark(bookmark)

        // When
        val result = bookmarkDao.isBookmarked(path)

        // Then
        assertTrue(result)
    }

    @Test
    fun isBookmarked_returnsFalseWhenPathDoesNotExist() = runTest {
        // Given
        val bookmark = Bookmark(0, "Test", "/other/path", System.currentTimeMillis())
        bookmarkDao.insertBookmark(bookmark)

        // When
        val result = bookmarkDao.isBookmarked("/nonexistent/path")

        // Then
        assertFalse(result)
    }

    @Test
    fun isBookmarked_returnsFalseWhenDatabaseEmpty() = runTest {
        // When
        val result = bookmarkDao.isBookmarked("/any/path")

        // Then
        assertFalse(result)
    }
}
