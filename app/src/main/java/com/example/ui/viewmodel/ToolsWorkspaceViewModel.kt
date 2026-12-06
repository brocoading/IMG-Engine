package com.example.ui.viewmodel

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.EditDocument
import com.example.domain.model.ImageOutputFormat
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.OverlayFontStyle
import com.example.domain.model.PassportCountryPreset
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.ToolCatalog
import com.example.engine.BarcodeGenType
import com.example.engine.ExifTagEntry
import com.example.engine.FormatAndPdfEngine
import com.example.engine.ImageIoEngine
import com.example.engine.ImageMath
import com.example.engine.ImageMetadata
import com.example.engine.NonDestructiveRenderEngine
import com.example.engine.OnDeviceAiAndUtilityEngine
import com.example.engine.PdfPageSize
import com.example.engine.ScannedBarcode
import com.example.worker.BatchScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class ToolWorkspaceUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val selectedUris: List<Uri> = emptyList(),
    val primaryBitmap: Bitmap? = null,
    val secondaryBitmap: Bitmap? = null,
    val resultBitmap: Bitmap? = null,
    val pdfPages: List<Bitmap> = emptyList(),
    val metadata: ImageMetadata? = null,
    val estimatedOutputBytes: Long = 0L,
    val originalFileBytes: Long = 0L,
    val ocrText: String = "",
    val autoCaption: String = "",
    val detectedFacesCount: Int = 0,
    val scannedBarcodes: List<ScannedBarcode> = emptyList(),
    val paletteColors: List<Int> = emptyList(),
    val exifTags: List<ExifTagEntry> = emptyList(),
    val lastResultBytes: ByteArray? = null,
    val lastResultMime: String = "image/png",
    val lastResultExt: String = "png"
)

