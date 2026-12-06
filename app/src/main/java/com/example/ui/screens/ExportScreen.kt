package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.ImageOutputFormat
import com.example.engine.FormatAndPdfEngine
import com.example.engine.ImageIoEngine
import com.example.engine.ImageMath
import com.example.ui.components.BeforeAfterCompareSlider
import com.example.ui.viewmodel.ActiveExportSession
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class ExportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val session: ActiveExportSession,
    private val formatAndPdfEngine: FormatAndPdfEngine,
    private val imageIoEngine: ImageIoEngine,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {
    val settingsFlow = prefsRepo.settingsFlow

    suspend fun estimateSizeBytes(format: ImageOutputFormat, quality: Int): Int {
        val bmp = session.renderedBitmap ?: return 0
        return formatAndPdfEngine.encodeToBytes(bmp, format, quality).bytes.size
    }

    private suspend fun applyExifIfRequested(
        encodedBytes: ByteArray,
        actualFormat: ImageOutputFormat,
        stripExif: Boolean
    ): ByteArray = withContext(Dispatchers.IO) {
        if (stripExif) return@withContext encodedBytes
        val srcUri = session.sourceUri ?: return@withContext encodedBytes
        if (actualFormat != ImageOutputFormat.JPG && actualFormat != ImageOutputFormat.WEBP) {
            return@withContext encodedBytes
        }
        runCatching {
            val srcTags = context.contentResolver.openInputStream(srcUri)?.use { input ->
                val srcExif = ExifInterface(input)
                EXIF_TAGS_TO_PRESERVE.associateWith { tag -> srcExif.getAttribute(tag) }
            } ?: return@withContext encodedBytes

            if (srcTags.values.all { it.isNullOrBlank() }) return@withContext encodedBytes
            val tmp = File(context.cacheDir, "export_exif_${System.currentTimeMillis()}.${actualFormat.extension}")
            FileOutputStream(tmp).use { it.write(encodedBytes) }
            val dstExif = ExifInterface(tmp.absolutePath)
            srcTags.forEach { (tag, value) ->
                if (!value.isNullOrBlank()) dstExif.setAttribute(tag, value)
            }
            dstExif.saveAttributes()
            val updated = tmp.readBytes()
            tmp.delete()
            updated
        }.getOrDefault(encodedBytes)
    }

    suspend fun saveToDevice(format: ImageOutputFormat, quality: Int, stripExif: Boolean): String? {
        val bmp = session.renderedBitmap ?: return null
        val settings = prefsRepo.settingsFlow.first()
        val res = formatAndPdfEngine.encodeToBytes(bmp, format, quality)
        val finalBytes = applyExifIfRequested(res.bytes, res.actualFormat, stripExif)
        val fileName = "${session.projectTitle}_${System.currentTimeMillis()}.${res.actualFormat.extension}"
        val isDoc = res.actualFormat == ImageOutputFormat.PDF
        imageIoEngine.saveBytesToMediaStore(
            bytes = finalBytes,
            fileName = fileName,
            mimeType = res.actualFormat.mimeType,
            folderName = settings.outputFolder,
            isDocument = isDoc
        ) ?: return null
        return res.note ?: "Saved $fileName (${ImageMath.formatByteSize(finalBytes.size.toLong())})"
    }

    suspend fun prepareShareIntent(format: ImageOutputFormat, quality: Int, stripExif: Boolean): Intent? {
        val bmp = session.renderedBitmap ?: return null
        val res = formatAndPdfEngine.encodeToBytes(bmp, format, quality)
        val finalBytes = applyExifIfRequested(res.bytes, res.actualFormat, stripExif)
        val fileName = "${session.projectTitle}.${res.actualFormat.extension}"
        val uri = imageIoEngine.createShareableFileUri(finalBytes, fileName) ?: return null
        return Intent(Intent.ACTION_SEND).apply {
            type = res.actualFormat.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    companion object {
        private val EXIF_TAGS_TO_PRESERVE = listOf(
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_IMAGE_DESCRIPTION,
            ExifInterface.TAG_ARTIST,
            ExifInterface.TAG_COPYRIGHT,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_FOCAL_LENGTH
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    onBack: () -> Unit,
    viewModel: ExportViewModel = hiltViewModel()
) {
    val settings by viewModel.settingsFlow.collectAsStateWithLifecycle(initialValue = com.example.data.local.UserSettings())
    var format by remember(settings.defaultFormat) { mutableStateOf(settings.defaultFormat) }
    var quality by remember(settings.defaultQuality) { mutableIntStateOf(settings.defaultQuality) }
    var stripExif by remember { mutableStateOf(true) }
    var estimatedBytes by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(format, quality) {
        estimatedBytes = viewModel.estimateSizeBytes(format, quality)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.export_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        val orig = viewModel.session.originalBitmap
        val rendered = viewModel.session.renderedBitmap
        if (orig == null || rendered == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("No active edited image in session.", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = onBack) { Text("Back to Studio") }
                }
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                BeforeAfterCompareSlider(
                    beforeBitmap = orig,
                    afterBitmap = rendered,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                )

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.export_format), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (estimatedBytes > 0) "~${ImageMath.formatByteSize(estimatedBytes.toLong())}" else "—",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ImageOutputFormat.entries) { fmt ->
                                FilterChip(
                                    selected = format == fmt,
                                    onClick = { format = fmt },
                                    label = { Text(fmt.label) }
                                )
                            }
                        }

                        if (format.supportsLossyQuality) {
                            Text("${stringResource(R.string.export_quality)}: $quality%", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = quality.toFloat(),
                                onValueChange = { quality = it.roundToInt() },
                                valueRange = 15f..100f
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.export_strip_exif), style = MaterialTheme.typography.bodyLarge)
                            Switch(checked = stripExif, onCheckedChange = { stripExif = it })
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            scope.launch {
                                isSaving = true
                                val msg = viewModel.saveToDevice(format, quality, stripExif)
                                isSaving = false
                                snackbarHostState.showSnackbar(msg ?: "Export failed")
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("export_save_button")
                    ) {
                        Icon(Icons.Rounded.SaveAlt, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_save_gallery), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val intent = viewModel.prepareShareIntent(format, quality, stripExif)
                                if (intent != null) {
                                    context.startActivity(Intent.createChooser(intent, "Share via"))
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("export_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_share), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
