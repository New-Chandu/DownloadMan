package com.chandyou.downloadman.core.storage

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.chandyou.downloadman.core.model.BrowserScript
import kotlinx.coroutines.flow.Flow

@Dao
interface BrowserScriptDao {
    @Query("SELECT * FROM browser_scripts ORDER BY id DESC")
    fun observeAll(): Flow<List<BrowserScript>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(script: BrowserScript): Long

    @Update
    suspend fun update(script: BrowserScript)

    @Delete
    suspend fun delete(script: BrowserScript)
}
