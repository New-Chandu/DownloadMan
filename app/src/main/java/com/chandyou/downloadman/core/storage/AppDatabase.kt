package com.chandyou.downloadman.core.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.chandyou.downloadman.core.model.AdblockRule
import com.chandyou.downloadman.core.model.AdblockSource
import com.chandyou.downloadman.core.model.BrowserBookmark
import com.chandyou.downloadman.core.model.BrowserScript
import com.chandyou.downloadman.core.model.DefaultUserAgents
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.DownloadPiece
import com.chandyou.downloadman.core.model.Header
import com.chandyou.downloadman.core.model.UserAgent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        DownloadInfo::class,
        DownloadPiece::class,
        Header::class,
        UserAgent::class,
        BrowserBookmark::class,
        AdblockRule::class,
        AdblockSource::class,
        BrowserScript::class
    ],
    version = 6
)
@TypeConverters(UUIDConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun userAgentDao(): UserAgentDao
    abstract fun browserBookmarkDao(): BrowserBookmarkDao
    abstract fun adblockRuleDao(): AdblockRuleDao
    abstract fun adblockSourceDao(): AdblockSourceDao
    abstract fun browserScriptDao(): BrowserScriptDao

    companion object {
        private const val DATABASE_NAME = "downloadman.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `UserAgent` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `userAgent` TEXT NOT NULL, `readOnly` INTEGER NOT NULL)"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `BrowserBookmark` (`url` TEXT NOT NULL, `name` TEXT NOT NULL, `dateAdded` INTEGER NOT NULL, PRIMARY KEY(`url`))"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `DownloadInfo` ADD COLUMN `uncompressArchive` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `adblock_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `host` TEXT NOT NULL, `ruleType` TEXT NOT NULL, `pattern` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `dateAdded` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_adblock_rules_host_ruleType_pattern` ON `adblock_rules` (`host`, `ruleType`, `pattern`)"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `adblock_rules` ADD COLUMN `sourceId` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "DROP INDEX IF EXISTS `index_adblock_rules_host_ruleType_pattern`"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_adblock_rules_host_ruleType_pattern_sourceId` ON `adblock_rules` (`host`, `ruleType`, `pattern`, `sourceId`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `adblock_sources` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `url` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `ruleCount` INTEGER NOT NULL, `lastUpdatedMs` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_adblock_sources_url` ON `adblock_sources` (`url`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `browser_scripts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `hostPattern` TEXT NOT NULL, `code` TEXT NOT NULL, `enabled` INTEGER NOT NULL)"
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { instance = it }
            }

        private fun buildDatabase(appContext: Context): AppDatabase {
            lateinit var database: AppDatabase
            database = Room.databaseBuilder(appContext, AppDatabase::class.java, DATABASE_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            database.userAgentDao().insertAll(DefaultUserAgents.list)
                        }
                    }

                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            val cursor = db.query("SELECT COUNT(*) FROM UserAgent")
                            val count = cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
                            if (count == 0) {
                                database.userAgentDao().insertAll(DefaultUserAgents.list)
                            }
                        }
                    }
                })
                .build()
            return database
        }
    }
}
