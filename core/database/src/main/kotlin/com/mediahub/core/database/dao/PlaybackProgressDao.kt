package com.mediahub.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mediahub.core.database.entity.PlaybackProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackProgressDao {

    @Upsert
    suspend fun upsert(entity: PlaybackProgressEntity)

    @Query("SELECT * FROM playback_progress ORDER BY updatedAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE serverId = :serverId AND itemId = :itemId")
    suspend fun get(serverId: String, itemId: String): PlaybackProgressEntity?

    @Query("DELETE FROM playback_progress WHERE serverId = :serverId AND itemId = :itemId")
    suspend fun delete(serverId: String, itemId: String)

    // updatedAtEpochMs <= 0 表示时间戳缺失（旧数据/迁移数据），不能当作"极旧"记录删除。
    @Query("DELETE FROM playback_progress WHERE updatedAtEpochMs > 0 AND updatedAtEpochMs < :beforeEpochMs")
    suspend fun deleteOlderThan(beforeEpochMs: Long): Int

    /**
     * 条目 63：清空全部播放记录。
     *
     * 用 DELETE 而非 DROP/重建：空表时返回 0 且不抛错，天然幂等。
     */
    @Query("DELETE FROM playback_progress")
    suspend fun deleteAll(): Int

    @Query("DELETE FROM playback_progress WHERE serverId = :serverId")
    suspend fun deleteByServer(serverId: String)

    @Query("SELECT * FROM playback_progress ORDER BY updatedAtEpochMs DESC")
    suspend fun getAll(): List<PlaybackProgressEntity>

    @Upsert
    suspend fun upsertAll(entities: List<PlaybackProgressEntity>)
}
