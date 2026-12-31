package com.chandyou.downloadman.core.storage

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.chandyou.downloadman.core.model.AdblockRule
import kotlinx.coroutines.flow.Flow

@Dao
interface AdblockRuleDao {
    @Query("SELECT * FROM adblock_rules ORDER BY dateAdded DESC")
    fun observeAll(): Flow<List<AdblockRule>>

    @Query("SELECT COUNT(*) FROM adblock_rules")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rule: AdblockRule): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(rules: List<AdblockRule>)

    @Update
    suspend fun update(rule: AdblockRule)

    @Delete
    suspend fun delete(rule: AdblockRule)

    @Query("DELETE FROM adblock_rules WHERE sourceId = :sourceId")
    suspend fun deleteBySourceId(sourceId: Long)

    @Query("DELETE FROM adblock_rules WHERE ruleType = 'CSS' AND sourceId = 0 AND LOWER(host) = LOWER(:host)")
    suspend fun deleteCustomCssForHost(host: String)

    @Query("DELETE FROM adblock_rules")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceForSource(sourceId: Long, rules: List<AdblockRule>) {
        deleteBySourceId(sourceId)
        rules.chunked(500).forEach { batch ->
            insertAll(batch)
        }
    }
}
