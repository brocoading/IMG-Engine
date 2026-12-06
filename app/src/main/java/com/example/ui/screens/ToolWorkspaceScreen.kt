package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ImageOutputFormat
import com.example.domain.model.StudioToolId
import com.example.domain.model.ToolCatalog
import com.example.domain.model.ToolCategory
import com.example.ui.components.BeforeAfterCompareSlider
import com.example.ui.components.CheckerboardBackground
import com.example.ui.components.ExpressiveLoadingOverlay
import com.example.ui.theme.StudioCanvasBackdrop
import com.example.ui.viewmodel.ToolsWorkspaceViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolWorkspaceScreen(
    toolIdName: String,
    initialUriString: String?,
    onBack: () -> Unit,
    onLaunchQrCamera: () -> Unit,
    viewModel: ToolsWorkspaceViewModel = hiltViewModel()
) {
    val toolId = remember(toolIdName) {
        runCatching { StudioToolId.valueOf(toolIdName) }.getOrDefault(StudioToolId.FORMAT_CONVERTER)
    }
    val toolSpec = remember(toolId) {
        ToolCatalog.allTools.firstOrNull { it.id == toolId } ?: ToolCatalog.allTools.first()
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialUriString) {
        if (!initialUriString.isNullOrBlank()) {
            val parts = initialUriString.split("|").mapNotNull { runCatching { it.toUri() }.getOrNull() }
            if (parts.size > 1) viewModel.setMultipleUris(parts)
            else if (parts.size == 1) viewModel.setSingleUri(parts.first())
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.setSingleUri(it) }
    }
    val secondaryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.setSecondaryUri(it) }
    }
    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(25)) { uris ->
        if (uris.isNotEmpty()) viewModel.setMultipleUris(uris)
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.loadPdfPages(it) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(toolSpec.name, style = MaterialTheme.typography.titleLarge)
                        Text(toolSpec.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Visual Preview Stage
                val primary = state.primaryBitmap
                val secondary = state.secondaryBitmap
                val result = state.resultBitmap
                if (toolId == StudioToolId.UTIL_COMPARE && primary != null && secondary != null) {
                    BeforeAfterCompareSlider(
                        beforeBitmap = primary,
                        afterBitmap = secondary,
                        modifier = Modifier.fillMaxWidth().height(260.dp)
                    )
                } else if (primary != null && result != null && primary !== result && toolSpec.category == ToolCategory.AI) {
                    BeforeAfterCompareSlider(
                        beforeBitmap = primary,
                        afterBitmap = result,
                        modifier = Modifier.fillMaxWidth().height(260.dp)
                    )
                } else if (result != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(StudioCanvasBackdrop),
                        contentAlignment = Alignment.Center
                    ) {
                        CheckerboardBackground(Modifier.fillMaxSize())
                        Image(
                            bitmap = result.asImageBitmap(),
                            contentDescription = "Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(8.dp)
                        )
                    }
                }

                // Tool-Specific Controls
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val pickSingle = {
                            singlePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        val pickSecondary = {
                            secondaryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        val pickMulti = {
                            multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        val pickPdf = {
                            pdfPicker.launch(arrayOf("application/pdf"))
                        }

                        when (toolId) {
                            StudioToolId.FORMAT_CONVERTER -> ConverterToolPanel(state, viewModel, pickSingle, pickMulti)
                            StudioToolId.TARGET_COMPRESSOR -> CompressorToolPanel(state, viewModel, pickSingle, pickMulti)
                            StudioToolId.IMAGE_TO_PDF -> ImageToPdfToolPanel(state, viewModel, pickMulti)
                            StudioToolId.PDF_TO_IMAGES -> PdfToImagesToolPanel(state, viewModel, pickPdf)
                            StudioToolId.AI_BG_REMOVER,
                            StudioToolId.AI_OBJECT_REMOVER,
                            StudioToolId.AI_UPSCALER,
                            StudioToolId.AI_DENOISE,
                            StudioToolId.AI_FACE_ENHANCE,
                            StudioToolId.AI_COLORIZE,
                            StudioToolId.AI_OCR,
                            StudioToolId.AI_AUTO_CAPTION -> {
                                AiToolsPanel(toolId, state, viewModel, pickSingle)
                                if (state.resultBitmap != null && toolId != StudioToolId.AI_OCR && toolId != StudioToolId.AI_AUTO_CAPTION) {
                                    SaveAndShareRow(
                                        onSave = { viewModel.saveResultBitmap(ImageOutputFormat.PNG) },
                                        onShare = {
                                            scope.launch {
                                                viewModel.buildShareUriForResult()?.let { uri ->
                                                    context.startActivity(
                                                        Intent.createChooser(
                                                            Intent(Intent.ACTION_SEND).apply {
                                                                type = "image/*"
                                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                            },
                                                            "Share"
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                            StudioToolId.CREATE_COLLAGE,
                            StudioToolId.CREATE_MEME,
                            StudioToolId.CREATE_LONG_STITCH,
                            StudioToolId.CREATE_GIF_MAKER,
                            StudioToolId.CREATE_PASSPORT_ID,
                            StudioToolId.CREATE_SIGNATURE,
                            StudioToolId.CREATE_STICKER,
                            StudioToolId.CREATE_APP_ICON -> {
                                CreatorToolsPanel(toolId, state, viewModel, pickSingle, pickMulti)
                                if (state.resultBitmap != null && toolId != StudioToolId.CREATE_SIGNATURE && toolId != StudioToolId.CREATE_APP_ICON) {
                                    SaveAndShareRow(
                                        onSave = { viewModel.saveResultBitmap(ImageOutputFormat.PNG) },
                                        onShare = {
                                            scope.launch {
                                                viewModel.buildShareUriForResult()?.let { uri ->
                                                    context.startActivity(
                                                        Intent.createChooser(
                                                            Intent(Intent.ACTION_SEND).apply {
                                                                type = "image/*"
                                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                            },
                                                            "Share"
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                            else -> UtilitiesPanel(
                                toolId = toolId,
                                state = state,
                                viewModel = viewModel,
                                onPickSingle = pickSingle,
                                onPickSecondary = pickSecondary,
                                onPickMulti = pickMulti,
                                onLaunchQrCamera = onLaunchQrCamera
                            )
                        }
                    }
                }
            }

            if (state.isBusy) {
                ExpressiveLoadingOverlay()
            }
        }
    }
}

@Composable
private fun SaveAndShareRow(
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Button(onClick = onSave, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.SaveAlt, null)
            Spacer(Modifier.width(6.dp))
            Text("Save Result")
        }
        OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Share, null)
            Spacer(Modifier.width(6.dp))
            Text("Share")
        }
    }
}
