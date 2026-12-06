package com.example.data.local

import com.example.domain.model.EditDocument
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProjectRepository @Inject constructor(
    private val projectDao: ProjectDao,
    private val batchJobDao: BatchJobDao,
    private val json: Json
) {
    val allProjects: Flow<List<ProjectEntity>> = projectDao.observeAll()
    val favoriteProjects: Flow<List<ProjectEntity>> = projectDao.observeFavorites()
    val recentProjects: Flow<List<ProjectEntity>> = projectDao.observeRecent(10)
    val batchJobs: Flow<List<BatchJobEntity>> = batchJobDao.observeAll()

    suspend fun getProject(id: Long): ProjectEntity? = projectDao.getById(id)

    suspend fun saveProject(
        existingId: Long?,
        title: String,
        sourceUri: String,
        thumbnailPath: String?,
        width: Int,
        height: Int,
        document: EditDocument
    ): Long {
        val encoded = json.encodeToString(document)
        val now = System.currentTimeMillis()
        if (existingId != null && existingId > 0L) {
            val prev = projectDao.getById(existingId)
            if (prev != null) {
                projectDao.update(
                    prev.copy(
                        title = title,
                        thumbnailPath = thumbnailPath ?: prev.thumbnailPath,
                        width = width,
                        height = height,
                        editStackJson = encoded,
                        updatedAt = now
                    )
                )
                return existingId
            }
        }
        return projectDao.insert(
            ProjectEntity(
                title = title,
                sourceUri = sourceUri,
                thumbnailPath = thumbnailPath,
                width = width,
                height = height,
                editStackJson = encoded,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    fun decodeDocument(jsonString: String): EditDocument =
        runCatching { json.decodeFromString<EditDocument>(jsonString) }.getOrDefault(EditDocument())

    suspend fun toggleFavorite(id: Long, favorite: Boolean) {
        projectDao.setFavorite(id, favorite)
    }

    suspend fun deleteProject(id: Long) {
        projectDao.deleteById(id)
    }

    suspend fun upsertBatchJob(job: BatchJobEntity) {
        batchJobDao.upsert(job)
    }

    suspend fun updateBatchProgress(id: String, completed: Int, status: String, summary: String) {
        batchJobDao.updateProgress(id, completed, status, summary)
    }

    suspend fun clearFinishedBatchJobs() {
        batchJobDao.clearFinished()
    }

    suspend fun deleteBatchJob(id: String) {
        batchJobDao.deleteById(id)
    }
}
