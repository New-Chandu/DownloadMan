package com.chandyou.downloadman.core.storage

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.chandyou.downloadman.core.model.AdblockSource
import kotlinx.coroutines.flow.Flow

@Dao
interface AdblockSourceDao {
    @Query("SELECT * FROM adblock_sources ORDER BY id DESC")
    fun observeAll(): Flow<List<AdblockSource>>

    @Query("SELECT * FROM adblock_sources WHERE enabled = 1")
    suspend fun getEnabled(): List<AdblockSource>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(source: AdblockSource): Long

    @Update
    suspend fun update(source: AdblockSource)

    @Delete
    suspend fun delete(source: AdblockSource)
}