@HiltViewModel
class ToolsWorkspaceViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val imageIoEngine: ImageIoEngine,
    private val renderEngine: NonDestructiveRenderEngine,
    private val formatAndPdfEngine: FormatAndPdfEngine,
    private val aiEngine: OnDeviceAiAndUtilityEngine,
    private val batchScheduler: BatchScheduler,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ToolWorkspaceUiState())
    val uiState: StateFlow<ToolWorkspaceUiState> = _uiState.asStateFlow()

    fun setSingleUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, selectedUris = listOf(uri), statusMessage = null) }
            val meta = imageIoEngine.readImageMetadata(uri)
            val bmp = imageIoEngine.decodeSampledBitmap(uri, maxEdge = 1600)
            val exif = aiEngine.readExifTags(uri)
            val palette = bmp?.let { aiEngine.extractColorPalette(it, 6) }.orEmpty()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    primaryBitmap = bmp,
                    resultBitmap = bmp,
                    metadata = meta,
                    originalFileBytes = meta.sizeBytes,
                    exifTags = exif,
                    paletteColors = palette
                )
            }
        }
    }

    fun setSecondaryUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bmp = imageIoEngine.decodeSampledBitmap(uri, maxEdge = 1600)
            _uiState.update { it.copy(isBusy = false, secondaryBitmap = bmp) }
        }
    }

    fun setMultipleUris(uris: List<Uri>) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, selectedUris = uris) }
            val firstBmp = uris.firstOrNull()?.let { imageIoEngine.decodeSampledBitmap(it, 1200) }
            _uiState.update { it.copy(isBusy = false, primaryBitmap = firstBmp, resultBitmap = firstBmp) }
        }
    }

    fun moveUri(fromIdx: Int, delta: Int) {
        val list = _uiState.value.selectedUris.toMutableList()
        val toIdx = (fromIdx + delta).coerceIn(0, list.lastIndex)
        if (fromIdx in list.indices && fromIdx != toIdx) {
            val item = list.removeAt(fromIdx)
            list.add(toIdx, item)
            _uiState.update { it.copy(selectedUris = list) }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    // --- Convert & Compress ---
    fun convertSingle(format: ImageOutputFormat, quality: Int) {
        val bmp = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = formatAndPdfEngine.encodeToBytes(bmp, format, quality)
            val settings = prefsRepo.settingsFlow.first()
            val name = "IMG_Convert_${System.currentTimeMillis()}.${res.actualFormat.extension}"
            val saved = imageIoEngine.saveBytesToMediaStore(
                res.bytes, name, res.actualFormat.mimeType, settings.outputFolder,
                isDocument = res.actualFormat == ImageOutputFormat.PDF
            )
            _uiState.update {
                it.copy(
                    isBusy = false,
                    estimatedOutputBytes = res.bytes.size.toLong(),
                    lastResultBytes = res.bytes,
                    lastResultMime = res.actualFormat.mimeType,
                    lastResultExt = res.actualFormat.extension,
                    statusMessage = if (saved != null) {
                        (res.note?.let { n -> "$n\n" } ?: "") +
                            "Saved $name (${ImageMath.formatByteSize(res.bytes.size.toLong())})"
                    } else "Save failed."
                )
            }
        }
    }

    fun compressSingle(format: ImageOutputFormat, targetKb: Int, manualQuality: Int, useTargetSize: Boolean) {
        val bmp = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bytes = if (useTargetSize && targetKb > 0) {
                formatAndPdfEngine.compressToTargetBytes(bmp, format, targetKb * 1024L).bytes
            } else {
                formatAndPdfEngine.encodeToBytes(bmp, format, manualQuality).bytes
            }
            val settings = prefsRepo.settingsFlow.first()
            val name = "IMG_Compressed_${System.currentTimeMillis()}.${format.extension}"
            val saved = imageIoEngine.saveBytesToMediaStore(bytes, name, format.mimeType, settings.outputFolder)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    estimatedOutputBytes = bytes.size.toLong(),
                    lastResultBytes = bytes,
                    lastResultMime = format.mimeType,
                    lastResultExt = format.extension,
                    statusMessage = if (saved != null) {
                        "Compressed to ${ImageMath.formatByteSize(bytes.size.toLong())} (saved as $name)"
                    } else "Compression save failed."
                )
            }
        }
    }

    fun enqueueBatchJob(
        title: String,
        jobType: String,
        format: ImageOutputFormat = ImageOutputFormat.JPG,
        quality: Int = 90,
        targetKb: Int = 0,
        prefix: String = "IMG_Batch"
    ) {
        val uris = _uiState.value.selectedUris
        if (uris.isEmpty()) return
        viewModelScope.launch {
            batchScheduler.enqueueBatch(
                title = title,
                jobType = jobType,
                uris = uris,
                format = format,
                quality = quality,
                targetKb = targetKb,
                renamePrefix = prefix
            )
            _uiState.update { it.copy(statusMessage = "Queued ${uris.size} files in Background Batch Queue.") }
        }
    }

    // --- PDF Tools ---
    fun buildPdfFromSelected(pageSize: PdfPageSize, marginPt: Int) {
        val uris = _uiState.value.selectedUris
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bitmaps = uris.mapNotNull { imageIoEngine.decodeSampledBitmap(it, 1800) }
            if (bitmaps.isEmpty()) {
                _uiState.update { it.copy(isBusy = false, statusMessage = "No readable images found.") }
                return@launch
            }
            val pdfBytes = formatAndPdfEngine.imagesToPdf(bitmaps, pageSize, marginPt)
            bitmaps.forEach { it.recycle() }
            val settings = prefsRepo.settingsFlow.first()
            val name = "IMG_Doc_${System.currentTimeMillis()}.pdf"
            imageIoEngine.saveBytesToMediaStore(pdfBytes, name, "application/pdf", settings.outputFolder, isDocument = true)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    lastResultBytes = pdfBytes,
                    lastResultMime = "application/pdf",
                    lastResultExt = "pdf",
                    statusMessage = "Created $name (${ImageMath.formatByteSize(pdfBytes.size.toLong())}) in Documents/${settings.outputFolder}"
                )
            }
        }
    }

    fun loadPdfPages(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, pdfPages = emptyList()) }
            val pages = formatAndPdfEngine.pdfToImages(uri)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    pdfPages = pages,
                    statusMessage = "Rendered ${pages.size} PDF pages."
                )
            }
        }
    }

    fun exportAllPdfPages(format: ImageOutputFormat) {
        val pages = _uiState.value.pdfPages
        if (pages.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val settings = prefsRepo.settingsFlow.first()
            var count = 0
            pages.forEachIndexed { idx, bmp ->
                val enc = formatAndPdfEngine.encodeToBytes(bmp, format, 92)
                val name = "PDF_Page_${idx + 1}.${enc.actualFormat.extension}"
                if (imageIoEngine.saveBytesToMediaStore(enc.bytes, name, enc.actualFormat.mimeType, settings.outputFolder) != null) {
                    count++
                }
            }
            _uiState.update {
                it.copy(isBusy = false, statusMessage = "Exported $count PDF pages to Pictures/${settings.outputFolder}.")
            }
        }
    }

    // --- On-Device AI Suite ---
    fun runAiBgRemove(bgColor: Long?) {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val mask = aiEngine.segmentSubjectMask(src)
            val doc = EditDocument(
                effects = com.example.domain.model.EffectConfig(
                    removeBackground = true,
                    replacementBgArgb = bgColor
                )
            )
            val out = renderEngine.render(src, doc, mask)
            mask.recycle()
            _uiState.update { it.copy(isBusy = false, resultBitmap = out, statusMessage = "Subject cutout ready.") }
        }
    }

    fun runAiObjectRemove(rect: NormRect) {
        val src = _uiState.value.resultBitmap ?: _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val out = aiEngine.inpaintObjectRegion(src, rect)
            _uiState.update { it.copy(isBusy = false, resultBitmap = out, statusMessage = "Object region inpainted.") }
        }
    }

    fun runAiUpscale(factor: Int) {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val out = aiEngine.upscaleBitmap(src, factor)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    resultBitmap = out,
                    statusMessage = "Upscaled ${factor}x to ${out.width}×${out.height} px."
                )
            }
        }
    }

    fun runAiDenoise(strength: Float) {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val out = aiEngine.denoiseBitmap(src, strength)
            _uiState.update { it.copy(isBusy = false, resultBitmap = out, statusMessage = "Bilateral denoise complete.") }
        }
    }

    fun runAiFaceEnhance() {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val faces = aiEngine.detectFaces(src)
            val out = aiEngine.enhanceFaces(src, faces)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    detectedFacesCount = faces.size,
                    resultBitmap = out,
                    statusMessage = "Enhanced ${faces.size} detected face(s)."
                )
            }
        }
    }

    fun runAiColorize() {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val out = aiEngine.colorizeMonochrome(src)
            _uiState.update { it.copy(isBusy = false, resultBitmap = out, statusMessage = "Colorized image.") }
        }
    }

    fun runAiOcrAndCaption() {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val ocr = aiEngine.extractTextOcr(src)
            val faces = aiEngine.detectFaces(src)
            val caption = aiEngine.generateOfflineCaption(src, ocr.fullText, faces.size)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    ocrText = ocr.fullText.ifBlank { "No text detected in image." },
                    detectedFacesCount = faces.size,
                    autoCaption = caption
                )
            }
        }
    }

    // --- Creator Studio ---
    fun buildCollage(cols: Int, spacing: Int, radius: Float) {
        val uris = _uiState.value.selectedUris
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bmps = uris.mapNotNull { imageIoEngine.decodeSampledBitmap(it, 900) }
            val out = aiEngine.buildCollage(bmps, cols, spacing, radius)
            bmps.forEach { it.recycle() }
            _uiState.update { it.copy(isBusy = false, resultBitmap = out, statusMessage = "Collage built (${out.width}×${out.height}).") }
        }
    }

    fun buildMeme(topText: String, bottomText: String) {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val items = buildList {
                if (topText.isNotBlank()) {
                    add(
                        TextOverlayItem(
                            id = "top",
                            text = topText.uppercase(),
                            xNorm = 0.5f,
                            yNorm = 0.12f,
                            scale = 1.25f,
                            strokeWidth = 8f,
                            fontStyle = OverlayFontStyle.DISPLAY
                        )
                    )
                }
                if (bottomText.isNotBlank()) {
                    add(
                        TextOverlayItem(
                            id = "bottom",
                            text = bottomText.uppercase(),
                            xNorm = 0.5f,
                            yNorm = 0.88f,
                            scale = 1.25f,
                            strokeWidth = 8f,
                            fontStyle = OverlayFontStyle.DISPLAY
                        )
                    )
                }
            }
            val out = renderEngine.render(src, EditDocument(texts = items))
            _uiState.update { it.copy(isBusy = false, resultBitmap = out) }
        }
    }

    fun buildLongStitch(vertical: Boolean) {
        val uris = _uiState.value.selectedUris
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bmps = uris.mapNotNull { imageIoEngine.decodeSampledBitmap(it, 1200) }
            val out = aiEngine.buildLongStitch(bmps, vertical)
            bmps.forEach { it.recycle() }
            _uiState.update { it.copy(isBusy = false, resultBitmap = out, statusMessage = "Stitched ${bmps.size} screenshots.") }
        }
    }

    fun buildAnimatedGif(delayMs: Int) {
        val uris = _uiState.value.selectedUris
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bmps = uris.mapNotNull { imageIoEngine.decodeSampledBitmap(it, 640) }
            val gifBytes = formatAndPdfEngine.encodeAnimatedGif(bmps, delayMs)
            bmps.forEach { it.recycle() }
            val settings = prefsRepo.settingsFlow.first()
            val name = "IMG_Anim_${System.currentTimeMillis()}.gif"
            val saved = imageIoEngine.saveBytesToMediaStore(gifBytes, name, "image/gif", settings.outputFolder)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    lastResultBytes = gifBytes,
                    lastResultMime = "image/gif",
                    lastResultExt = "gif",
                    statusMessage = if (saved != null) "Saved $name (${ImageMath.formatByteSize(gifBytes.size.toLong())})" else "GIF export failed."
                )
            }
        }
    }

    fun buildPassport(preset: PassportCountryPreset, copies: Int, bgColor: Int) {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val out = aiEngine.buildPassportSheet(src, preset, copies, bgColor)
            _uiState.update { it.copy(isBusy = false, resultBitmap = out, statusMessage = "${preset.country} passport sheet ready.") }
        }
    }

    fun exportSignature(strokes: List<List<NormPoint>>, colorArgb: Long, strokeWidth: Float) {
        if (strokes.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bmp = Bitmap.createBitmap(1200, 480, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = colorArgb.toInt()
                style = android.graphics.Paint.Style.STROKE
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                this.strokeWidth = strokeWidth
            }
            for (s in strokes) {
                if (s.isEmpty()) continue
                val path = android.graphics.Path()
                path.moveTo(s.first().x * 1200f, s.first().y * 480f)
                for (i in 1 until s.size) path.lineTo(s[i].x * 1200f, s[i].y * 480f)
                canvas.drawPath(path, paint)
            }
            val enc = formatAndPdfEngine.encodeToBytes(bmp, ImageOutputFormat.PNG, 100)
            val settings = prefsRepo.settingsFlow.first()
            val name = "Signature_${System.currentTimeMillis()}.png"
            imageIoEngine.saveBytesToMediaStore(enc.bytes, name, "image/png", settings.outputFolder)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    resultBitmap = bmp,
                    statusMessage = "Saved transparent $name to Pictures/${settings.outputFolder}."
                )
            }
        }
    }

    fun buildSticker() {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val out = aiEngine.buildStickerWithOutline(src)
            _uiState.update { it.copy(isBusy = false, resultBitmap = out, statusMessage = "Die-cut sticker ready.") }
        }
    }

    fun generateAppIconPack(cornerRadiusFrac: Float) {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val preview = aiEngine.generateAppIconPreview(src, cornerRadiusFrac)
            val settings = prefsRepo.settingsFlow.first()
            val iconSizes = listOf(16, 32, 48, 72, 96, 144, 180, 192, 512)
            var saved = 0
            for (sz in iconSizes) {
                val scaled = Bitmap.createScaledBitmap(preview, sz, sz, true)
                val bytes = formatAndPdfEngine.encodeToBytes(scaled, ImageOutputFormat.PNG, 100).bytes
                if (scaled != preview) scaled.recycle()
                if (imageIoEngine.saveBytesToMediaStore(bytes, "icon_${sz}x${sz}.png", "image/png", "${settings.outputFolder}/Icons") != null) {
                    saved++
                }
            }
            val icoBytes = formatAndPdfEngine.encodeToBytes(preview, ImageOutputFormat.ICO, 100).bytes
            imageIoEngine.saveBytesToMediaStore(icoBytes, "favicon.ico", "image/x-icon", "${settings.outputFolder}/Icons", isDocument = true)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    resultBitmap = preview,
                    statusMessage = "Exported $saved PNG icon sizes + favicon.ico to ${settings.outputFolder}/Icons."
                )
            }
        }
    }

    // --- Utilities ---
    fun scanBarcodesFromBitmap() {
        val src = _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val results = aiEngine.scanBarcodes(src)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    scannedBarcodes = results,
                    statusMessage = if (results.isEmpty()) "No QR or barcodes detected in image." else "Found ${results.size} code(s)."
                )
            }
        }
    }

    fun generateQrOrBarcode(content: String, type: BarcodeGenType, fgColor: Int, bgColor: Int) {
        if (content.isBlank()) return
        viewModelScope.launch {
            val res = aiEngine.generateBarcode(content, type, 720, fgColor, bgColor)
            res.onSuccess { bmp ->
                _uiState.update { it.copy(resultBitmap = bmp, statusMessage = "${type.label} generated.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Invalid input for ${type.label}: ${err.message}") }
            }
        }
    }

    fun saveEditedExif(updates: Map<String, String>) {
        val uri = _uiState.value.selectedUris.firstOrNull() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bytes = aiEngine.writeEditedExifCopy(uri, updates)
            if (bytes != null) {
                val settings = prefsRepo.settingsFlow.first()
                val name = "IMG_Exif_${System.currentTimeMillis()}.jpg"
                imageIoEngine.saveBytesToMediaStore(bytes, name, "image/jpeg", settings.outputFolder)
                _uiState.update { it.copy(isBusy = false, statusMessage = "Saved EXIF-updated copy $name.") }
            } else {
                _uiState.update { it.copy(isBusy = false, statusMessage = "Unable to update EXIF on this file format.") }
            }
        }
    }

    fun stripAllExif() {
        val bmp = _uiState.value.primaryBitmap ?: return
        convertSingle(ImageOutputFormat.JPG, 95)
    }

    fun setAsWallpaper(targetFlag: Int) {
        val bmp = _uiState.value.resultBitmap ?: _uiState.value.primaryBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val wm = WallpaperManager.getInstance(context)
                    wm.setBitmap(bmp, null, true, targetFlag)
                    true
                }.getOrDefault(false)
            }
            _uiState.update {
                it.copy(isBusy = false, statusMessage = if (ok) "Wallpaper updated!" else "Could not set wallpaper.")
            }
        }
    }

    fun saveResultBitmap(format: ImageOutputFormat = ImageOutputFormat.PNG) {
        val bmp = _uiState.value.resultBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val settings = prefsRepo.settingsFlow.first()
            val res = formatAndPdfEngine.encodeToBytes(bmp, format, settings.defaultQuality)
            val name = "IMG_Studio_${System.currentTimeMillis()}.${res.actualFormat.extension}"
            val saved = imageIoEngine.saveBytesToMediaStore(res.bytes, name, res.actualFormat.mimeType, settings.outputFolder)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (saved != null) "Saved $name to Pictures/${settings.outputFolder}." else "Save failed."
                )
            }
        }
    }

    suspend fun buildShareUriForResult(): Uri? {
        val bytes = _uiState.value.lastResultBytes ?: run {
            val bmp = _uiState.value.resultBitmap ?: return null
            formatAndPdfEngine.encodeToBytes(bmp, ImageOutputFormat.PNG, 100).bytes
        }
        val ext = if (_uiState.value.lastResultBytes != null) _uiState.value.lastResultExt else "png"
        return imageIoEngine.createShareableFileUri(bytes, "IMGEngine_Share.$ext")
    }
}
