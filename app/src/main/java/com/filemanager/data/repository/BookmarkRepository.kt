package com.filemanager.data.repository

import com.filemanager.data.database.BookmarkDao
import com.filemanager.data.model.Bookmark
import kotlinx.coroutines.flow.Flow

class BookmarkRepository(private val bookmarkDao: BookmarkDao) {

    fun getAllBookmarks(): Flow<List<Bookmark>> = bookmarkDao.getAllBookmarks()

    suspend fun addBookmark(name: String, path: String) {
        bookmarkDao.insertBookmark(Bookmark(name = name, path = path))
    }

    suspend fun removeBookmark(bookmark: Bookmark) {
        bookmarkDao.deleteBookmark(bookmark)
    }

    suspend fun isBookmarked(path: String): Boolean = bookmarkDao.isBookmarked(path)
}
