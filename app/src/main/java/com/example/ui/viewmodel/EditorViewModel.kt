package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ProjectRepository
import com.example.domain.model.AdjustmentConfig
import com.example.domain.model.AspectPreset
import com.example.domain.model.BlurMode
import com.example.domain.model.DrawStroke
import com.example.domain.model.DrawToolMode
import com.example.domain.model.EditDocument
import com.example.domain.model.FrameStyle
import com.example.domain.model.HslBand
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.OverlayFontStyle
import com.example.domain.model.RedactRegion
import com.example.domain.model.RedactStyle
import com.example.domain.model.StickerOverlayItem
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.WatermarkPosition
import com.example.engine.ImageIoEngine
import com.example.engine.ImageMath
import com.example.engine.NonDestructiveRenderEngine
import com.example.engine.OnDeviceAiAndUtilityEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class EditorTab(val title: String) {
    TRANSFORM("Transform"),
    ADJUST("Adjust"),
    FILTERS("Filters"),
    EFFECTS("Blur & FX"),
    DRAW("Draw"),
    TEXT("Text & Stick"),
    WATERMARK("Watermark"),
    LAYERS("Layers")
}

data class EditorUiState(
    val isLoading: Boolean = true,
    val isRendering: Boolean = false,
    val error: String? = null,
    val projectId: Long = -1L,
    val title: String = "Studio Project",
    val sourceUri: Uri? = null,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val originalBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val document: EditDocument = EditDocument(),
    val activeTab: EditorTab = EditorTab.ADJUST,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val activeDrawMode: DrawToolMode = DrawToolMode.BRUSH,
    val activeDrawColor: Long = 0xFF4F46E5,
    val activeDrawWidth: Float = 0.014f,
    val lastSavedTime: Long = 0L
)

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val imageIoEngine: ImageIoEngine,
    private val renderEngine: NonDestructiveRenderEngine,
    private val aiEngine: OnDeviceAiAndUtilityEngine,
    private val projectRepository: ProjectRepository,
    private val activeExportSession: ActiveExportSession
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<EditDocument>()
    private val redoStack = ArrayDeque<EditDocument>()
    private var subjectMask: Bitmap? = null
    private var renderJob: Job? = null
    private var autoSaveJob: Job? = null
    private var loadedUriKey: String? = null

    fun loadImage(uriString: String, projectId: Long, initialTabIndex: Int) {
        val key = "$uriString#$projectId"
        if (loadedUriKey == key && _uiState.value.originalBitmap != null) {
            _uiState.update {
                it.copy(activeTab = EditorTab.entries.getOrElse(initialTabIndex) { EditorTab.ADJUST })
            }
            return
        }
        loadedUriKey = key

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val uri = uriString.toUri()
            val meta = imageIoEngine.readImageMetadata(uri)
            val bmp = imageIoEngine.decodeSampledBitmap(uri, maxEdge = 1500)
            if (bmp == null) {
                _uiState.update { it.copy(isLoading = false, error = "Unable to decode this image file.") }
                return@launch
            }

            var doc = EditDocument()
            var title = meta.fileName.substringBeforeLast('.').ifBlank { "Studio Project" }
            var resolvedProjectId = projectId
            if (projectId > 0L) {
                projectRepository.getProject(projectId)?.let { proj ->
                    doc = projectRepository.decodeDocument(proj.editStackJson)
                    title = proj.title
                    resolvedProjectId = proj.id
                }
            }

            undoStack.clear()
            redoStack.clear()
            subjectMask?.recycle()
            subjectMask = null

            val tab = EditorTab.entries.getOrElse(initialTabIndex) { EditorTab.ADJUST }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    projectId = resolvedProjectId,
                    title = title,
                    sourceUri = uri,
                    sourceWidth = meta.width.takeIf { w -> w > 0 } ?: bmp.width,
                    sourceHeight = meta.height.takeIf { h -> h > 0 } ?: bmp.height,
                    originalBitmap = bmp,
                    previewBitmap = bmp,
                    document = doc,
                    activeTab = tab,
                    canUndo = false,
                    canRedo = false
                )
            }
            scheduleRender(doc, immediate = true)
        }
    }

    fun selectTab(tab: EditorTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    private fun commitDocument(newDoc: EditDocument, recordHistory: Boolean = true) {
        val prev = _uiState.value.document
        if (prev == newDoc) return
        if (recordHistory) {
            undoStack.addLast(prev)
            if (undoStack.size > 60) undoStack.removeFirst()
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                document = newDoc,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleRender(newDoc)
        scheduleAutoSave(newDoc)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _uiState.value.document
        val prev = undoStack.removeLast()
        redoStack.addLast(current)
        _uiState.update {
            it.copy(
                document = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleRender(prev, immediate = true)
        scheduleAutoSave(prev)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _uiState.value.document
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _uiState.update {
            it.copy(
                document = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleRender(next, immediate = true)
        scheduleAutoSave(next)
    }

    fun resetAll() {
        commitDocument(EditDocument())
    }

    // Transform Actions
    fun setAspectPreset(preset: AspectPreset) {
        val state = _uiState.value
        val newCrop = if (preset.ratio == null) NormRect() else {
            ImageMath.computeAspectCropRect(state.sourceWidth, state.sourceHeight, preset.ratio)
        }
        commitDocument(
            state.document.copy(
                transform = state.document.transform.copy(aspectPreset = preset, crop = newCrop)
            )
        )
    }

    fun updateCropRect(rect: NormRect) {
        val t = _uiState.value.document.transform
        commitDocument(_uiState.value.document.copy(transform = t.copy(crop = rect)))
    }

    fun rotate90() {
        val t = _uiState.value.document.transform
        commitDocument(_uiState.value.document.copy(transform = t.copy(rotation90Count = (t.rotation90Count + 1) % 4)))
    }

    fun flipHorizontal() {
        val t = _uiState.value.document.transform
        commitDocument(_uiState.value.document.copy(transform = t.copy(flipHorizontal = !t.flipHorizontal)))
    }

    fun flipVertical() {
        val t = _uiState.value.document.transform
        commitDocument(_uiState.value.document.copy(transform = t.copy(flipVertical = !t.flipVertical)))
    }

    fun setStraighten(deg: Float) {
        val t = _uiState.value.document.transform
        commitDocument(_uiState.value.document.copy(transform = t.copy(straightenDegrees = deg.coerceIn(-45f, 45f))))
    }

    fun setPerspective(px: Float, py: Float) {
        val t = _uiState.value.document.transform
        commitDocument(_uiState.value.document.copy(transform = t.copy(perspectiveX = px, perspectiveY = py)))
    }

    fun setResize(width: Int, height: Int, lockAspect: Boolean) {
        val t = _uiState.value.document.transform
        commitDocument(
            _uiState.value.document.copy(
                transform = t.copy(targetWidth = width.coerceAtLeast(0), targetHeight = height.coerceAtLeast(0), lockAspect = lockAspect)
            )
        )
    }

    // Adjustment Actions
    fun updateAdjustment(transform: (AdjustmentConfig) -> AdjustmentConfig) {
        val doc = _uiState.value.document
        commitDocument(doc.copy(adjustments = transform(doc.adjustments)))
    }

    fun updateCurvePoint(channel: Int, index: Int, newY: Float) {
        val adj = _uiState.value.document.adjustments
        fun patch(list: List<NormPoint>): List<NormPoint> = list.mapIndexed { i, p ->
            if (i == index) p.copy(y = newY.coerceIn(0f, 1f)) else p
        }
        val updated = when (channel) {
            1 -> adj.copy(redCurve = patch(adj.redCurve))
            2 -> adj.copy(greenCurve = patch(adj.greenCurve))
            3 -> adj.copy(blueCurve = patch(adj.blueCurve))
            else -> adj.copy(masterCurve = patch(adj.masterCurve))
        }
        commitDocument(_uiState.value.document.copy(adjustments = updated))
    }

    fun updateHslBand(bandIndex: Int, band: HslBand) {
        val adj = _uiState.value.document.adjustments
        val updated = adj.hslBands.mapIndexed { i, b -> if (i == bandIndex) band else b }
        commitDocument(_uiState.value.document.copy(adjustments = adj.copy(hslBands = updated)))
    }

    // Filter Actions
    fun selectFilter(filterId: String) {
        commitDocument(_uiState.value.document.copy(filterId = filterId))
    }

    fun setFilterIntensity(intensity: Float) {
        commitDocument(_uiState.value.document.copy(filterIntensity = intensity.coerceIn(0f, 1f)))
    }

    // Blur & Effects Actions
    fun setBlurMode(mode: BlurMode) {
        val fx = _uiState.value.document.effects
        commitDocument(_uiState.value.document.copy(effects = fx.copy(blurMode = mode)))
    }

    fun setBlurIntensity(intensity: Float) {
        val fx = _uiState.value.document.effects
        commitDocument(_uiState.value.document.copy(effects = fx.copy(blurIntensity = intensity.coerceIn(0.05f, 1f))))
    }

    fun setTiltShift(centerY: Float, band: Float) {
        val fx = _uiState.value.document.effects
        commitDocument(_uiState.value.document.copy(effects = fx.copy(tiltCenterY = centerY, tiltBandWidth = band)))
    }

    fun toggleRemoveBackground(bgColor: Long? = null) {
        val fx = _uiState.value.document.effects
        val enable = if (bgColor != null) true else !fx.removeBackground
        commitDocument(
            _uiState.value.document.copy(
                effects = fx.copy(removeBackground = enable, replacementBgArgb = bgColor)
            )
        )
    }

    fun addRedactRegion(style: RedactStyle) {
        val fx = _uiState.value.document.effects
        val region = RedactRegion(
            id = UUID.randomUUID().toString(),
            rect = NormRect(0.28f, 0.35f, 0.72f, 0.55f),
            style = style,
            strength = 0.7f
        )
        commitDocument(
            _uiState.value.document.copy(effects = fx.copy(redactRegions = fx.redactRegions + region))
        )
    }

    fun updateRedactRegion(id: String, rect: NormRect) {
        val fx = _uiState.value.document.effects
        val updated = fx.redactRegions.map { if (it.id == id) it.copy(rect = rect) else it }
        commitDocument(_uiState.value.document.copy(effects = fx.copy(redactRegions = updated)))
    }

    fun clearRedactRegions() {
        val fx = _uiState.value.document.effects
        commitDocument(_uiState.value.document.copy(effects = fx.copy(redactRegions = emptyList())))
    }

    // Draw Actions
    fun setDrawMode(mode: DrawToolMode) {
        _uiState.update { it.copy(activeDrawMode = mode) }
    }

    fun setDrawColor(color: Long) {
        _uiState.update { it.copy(activeDrawColor = color) }
    }

    fun setDrawWidth(widthNorm: Float) {
        _uiState.update { it.copy(activeDrawWidth = widthNorm) }
    }

    fun addDrawStroke(points: List<NormPoint>) {
        if (points.isEmpty()) return
        val state = _uiState.value
        val stroke = DrawStroke(
            id = UUID.randomUUID().toString(),
            mode = state.activeDrawMode,
            points = points,
            colorArgb = state.activeDrawColor,
            widthNorm = state.activeDrawWidth
        )
        commitDocument(state.document.copy(strokes = state.document.strokes + stroke))
    }

    fun clearDrawStrokes() {
        commitDocument(_uiState.value.document.copy(strokes = emptyList()))
    }

    // Text, Stickers & Frames
    fun addTextOverlay(text: String, fontStyle: OverlayFontStyle, colorArgb: Long, curveAmount: Float) {
        if (text.isBlank()) return
        val item = TextOverlayItem(
            id = UUID.randomUUID().toString(),
            text = text.trim(),
            colorArgb = colorArgb,
            fontStyle = fontStyle,
            curveAmount = curveAmount
        )
        commitDocument(_uiState.value.document.copy(texts = _uiState.value.document.texts + item))
    }

    fun updateLastTextOverlay(transform: (TextOverlayItem) -> TextOverlayItem) {
        val list = _uiState.value.document.texts
        if (list.isEmpty()) return
        val updated = list.dropLast(1) + transform(list.last())
        commitDocument(_uiState.value.document.copy(texts = updated))
    }

    fun removeTextOverlay(id: String) {
        val list = _uiState.value.document.texts.filterNot { it.id == id }
        commitDocument(_uiState.value.document.copy(texts = list))
    }

    fun addSticker(symbol: String) {
        val item = StickerOverlayItem(
            id = UUID.randomUUID().toString(),
            symbol = symbol,
            xNorm = 0.5f + ((-15..15).random() / 100f),
            yNorm = 0.45f + ((-15..15).random() / 100f)
        )
        commitDocument(_uiState.value.document.copy(stickers = _uiState.value.document.stickers + item))
    }

    fun clearStickers() {
        commitDocument(_uiState.value.document.copy(stickers = emptyList()))
    }

    fun setFrame(style: FrameStyle, thickness: Float = 0.045f, colorArgb: Long = 0xFFFFFFFF) {
        commitDocument(
            _uiState.value.document.copy(
                frame = _uiState.value.document.frame.copy(
                    style = style,
                    thicknessNorm = thickness,
                    colorArgb = colorArgb
                )
            )
        )
    }

    // Watermark
    fun updateWatermark(
        enabled: Boolean? = null,
        text: String? = null,
        position: WatermarkPosition? = null,
        opacity: Float? = null,
        scale: Float? = null
    ) {
        val wm = _uiState.value.document.watermark
        commitDocument(
            _uiState.value.document.copy(
                watermark = wm.copy(
                    enabled = enabled ?: wm.enabled,
                    text = text ?: wm.text,
                    position = position ?: wm.position,
                    opacity = opacity ?: wm.opacity,
                    scale = scale ?: wm.scale
                )
            )
        )
    }

    fun prepareExportSession(): Boolean {
        val state = _uiState.value
        val orig = state.originalBitmap ?: return false
        val rendered = state.previewBitmap ?: orig
        activeExportSession.sourceUri = state.sourceUri
        activeExportSession.projectId = state.projectId.takeIf { it > 0L }
        activeExportSession.projectTitle = state.title
        activeExportSession.originalBitmap = orig
        activeExportSession.renderedBitmap = rendered
        activeExportSession.editDocument = state.document
        return true
    }

    private fun scheduleRender(doc: EditDocument, immediate: Boolean = false) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (!immediate) delay(60)
            val src = _uiState.value.originalBitmap ?: return@launch
            _uiState.update { it.copy(isRendering = true) }

            val needsMask = doc.effects.removeBackground || doc.effects.blurMode == BlurMode.SUBJECT_BLUR
            if (needsMask && subjectMask == null) {
                subjectMask = aiEngine.segmentSubjectMask(src)
            }

            val rendered = renderEngine.render(src, doc, subjectMask)
            _uiState.update { it.copy(previewBitmap = rendered, isRendering = false) }
        }
    }

    private fun scheduleAutoSave(doc: EditDocument) {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(850)
            val state = _uiState.value
            val uri = state.sourceUri ?: return@launch
            val thumbBmp = state.previewBitmap ?: state.originalBitmap
            val thumbPath = thumbBmp?.let { imageIoEngine.saveThumbnail(it, "${state.title.hashCode()}_${uri.toString().hashCode()}") }
            val savedId = projectRepository.saveProject(
                existingId = state.projectId.takeIf { it > 0L },
                title = state.title,
                sourceUri = uri.toString(),
                thumbnailPath = thumbPath,
                width = state.previewBitmap?.width ?: state.sourceWidth,
                height = state.previewBitmap?.height ?: state.sourceHeight,
                document = doc
            )
            _uiState.update { it.copy(projectId = savedId, lastSavedTime = System.currentTimeMillis()) }
        }
    }
}
