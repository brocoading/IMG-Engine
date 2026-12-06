package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceUri: String,
    val thumbnailPath: String?,
    val width: Int,
    val height: Int,
    val editStackJson: String,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "batch_jobs")
data class BatchJobEntity(
    @PrimaryKey val id: String,
    val title: String,
    val jobType: String, // CONVERT, COMPRESS, WATERMARK, PDF, RENAME
    val totalCount: Int,
    val completedCount: Int,
    val status: String, // QUEUED, RUNNING, COMPLETED, FAILED
    val summary: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
