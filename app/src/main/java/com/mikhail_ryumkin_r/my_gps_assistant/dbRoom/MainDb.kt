package com.mikhail_ryumkin_r.my_gps_assistant.dbRoom

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [TrackItemChet::class, RecordingDraftPoint::class, RemovedRoute::class, RecordingDraftGap::class], version = 5, exportSchema = false)
abstract class MainDb : RoomDatabase() {

    abstract fun getDao(): DaoInterface
    companion object{
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trackChet ADD COLUMN from_catalog INTEGER NOT NULL DEFAULT 0")
            }
        }
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS recording_draft_points (" +
                        "latitude REAL NOT NULL, longitude REAL NOT NULL, meters REAL NOT NULL, " +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)"
                )
            }
        }
        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS removed_routes (" +
                        "routeId INTEGER NOT NULL PRIMARY KEY, title TEXT NOT NULL, " +
                        "pointsDigest BLOB NOT NULL, fromCatalog INTEGER NOT NULL)"
                )
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS recording_draft_gaps (" +
                        "meters REAL NOT NULL, durationMillis INTEGER NOT NULL, " +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)"
                )
            }
        }

        @Volatile
        var INSTANCE: MainDb? = null
        fun getDatabase(context: Context): MainDb {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MainDb::class.java,
                    "GpsAssistant.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
                INSTANCE = instance
                return instance
            }
        }
    }
}
