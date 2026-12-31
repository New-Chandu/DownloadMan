package com.chandyou.downloadman.core.storage

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.chandyou.downloadman.core.model.UserAgent
import kotlinx.coroutines.flow.Flow

@Dao
interface UserAgentDao {
    @Query("SELECT * FROM UserAgent ORDER BY id ASC")
    fun observeAll(): Flow<List<UserAgent>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(agents: List<UserAgent>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(agent: UserAgent)

    @Delete
    suspend fun delete(agent: UserAgent)
}
