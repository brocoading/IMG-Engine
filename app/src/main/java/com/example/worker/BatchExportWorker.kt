package com.example.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.local.BatchJobEntity
import com.example.data.local.ProjectRepository
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.EditDocument
import com.example.domain.model.ImageOutputFormat
import com.example.domain.model.WatermarkConfig
import com.example.domain.model.WatermarkPosition
import com.example.engine.FormatAndPdfEngine
import com.example.engine.ImageIoEngine
import com.example.engine.NonDestructiveRenderEngine
import com.example.engine.PdfPageSize
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@HiltWorker
class BatchExportWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val imageIoEngine: ImageIoEngine,
    private val renderEngine: NonDestructiveRenderEngine,
    private val formatAndPdfEngine: FormatAndPdfEngine,
    private val projectRepository: ProjectRepository,
    private val prefsRepository: UserPreferencesRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val jobType = inputData.getString(KEY_JOB_TYPE) ?: "CONVERT"
        val uris = inputData.getStringArray(KEY_URIS)?.map { Uri.parse(it) }.orEmpty()
        if (uris.isEmpty()) return Result.failure()

        val formatName = inputData.getString(KEY_FORMAT) ?: ImageOutputFormat.JPG.name
        val format = runCatching { ImageOutputFormat.valueOf(formatName) }.getOrDefault(ImageOutputFormat.JPG)
        val quality = inputData.getInt(KEY_QUALITY, 90)
        val targetKb = inputData.getInt(KEY_TARGET_KB, 0)
        val watermarkText = inputData.getString(KEY_WATERMARK_TEXT) ?: ""
        val prefix = inputData.getString(KEY_RENAME_PREFIX) ?: "IMG_Batch"

        val settings = prefsRepository.settingsFlow.first()
        ensureNotificationChannel()

        projectRepository.updateBatchProgress(jobId, 0, "RUNNING", "Starting $jobType (${uris.size} files)…")

        var successCount = 0
        val pdfBitmaps = if (jobType == "PDF") mutableListOf<android.graphics.Bitmap>() else null

        uris.forEachIndexed { idx, uri ->
            val bmp = imageIoEngine.decodeSampledBitmap(uri, maxEdge = 2400)
            if (bmp != null) {
                when (jobType) {
                    "WATERMARK" -> {
                        val doc = EditDocument(
                            watermark = WatermarkConfig(
                                enabled = true,
                                text = watermarkText.ifBlank { "© IMG Engine" },
                                position = WatermarkPosition.BOTTOM_RIGHT,
                                opacity = 0.55f
                            )
                        )
                        val rendered = renderEngine.render(bmp, doc)
                        val enc = formatAndPdfEngine.encodeToBytes(rendered, format, quality)
                        val name = "${prefix}_${idx + 1}.${enc.actualFormat.extension}"
                        if (imageIoEngine.saveBytesToMediaStore(
                                enc.bytes, name, enc.actualFormat.mimeType, settings.outputFolder
                            ) != null
                        ) successCount++
                        rendered.recycle()
                        bmp.recycle()
                    }
                    "COMPRESS" -> {
                        val bytes = if (targetKb > 0) {
                            formatAndPdfEngine.compressToTargetBytes(bmp, format, targetKb * 1024L).bytes
                        } else {
                            formatAndPdfEngine.encodeToBytes(bmp, format, quality).bytes
                        }
                        val name = "${prefix}_compressed_${idx + 1}.${format.extension}"
                        if (imageIoEngine.saveBytesToMediaStore(
                                bytes, name, format.mimeType, settings.outputFolder
                            ) != null
                        ) successCount++
                        bmp.recycle()
                    }
                    "PDF" -> {
                        pdfBitmaps?.add(bmp)
                        successCount++
                    }
                    else -> { // CONVERT or RENAME
                        val enc = formatAndPdfEngine.encodeToBytes(bmp, format, quality)
                        val name = "${prefix}_${String.format(java.util.Locale.US, "%03d", idx + 1)}.${enc.actualFormat.extension}"
                        if (imageIoEngine.saveBytesToMediaStore(
                                enc.bytes, name, enc.actualFormat.mimeType, settings.outputFolder
                            ) != null
                        ) successCount++
                        bmp.recycle()
                    }
                }
            }
            projectRepository.updateBatchProgress(
                jobId,
                idx + 1,
                "RUNNING",
                "Processed ${idx + 1}/${uris.size}"
            )
            postProgressNotification(jobId.hashCode(), jobType, idx + 1, uris.size, false)
        }

        if (jobType == "PDF" && !pdfBitmaps.isNullOrEmpty()) {
            val pdfBytes = formatAndPdfEngine.imagesToPdf(pdfBitmaps, PdfPageSize.A4, 24)
            pdfBitmaps.forEach { it.recycle() }
            imageIoEngine.saveBytesToMediaStore(
                pdfBytes,
                "${prefix}_${System.currentTimeMillis()}.pdf",
                "application/pdf",
                settings.outputFolder,
                isDocument = true
            )
        }

        val summary = "Saved $successCount of ${uris.size} items to ${settings.outputFolder}"
        projectRepository.updateBatchProgress(jobId, uris.size, "COMPLETED", summary)
        postProgressNotification(jobId.hashCode(), jobType, uris.size, uris.size, true)
        return Result.success()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Batch Image Processing",
                NotificationManager.IMPORTANCE_LOW
            )
            mgr.createNotificationChannel(ch)
        }
    }

    private fun postProgressNotification(notifId: Int, type: String, done: Int, total: Int, finished: Boolean) {
        val mgr = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("IMG Engine • $type")
            .setContentText(if (finished) "Completed $done/$total files" else "Processing $done of $total…")
            .setOnlyAlertOnce(true)
            .setOngoing(!finished)
            .setProgress(total, done, false)
        runCatching { mgr.notify(notifId, builder.build()) }
    }

    companion object {
        const val CHANNEL_ID = "img_engine_batch"
        const val KEY_JOB_ID = "job_id"
        const val KEY_JOB_TYPE = "job_type"
        const val KEY_URIS = "uris"
        const val KEY_FORMAT = "format"
        const val KEY_QUALITY = "quality"
        const val KEY_TARGET_KB = "target_kb"
        const val KEY_WATERMARK_TEXT = "watermark_text"
        const val KEY_RENAME_PREFIX = "rename_prefix"
    }
}

