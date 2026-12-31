package com.chandyou.downloadman.core.storage

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.chandyou.downloadman.core.model.BrowserBookmark
import kotlinx.coroutines.flow.Flow

@Dao
interface BrowserBookmarkDao {
    @Query("SELECT * FROM BrowserBookmark ORDER BY dateAdded DESC")
    fun observeAll(): Flow<List<BrowserBookmark>>

    @Query("SELECT * FROM BrowserBookmark WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): BrowserBookmark?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BrowserBookmark)

    @Delete
    suspend fun delete(bookmarks: List<BrowserBookmark>)
}
