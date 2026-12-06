package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ProjectEntity::class, BatchJobEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ImgEngineDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun batchJobDao(): BatchJobDao
}