@Singleton
class BatchScheduler @Inject constructor(
    private val workManager: WorkManager,
    private val projectRepository: ProjectRepository
) {
    suspend fun enqueueBatch(
        title: String,
        jobType: String,
        uris: List<Uri>,
        format: ImageOutputFormat = ImageOutputFormat.JPG,
        quality: Int = 90,
        targetKb: Int = 0,
        watermarkText: String = "",
        renamePrefix: String = "IMG_Engine"
    ): String {
        val jobId = UUID.randomUUID().toString()
        projectRepository.upsertBatchJob(
            BatchJobEntity(
                id = jobId,
                title = title,
                jobType = jobType,
                totalCount = uris.size,
                completedCount = 0,
                status = "QUEUED",
                summary = "Queued ${uris.size} files"
            )
        )
        val data = Data.Builder()
            .putString(BatchExportWorker.KEY_JOB_ID, jobId)
            .putString(BatchExportWorker.KEY_JOB_TYPE, jobType)
            .putStringArray(BatchExportWorker.KEY_URIS, uris.map { it.toString() }.toTypedArray())
            .putString(BatchExportWorker.KEY_FORMAT, format.name)
            .putInt(BatchExportWorker.KEY_QUALITY, quality)
            .putInt(BatchExportWorker.KEY_TARGET_KB, targetKb)
            .putString(BatchExportWorker.KEY_WATERMARK_TEXT, watermarkText)
            .putString(BatchExportWorker.KEY_RENAME_PREFIX, renamePrefix)
            .build()

        val req = OneTimeWorkRequestBuilder<BatchExportWorker>()
            .setInputData(data)
            .build()
        workManager.enqueue(req)
        return jobId
    }
}
