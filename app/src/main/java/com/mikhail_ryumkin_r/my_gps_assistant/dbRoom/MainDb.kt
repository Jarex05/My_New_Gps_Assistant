package com.mikhail_ryumkin_r.my_gps_assistant.dbRoom

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database (entities = [TrackItemChet::class, RecordingDraftPoint::class], version = 3, exportSchema = false)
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

        @Volatile
        var INSTANCE: MainDb? = null
        fun getDatabase(context: Context): MainDb {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MainDb::class.java,
                    "GpsAssistant.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
                INSTANCE = instance
                return instance
            }
        }
    }
}
