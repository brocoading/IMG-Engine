package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.domain.model.ImageOutputFormat
import com.example.engine.ImageMath
import com.example.engine.PdfPageSize
import com.example.ui.viewmodel.ToolWorkspaceUiState
import com.example.ui.viewmodel.ToolsWorkspaceViewModel
import kotlin.math.roundToInt

@Composable
fun ConverterToolPanel(
    state: ToolWorkspaceUiState,
    viewModel: ToolsWorkspaceViewModel,
    onPickSingle: () -> Unit,
    onPickMulti: () -> Unit
) {
    var format by remember { mutableStateOf(ImageOutputFormat.WEBP) }
    var quality by remember { mutableIntStateOf(90) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = onPickSingle, modifier = Modifier.weight(1f)) { Text("Pick 1 Image") }
        OutlinedButton(onClick = onPickMulti, modifier = Modifier.weight(1f)) { Text("Pick Batch (${state.selectedUris.size})") }
    }

    Text("Target Format (10 Supported)", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ImageOutputFormat.entries) { fmt ->
            FilterChip(selected = format == fmt, onClick = { format = fmt }, label = { Text(fmt.label) })
        }
    }

    if (format.supportsLossyQuality) {
        Text("Quality: $quality%", style = MaterialTheme.typography.labelLarge)
        Slider(value = quality.toFloat(), onValueChange = { quality = it.roundToInt() }, valueRange = 15f..100f)
    }

    if (state.selectedUris.size > 1) {
        Button(
            onClick = { viewModel.enqueueBatchJob("Batch Convert -> ${format.label}", "CONVERT", format, quality) },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Icon(Icons.Rounded.AutoMode, null)
            Spacer(Modifier.width(8.dp))
            Text("Queue Batch Convert (${state.selectedUris.size} files)")
        }
    } else {
        Button(
            onClick = { viewModel.convertSingle(format, quality) },
            enabled = state.primaryBitmap != null,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Icon(Icons.Rounded.SaveAlt, null)
            Spacer(Modifier.width(8.dp))
            Text("Convert & Save as ${format.label}")
        }
    }
}

@Composable
fun CompressorToolPanel(
    state: ToolWorkspaceUiState,
    viewModel: ToolsWorkspaceViewModel,
    onPickSingle: () -> Unit,
    onPickMulti: () -> Unit
) {
    var format by remember { mutableStateOf(ImageOutputFormat.JPG) }
    var useTargetKb by remember { mutableStateOf(true) }
    var targetKbText by remember { mutableStateOf("250") }
    var quality by remember { mutableIntStateOf(75) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = onPickSingle, modifier = Modifier.weight(1f)) { Text("Pick 1 Image") }
        OutlinedButton(onClick = onPickMulti, modifier = Modifier.weight(1f)) { Text("Batch (${state.selectedUris.size})") }
    }

    if (state.originalFileBytes > 0L) {
        val afterTxt = if (state.estimatedOutputBytes > 0L) ImageMath.formatByteSize(state.estimatedOutputBytes) else "Ready"
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Original: ${ImageMath.formatByteSize(state.originalFileBytes)}")
                Text("Output: $afterTxt", color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(ImageOutputFormat.JPG, ImageOutputFormat.WEBP, ImageOutputFormat.PNG).forEach { fmt ->
            FilterChip(selected = format == fmt, onClick = { format = fmt }, label = { Text(fmt.label) })
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Hit Exact Target Size (KB)", style = MaterialTheme.typography.titleSmall)
        Switch(checked = useTargetKb, onCheckedChange = { useTargetKb = it })
    }

    if (useTargetKb) {
        OutlinedTextField(
            value = targetKbText,
            onValueChange = { targetKbText = it.filter(Char::isDigit) },
            label = { Text("Target Size (KB)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(50, 100, 250, 500, 1024)) { kb ->
                FilterChip(
                    selected = targetKbText == kb.toString(),
                    onClick = { targetKbText = kb.toString() },
                    label = { Text(if (kb >= 1024) "1 MB" else "$kb KB") }
                )
            }
        }
    } else {
        Text("Compression Quality: $quality%", style = MaterialTheme.typography.labelLarge)
        Slider(value = quality.toFloat(), onValueChange = { quality = it.roundToInt() }, valueRange = 10f..100f)
    }

    val kbVal = targetKbText.toIntOrNull() ?: 250
    if (state.selectedUris.size > 1) {
        Button(
            onClick = { viewModel.enqueueBatchJob("Batch Compress", "COMPRESS", format, quality, if (useTargetKb) kbVal else 0) },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("Queue Batch Compression (${state.selectedUris.size})")
        }
    } else {
        Button(
            onClick = { viewModel.compressSingle(format, kbVal, quality, useTargetKb) },
            enabled = state.primaryBitmap != null,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("Compress & Save (EXIF Stripped)")
        }
    }
}

@Composable
fun ImageToPdfToolPanel(
    state: ToolWorkspaceUiState,
    viewModel: ToolsWorkspaceViewModel,
    onPickMulti: () -> Unit
) {
    var pageSize by remember { mutableStateOf(PdfPageSize.A4) }
    var marginPt by remember { mutableIntStateOf(24) }

    OutlinedButton(onClick = onPickMulti, modifier = Modifier.fillMaxWidth()) {
        Text("Select Images for PDF (${state.selectedUris.size} selected)")
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(PdfPageSize.entries) { ps ->
            FilterChip(selected = pageSize == ps, onClick = { pageSize = ps }, label = { Text(ps.label) })
        }
    }

    Text("Page Margin: ${marginPt}pt", style = MaterialTheme.typography.labelLarge)
    Slider(value = marginPt.toFloat(), onValueChange = { marginPt = it.roundToInt() }, valueRange = 0f..72f)

    state.selectedUris.forEachIndexed { idx, uri ->
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AsyncImage(model = uri, contentDescription = null, modifier = Modifier.height(48.dp).width(48.dp))
                Text("Page ${idx + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { viewModel.moveUri(idx, -1) }, enabled = idx > 0) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                }
                IconButton(onClick = { viewModel.moveUri(idx, 1) }, enabled = idx < state.selectedUris.lastIndex) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                }
            }
        }
    }

    Button(
        onClick = { viewModel.buildPdfFromSelected(pageSize, marginPt) },
        enabled = state.selectedUris.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) {
        Icon(Icons.Rounded.PictureAsPdf, null)
        Spacer(Modifier.width(8.dp))
        Text("Generate Multi-Page PDF")
    }
}

@Composable
fun PdfToImagesToolPanel(
    state: ToolWorkspaceUiState,
    viewModel: ToolsWorkspaceViewModel,
    onPickPdf: () -> Unit
) {
    var outFormat by remember { mutableStateOf(ImageOutputFormat.PNG) }

    Button(onClick = onPickPdf, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.PictureAsPdf, null)
        Spacer(Modifier.width(8.dp))
        Text("Pick PDF Document")
    }

    if (state.pdfPages.isNotEmpty()) {
        Text("${state.pdfPages.size} Pages Rendered", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(ImageOutputFormat.PNG, ImageOutputFormat.JPG, ImageOutputFormat.WEBP).forEach { fmt ->
                FilterChip(selected = outFormat == fmt, onClick = { outFormat = fmt }, label = { Text(fmt.label) })
            }
        }
        Button(
            onClick = { viewModel.exportAllPdfPages(outFormat) },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("Export All ${state.pdfPages.size} Pages as ${outFormat.label}")
        }
    }
}
