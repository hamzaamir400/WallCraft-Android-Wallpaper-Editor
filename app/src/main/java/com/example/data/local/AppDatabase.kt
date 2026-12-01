package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [WallpaperEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wallpaperDao(): WallpaperDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE wallpapers ADD COLUMN cropLeft REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE wallpapers ADD COLUMN cropTop REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE wallpapers ADD COLUMN cropRight REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE wallpapers ADD COLUMN cropBottom REAL NOT NULL DEFAULT 1.0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "wallcraft_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
