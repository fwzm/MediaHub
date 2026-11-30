package com.mediahub.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.mediahub.core.database.dao.AccountDao
import com.mediahub.core.database.dao.HiddenContentDao
import com.mediahub.core.database.dao.PlaybackProgressDao
import com.mediahub.core.database.dao.ServerDao
import com.mediahub.core.database.dao.SearchHistoryDao
import com.mediahub.core.database.dao.ServerEndpointDao
import com.mediahub.core.database.dao.SubtitleMemoryDao
import com.mediahub.core.database.dao.TraktWatchlistDao
import com.mediahub.core.database.dao.WatchStatsDao
import com.mediahub.core.database.entity.AccountEntity
import com.mediahub.core.database.entity.HiddenContentEntity
import com.mediahub.core.database.entity.PlaybackProgressEntity
import com.mediahub.core.database.entity.SearchHistoryEntity
import com.mediahub.core.database.entity.ServerEndpointEntity
import com.mediahub.core.database.entity.ServerEntity
import com.mediahub.core.database.entity.SubtitleMemoryEntity
import com.mediahub.core.database.entity.TraktTrackedShowEntity
import com.mediahub.core.database.entity.WatchSessionEntity

@Database(
    entities = [
        ServerEntity::class,
        ServerEndpointEntity::class,
        AccountEntity::class,
        PlaybackProgressEntity::class,
        SubtitleMemoryEntity::class,
        SearchHistoryEntity::class,
        WatchSessionEntity::class,
        HiddenContentEntity::class,
        TraktTrackedShowEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao
    abstract fun serverEndpointDao(): ServerEndpointDao
    abstract fun accountDao(): AccountDao
    abstract fun playbackProgressDao(): PlaybackProgressDao
    abstract fun subtitleMemoryDao(): SubtitleMemoryDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun watchStatsDao(): WatchStatsDao
    abstract fun hiddenContentDao(): HiddenContentDao
    abstract fun traktWatchlistDao(): TraktWatchlistDao

    companion object {
        const val NAME = "mediahub.db"

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE server_endpoints ADD COLUMN lastApiLatencyMs INTEGER")
                db.execSQL("ALTER TABLE server_endpoints ADD COLUMN lastMediaFirstByteMs INTEGER")
                db.execSQL("ALTER TABLE server_endpoints ADD COLUMN lastMediaThroughputMbps REAL")
                db.execSQL("ALTER TABLE server_endpoints ADD COLUMN lastProtocol TEXT")
                db.execSQL("ALTER TABLE server_endpoints ADD COLUMN lastSupportsRange INTEGER")
                db.execSQL("ALTER TABLE server_endpoints ADD COLUMN lastHttpCode INTEGER")
            }
        }
    }
}
