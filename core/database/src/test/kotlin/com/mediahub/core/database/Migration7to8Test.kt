package com.mediahub.core.database

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 条目 146：Room 迁移 7→8（新增本地追更表）。
 *
 * main 的 v6 已被搜索历史占用、v7 已被观影统计占用，Trakt 追更顺延到 v8。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration7to8Test {

    private fun openV7Database(): SupportSQLiteDatabase {
        val config = SupportSQLiteOpenHelper.Configuration.builder(
            RuntimeEnvironment.getApplication(),
        )
            .name(null) // in-memory
            .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
    }

    @Test
    fun `migrate 7 to 8 creates tracked shows table`() {
        val db = openV7Database()
        try {
            Migrations.MIGRATION_7_8.migrate(db)
            db.execSQL(
                "INSERT INTO trakt_tracked_shows (traktId, title, year, addedAtEpochMs) " +
                    "VALUES (123,'测试剧集',2024,1000)",
            )
            db.query("SELECT title FROM trakt_tracked_shows WHERE traktId = 123").use { c ->
                c.moveToFirst()
                assertEquals("测试剧集", c.getString(0))
            }
        } finally {
            db.close()
        }
    }
}
