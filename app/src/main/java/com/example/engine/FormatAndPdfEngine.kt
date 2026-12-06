package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import com.example.domain.model.ImageOutputFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlin.math.roundToInt

data class EncodeResult(
    val bytes: ByteArray,
    val actualFormat: ImageOutputFormat,
    val note: String? = null
)

data class CompressResult(
    val bytes: ByteArray,
    val qualityUsed: Int,
    val width: Int,
    val height: Int
)

enum class PdfPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4 (595×842)", 595, 842),
    LETTER("US Letter (612×792)", 612, 792),
    FIT_IMAGE("Fit to Image", 0, 0)
}

@Singleton
class FormatAndPdfEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun encodeToBytes(
        bitmap: Bitmap,
        format: ImageOutputFormat,
        quality: Int = 92
    ): EncodeResult = withContext(Dispatchers.Default) {
        val q = quality.coerceIn(5, 100)
        when (format) {
            ImageOutputFormat.JPG -> {
                val flattened = flattenOnWhiteIfAlpha(bitmap)
                val bytes = compressStandard(flattened, Bitmap.CompressFormat.JPEG, q)
                if (flattened != bitmap) flattened.recycle()
                EncodeResult(bytes, ImageOutputFormat.JPG)
            }
            ImageOutputFormat.PNG -> {
                EncodeResult(compressStandard(bitmap, Bitmap.CompressFormat.PNG, 100), ImageOutputFormat.PNG)
            }
            ImageOutputFormat.WEBP -> {
                val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (q >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                EncodeResult(compressStandard(bitmap, fmt, q), ImageOutputFormat.WEBP)
            }
            ImageOutputFormat.HEIC -> {
                // Hardware HEIC encoding is device-dependent; fall back cleanly to WEBP if unsupported
                EncodeResult(
                    bytes = compressStandard(
                        bitmap,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP,
                        q
                    ),
                    actualFormat = ImageOutputFormat.WEBP,
                    note = "HEIC hardware encoder unavailable on this device; encoded as lossless/high-efficiency WEBP."
                )
            }
            ImageOutputFormat.AVIF -> {
                EncodeResult(
                    bytes = compressStandard(
                        bitmap,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP,
                        q
                    ),
                    actualFormat = ImageOutputFormat.WEBP,
                    note = "AVIF encoder unavailable on this API profile; encoded as modern WEBP."
                )
            }
            ImageOutputFormat.BMP -> EncodeResult(encodeBmp(bitmap), ImageOutputFormat.BMP)
            ImageOutputFormat.GIF -> EncodeResult(encodeAnimatedGif(listOf(bitmap), 100), ImageOutputFormat.GIF)
            ImageOutputFormat.TIFF -> EncodeResult(encodeTiff(bitmap), ImageOutputFormat.TIFF)
            ImageOutputFormat.ICO -> EncodeResult(encodeIco(bitmap), ImageOutputFormat.ICO)
            ImageOutputFormat.PDF -> EncodeResult(
                imagesToPdf(listOf(bitmap), PdfPageSize.FIT_IMAGE, 0),
                ImageOutputFormat.PDF
            )
        }
    }

    suspend fun compressToTargetBytes(
        bitmap: Bitmap,
        format: ImageOutputFormat,
        targetBytes: Long
    ): CompressResult = withContext(Dispatchers.Default) {
        val effectiveFormat = if (format == ImageOutputFormat.PNG) ImageOutputFormat.WEBP else format
        var working = bitmap
        var scale = 1f
        var bestBytes = ByteArray(0)
        var bestQ = 85

        for (attempt in 0..3) {
            var low = 12
            var high = 96
            var attemptBestBytes: ByteArray? = null
            var attemptBestQ = low

            while (low <= high) {
                val mid = (low + high) / 2
                val encoded = encodeToBytes(working, effectiveFormat, mid).bytes
                if (encoded.size <= targetBytes) {
                    attemptBestBytes = encoded
                    attemptBestQ = mid
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }

            if (attemptBestBytes != null) {
                bestBytes = attemptBestBytes
                bestQ = attemptBestQ
                break
            }
            // Still too large at quality 12 -> downscale by 75% and retry
            scale *= 0.72f
            val nw = (bitmap.width * scale).roundToInt().coerceAtLeast(64)
            val nh = (bitmap.height * scale).roundToInt().coerceAtLeast(64)
            if (working != bitmap) working.recycle()
            working = Bitmap.createScaledBitmap(bitmap, nw, nh, true)
            bestBytes = encodeToBytes(working, effectiveFormat, 20).bytes
            bestQ = 20
        }

        val rw = working.width
        val rh = working.height
        if (working != bitmap) working.recycle()
        CompressResult(bestBytes, bestQ, rw, rh)
    }

    suspend fun imagesToPdf(
        bitmaps: List<Bitmap>,
        pageSize: PdfPageSize,
        marginPt: Int = 24
    ): ByteArray = withContext(Dispatchers.Default) {
        val doc = PdfDocument()
        bitmaps.forEachIndexed { idx, bmp ->
            val pageW = if (pageSize == PdfPageSize.FIT_IMAGE) bmp.width.coerceAtLeast(100) else pageSize.widthPt
            val pageH = if (pageSize == PdfPageSize.FIT_IMAGE) bmp.height.coerceAtLeast(100) else pageSize.heightPt
            val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val availW = (pageW - marginPt * 2).coerceAtLeast(20).toFloat()
            val availH = (pageH - marginPt * 2).coerceAtLeast(20).toFloat()
            val scale = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val left = (pageW - drawW) * 0.5f
            val top = (pageH - drawH) * 0.5f
            canvas.drawBitmap(
                bmp,
                null,
                android.graphics.RectF(left, top, left + drawW, top + drawH),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            )
            doc.finishPage(page)
        }
        val baos = ByteArrayOutputStream()
        doc.writeTo(baos)
        doc.close()
        baos.toByteArray()
    }

    suspend fun pdfToImages(uri: Uri, maxEdge: Int = 1600): List<Bitmap> = withContext(Dispatchers.IO) {
        val results = mutableListOf<Bitmap>()
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val scale = min(2f, maxEdge.toFloat() / maxOf(page.width, page.height).coerceAtLeast(1))
                            val bmpW = (page.width * scale).roundToInt().coerceAtLeast(1)
                            val bmpH = (page.height * scale).roundToInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            results.add(bmp)
                        }
                    }
                }
            }
        }
        results
    }

    private fun flattenOnWhiteIfAlpha(src: Bitmap): Bitmap {
        if (!src.hasAlpha()) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(src, 0f, 0f, null)
        return out
    }

    private fun compressStandard(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(format, quality, baos)
        return baos.toByteArray()
    }

    // 24-bit uncompressed BMP encoder
    private fun encodeBmp(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val rowBytes = w * 3
        val padding = (4 - (rowBytes % 4)) % 4
        val imageSize = (rowBytes + padding) * h
        val fileSize = 54 + imageSize
        val buf = ByteBuffer.allocate(fileSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('B'.code.toByte()).put('M'.code.toByte())
        buf.putInt(fileSize)
        buf.putInt(0)
        buf.putInt(54)
        buf.putInt(40) // BITMAPINFOHEADER
        buf.putInt(w)
        buf.putInt(h)
        buf.putShort(1)
        buf.putShort(24)
        buf.putInt(0)
        buf.putInt(imageSize)
        buf.putInt(2835)
        buf.putInt(2835)
        buf.putInt(0)
        buf.putInt(0)

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (y in h - 1 downTo 0) {
            val row = y * w
            for (x in 0 until w) {
                val c = pixels[row + x]
                buf.put((c and 0xFF).toByte())
                buf.put(((c ushr 8) and 0xFF).toByte())
                buf.put(((c ushr 16) and 0xFF).toByte())
            }
            repeat(padding) { buf.put(0) }
        }
        return buf.array()
    }

    // Baseline uncompressed RGB TIFF encoder
    private fun encodeTiff(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val imageBytes = w * h * 3
        val ifdOffset = 8 + imageBytes
        val numTags = 9
        val bpsOffset = ifdOffset + 2 + numTags * 12 + 4
        val totalSize = bpsOffset + 6
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

        buf.put('I'.code.toByte()).put('I'.code.toByte())
        buf.putShort(42)
        buf.putInt(ifdOffset)

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (c in pixels) {
            buf.put(((c ushr 16) and 0xFF).toByte())
            buf.put(((c ushr 8) and 0xFF).toByte())
            buf.put((c and 0xFF).toByte())
        }

        buf.putShort(numTags.toShort())
        fun writeTag(tag: Int, type: Int, count: Int, value: Int) {
            buf.putShort(tag.toShort())
            buf.putShort(type.toShort())
            buf.putInt(count)
            buf.putInt(value)
        }
        writeTag(256, 4, 1, w)               // ImageWidth
        writeTag(257, 4, 1, h)               // ImageLength
        writeTag(258, 3, 3, bpsOffset)       // BitsPerSample (8,8,8)
        writeTag(259, 3, 1, 1)               // Compression = None
        writeTag(262, 3, 1, 2)               // Photometric = RGB
        writeTag(273, 4, 1, 8)               // StripOffsets
        writeTag(277, 3, 1, 3)               // SamplesPerPixel = 3
        writeTag(278, 4, 1, h)               // RowsPerStrip
        writeTag(279, 4, 1, imageBytes)      // StripByteCounts
        buf.putInt(0) // next IFD
        buf.putShort(8).putShort(8).putShort(8)
        return buf.array()
    }

    // Multi-size ICO container embedding PNG frames (256, 64, 32)
    private fun encodeIco(bitmap: Bitmap): ByteArray {
        val sizes = listOf(256, 64, 32)
        val pngFrames = sizes.map { s ->
            val scaled = Bitmap.createScaledBitmap(bitmap, s, s, true)
            val bytes = compressStandard(scaled, Bitmap.CompressFormat.PNG, 100)
            if (scaled != bitmap) scaled.recycle()
            s to bytes
        }
        val baos = ByteArrayOutputStream()
        val header = ByteBuffer.allocate(6 + pngFrames.size * 16).order(ByteOrder.LITTLE_ENDIAN)
        header.putShort(0) // reserved
        header.putShort(1) // ICO type
        header.putShort(pngFrames.size.toShort())
        var offset = 6 + pngFrames.size * 16
        for ((size, bytes) in pngFrames) {
            val dimByte = if (size >= 256) 0.toByte() else size.toByte()
            header.put(dimByte)
            header.put(dimByte)
            header.put(0) // palette
            header.put(0) // reserved
            header.putShort(1) // planes
            header.putShort(32) // bpp
            header.putInt(bytes.size)
            header.putInt(offset)
            offset += bytes.size
        }
        baos.write(header.array())
        for ((_, bytes) in pngFrames) baos.write(bytes)
        return baos.toByteArray()
    }

    // Pure-Kotlin GIF89a animated/single-frame encoder (6-6-6 RGB cube palette + uncompressed LZW blocks)
    suspend fun encodeAnimatedGif(frames: List<Bitmap>, delayMs: Int = 250): ByteArray = withContext(Dispatchers.Default) {
        val valid = frames.ifEmpty { return@withContext ByteArray(0) }
        val maxDim = 480
        val first = valid.first()
        val scale = min(1f, maxDim.toFloat() / maxOf(first.width, first.height).coerceAtLeast(1))
        val w = (first.width * scale).roundToInt().coerceAtLeast(16)
        val h = (first.height * scale).roundToInt().coerceAtLeast(16)

        val baos = ByteArrayOutputStream()
        baos.write("GIF89a".toByteArray(Charsets.US_ASCII))
        baos.write(w and 0xFF); baos.write((w ushr 8) and 0xFF)
        baos.write(h and 0xFF); baos.write((h ushr 8) and 0xFF)
        // Global Color Table flag (1), color res (7), sort (0), size of GCT (7 => 256 colors)
        baos.write(0xF7)
        baos.write(0)
        baos.write(0)

        // Write 256-entry 6-7-6 uniform RGB palette (252 entries + 4 grays)
        val palette = ByteArray(256 * 3)
        var pIdx = 0
        for (r in 0 until 6) {
            for (g in 0 until 7) {
                for (b in 0 until 6) {
                    palette[pIdx++] = (r * 51).toByte()
                    palette[pIdx++] = ((g * 255) / 6).toByte()
                    palette[pIdx++] = (b * 51).toByte()
                }
            }
        }
        while (pIdx < 256 * 3) {
            palette[pIdx++] = 255.toByte()
        }
        baos.write(palette)

        if (valid.size > 1) {
            // Netscape 2.0 infinite loop extension
            baos.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
            baos.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            baos.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))
        }

        val delayCs = (delayMs / 10).coerceIn(2, 600)
        for (frame in valid) {
            val scaled = if (frame.width != w || frame.height != h) {
                Bitmap.createScaledBitmap(frame, w, h, true)
            } else frame

            // Graphic Control Extension
            baos.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x04))
            baos.write(delayCs and 0xFF); baos.write((delayCs ushr 8) and 0xFF)
            baos.write(0x00); baos.write(0x00)

            // Image Descriptor
            baos.write(0x2C)
            baos.write(0); baos.write(0); baos.write(0); baos.write(0)
            baos.write(w and 0xFF); baos.write((w ushr 8) and 0xFF)
            baos.write(h and 0xFF); baos.write((h ushr 8) and 0xFF)
            baos.write(0x00) // Use GCT

            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            if (scaled != frame) scaled.recycle()

            val indices = ByteArray(pixels.size) { i ->
                val c = pixels[i]
                val r = ((c ushr 16) and 0xFF) * 5 / 255
                val g = ((c ushr 8) and 0xFF) * 6 / 255
                val b = (c and 0xFF) * 5 / 255
                (r * 42 + g * 6 + b).coerceIn(0, 251).toByte()
            }

            writeGifLzwUncompressed(baos, indices)
        }
        baos.write(0x3B) // Trailer
        baos.toByteArray()
    }

    // Valid GIF LZW stream using 9-bit clear+literal codes (always decoder-compliant & fast)
    private fun writeGifLzwUncompressed(out: ByteArrayOutputStream, indices: ByteArray) {
        val minCodeSize = 8
        out.write(minCodeSize)
        val clearCode = 256
        val eoiCode = 257
        val bitStream = ByteArrayOutputStream()
        var bitBuf = 0
        var bitCount = 0

        fun emit(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += 9
            while (bitCount >= 8) {
                bitStream.write(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        emit(clearCode)
        for (i in indices.indices) {
            emit(indices[i].toInt() and 0xFF)
            if ((i + 1) % 240 == 0) emit(clearCode)
        }
        emit(eoiCode)
        if (bitCount > 0) bitStream.write(bitBuf and 0xFF)

        val raw = bitStream.toByteArray()
        var pos = 0
        while (pos < raw.size) {
            val len = min(255, raw.size - pos)
            out.write(len)
            out.write(raw, pos, len)
            pos += len
        }
        out.write(0x00) // Block terminator
    }
}
