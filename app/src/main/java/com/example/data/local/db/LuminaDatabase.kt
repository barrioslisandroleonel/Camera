package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PhotoRecordEntity::class,
        AlbumEntity::class,
        EditHistoryEntity::class,
        AiHistoryEntity::class,
        CameraProfileEntity::class,
        CustomFilterEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LuminaDatabase : RoomDatabase() {
    abstract fun photoRecordDao(): PhotoRecordDao
    abstract fun albumDao(): AlbumDao
    abstract fun editHistoryDao(): EditHistoryDao
    abstract fun aiHistoryDao(): AiHistoryDao
    abstract fun cameraProfileDao(): CameraProfileDao
    abstract fun customFilterDao(): CustomFilterDao

    companion object {
        @Volatile
        private var INSTANCE: LuminaDatabase? = null

        fun getInstance(context: Context): LuminaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LuminaDatabase::class.java,
                    "lumina_camera_pro.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
