package com.example.engine

import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.domain.model.ImageOutputFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ImageMetadata(
    val fileName: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String
)

@Singleton
class ImageIoEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val resolver get() = context.contentResolver

    suspend fun readImageMetadata(uri: Uri): ImageMetadata = withContext(Dispatchers.IO) {
        var name = "image_${System.currentTimeMillis()}"
        var size = 0L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }
        val mime = resolver.getType(uri) ?: "image/jpeg"
        ImageMetadata(
            fileName = name,
            width = opts.outWidth.coerceAtLeast(0),
            height = opts.outHeight.coerceAtLeast(0),
            sizeBytes = size,
            mimeType = mime
        )
    }

    suspend fun copyUriToAppWorkspace(uri: Uri): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "projects").apply { mkdirs() }
            val ext = (resolver.getType(uri)?.substringAfter('/') ?: "jpg")
                .substringBefore(';')
                .ifBlank { "jpg" }
            val target = File(dir, "src_${System.currentTimeMillis()}_${(100..999).random()}.$ext")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            Uri.fromFile(target)
        }.onFailure { Timber.w(it, "Failed copying uri to workspace") }.getOrNull()
    }

    suspend fun decodeSampledBitmap(uri: Uri, maxEdge: Int = 2048): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxEdge) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null

            val oriented = applyExifOrientation(uri, raw)
            if (oriented.config != Bitmap.Config.ARGB_8888) {
                oriented.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                oriented
            }
        }.onFailure { Timber.e(it, "decodeSampledBitmap failed") }.getOrNull()
    }

    suspend fun decodeRegion(uri: Uri, region: Rect, sampleSize: Int = 1): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    BitmapRegionDecoder.newInstance(stream)
                } else {
                    @Suppress("DEPRECATION")
                    BitmapRegionDecoder.newInstance(stream, false)
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize.coerceAtLeast(1)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bmp = decoder?.decodeRegion(region, opts)
                decoder?.recycle()
                bmp
            }
        }.getOrNull()
    }

    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }

    suspend fun saveThumbnail(bitmap: Bitmap, key: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "thumbnails").apply { mkdirs() }
            val file = File(dir, "thumb_${key}.jpg")
            val scale = 420f / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
            val thumb = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            FileOutputStream(file).use { out ->
                thumb.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            if (thumb != bitmap) thumb.recycle()
            file.absolutePath
        }.getOrNull()
    }

    suspend fun saveBytesToMediaStore(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        folderName: String,
        isDocument: Boolean = false
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val baseRel = if (isDocument) Environment.DIRECTORY_DOCUMENTS else Environment.DIRECTORY_PICTURES
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (isDocument) MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                if (isDocument) MediaStore.Files.getContentUri("external")
                else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$baseRel/$folderName")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(collection, values) ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }.onFailure { Timber.e(it, "saveBytesToMediaStore failed") }.getOrNull()
    }

    suspend fun createShareableFileUri(bytes: ByteArray, fileName: String): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { it.write(bytes) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.onFailure { Timber.e(it, "createShareableFileUri failed") }.getOrNull()
    }

    suspend fun readClipboardImageUri(): Uri? = withContext(Dispatchers.IO) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return@withContext null
        val clip = clipboard.primaryClip ?: return@withContext null
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            if (item.uri != null) {
                val type = resolver.getType(item.uri) ?: ""
                if (type.startsWith("image/") || item.uri.toString().endsWith(".png", true) ||
                    item.uri.toString().endsWith(".jpg", true)
                ) {
                    return@withContext item.uri
                }
            }
            val text = item.text?.toString()?.trim()
            if (!text.isNullOrBlank() && (text.startsWith("content://") || text.startsWith("file://"))) {
                return@withContext Uri.parse(text)
            }
        }
        null
    }

    suspend fun clearWorkingCache(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        fun deleteDir(dir: File) {
            dir.listFiles()?.forEach { child ->
                if (child.isDirectory) deleteDir(child)
                else {
                    freed += child.length()
                    child.delete()
                }
            }
        }
        deleteDir(File(context.cacheDir, "exports"))
        deleteDir(File(context.cacheDir, "camera"))
        freed
    }
}
