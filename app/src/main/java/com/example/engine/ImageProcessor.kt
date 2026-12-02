package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import com.example.data.local.ScanFilterPreset
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NormalizedPoint(val x: Float, val y: Float)

object ImageProcessor {

    fun defaultCorners(): List<NormalizedPoint> = listOf(
        NormalizedPoint(0.08f, 0.08f), // Top-Left
        NormalizedPoint(0.92f, 0.08f), // Top-Right
        NormalizedPoint(0.92f, 0.92f), // Bottom-Right
        NormalizedPoint(0.08f, 0.92f)  // Bottom-Left
    )

    fun fullCorners(): List<NormalizedPoint> = listOf(
        NormalizedPoint(0f, 0f),
        NormalizedPoint(1f, 0f),
        NormalizedPoint(1f, 1f),
        NormalizedPoint(0f, 1f)
    )

    /**
     * Copies a URI to a memory-safe downsampled JPEG in the local workspace,
     * fixing EXIF rotation automatically. Optimized for 4GB RAM phones.
     */
    fun importUriToLocalFile(
        context: Context,
        uri: Uri,
        destFile: File,
        maxDimension: Int = 1800
    ): Boolean {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return false

            val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return false

            val rotation = context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f

            if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                if (rotated !== bitmap) bitmap.recycle()
                bitmap = rotated
            }

            bitmap = scaleDownIfNeeded(bitmap, maxDimension)
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            bitmap.recycle()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun decodeSampledBitmap(file: File, maxDimension: Int = 1600): Bitmap? {
        if (!file.exists()) return null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        return scaleDownIfNeeded(decoded, maxDimension)
    }

    fun rotateBitmapFile90(file: File): Boolean {
        val bitmap = decodeSampledBitmap(file, 2200) ?: return false
        val matrix = Matrix().apply { postRotate(90f) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return try {
            FileOutputStream(file).use { out ->
                rotated.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            rotated.recycle()
            true
        } catch (_: Throwable) {
            rotated.recycle()
            false
        }
    }

    /**
     * Lightweight on-device Automatic Document Edge Detection.
     * Computes luminance gradient magnitude on a small proxy grid and finds
     * extreme outer corner candidates around the document sheet.
     */
    fun detectDocumentEdges(bitmap: Bitmap): List<NormalizedPoint> {
        val targetW = 160
        val ratio = bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)
        val targetH = (targetW * ratio).roundToInt().coerceIn(80, 260)
        val small = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)

        val pixels = IntArray(targetW * targetH)
        small.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        if (small !== bitmap) small.recycle()

        val luma = IntArray(targetW * targetH)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            luma[i] = (r * 30 + g * 59 + b * 11) / 100
        }

        // Compute Sobel gradient magnitude
        val edgePoints = ArrayList<Pair<Int, Int>>()
        var maxGrad = 0
        val grad = IntArray(targetW * targetH)
        for (y in 2 until targetH - 2) {
            for (x in 2 until targetW - 2) {
                val idx = y * targetW + x
                val gx = -luma[idx - targetW - 1] + luma[idx - targetW + 1] -
                    2 * luma[idx - 1] + 2 * luma[idx + 1] -
                    luma[idx + targetW - 1] + luma[idx + targetW + 1]
                val gy = -luma[idx - targetW - 1] - 2 * luma[idx - targetW] - luma[idx - targetW + 1] +
                    luma[idx + targetW - 1] + 2 * luma[idx + targetW] + luma[idx + targetW + 1]
                val mag = abs(gx) + abs(gy)
                grad[idx] = mag
                if (mag > maxGrad) maxGrad = mag
            }
        }

        if (maxGrad < 60) return defaultCorners()
        val threshold = (maxGrad * 0.28f).toInt().coerceAtLeast(45)

        // Collect strong edges excluding extreme 3% frame border noise
        val marginX = (targetW * 0.03f).toInt()
        val marginY = (targetH * 0.03f).toInt()
        for (y in marginY until targetH - marginY) {
            for (x in marginX until targetW - marginX) {
                if (grad[y * targetW + x] >= threshold) {
                    edgePoints.add(x to y)
                }
            }
        }

        if (edgePoints.size < 20) return defaultCorners()

        // Find 4 extreme quadrilateral corners using (x+y) and (x-y) projections
        var tl = edgePoints[0]
        var br = edgePoints[0]
        var tr = edgePoints[0]
        var bl = edgePoints[0]
        var minSum = Int.MAX_VALUE
        var maxSum = Int.MIN_VALUE
        var maxDiff = Int.MIN_VALUE
        var minDiff = Int.MAX_VALUE

        for (pt in edgePoints) {
            val sum = pt.first + pt.second
            val diff = pt.first - pt.second
            if (sum < minSum) { minSum = sum; tl = pt }
            if (sum > maxSum) { maxSum = sum; br = pt }
            if (diff > maxDiff) { maxDiff = diff; tr = pt }
            if (diff < minDiff) { minDiff = diff; bl = pt }
        }

        val normTl = NormalizedPoint(tl.first / targetW.toFloat(), tl.second / targetH.toFloat())
        val normTr = NormalizedPoint(tr.first / targetW.toFloat(), tr.second / targetH.toFloat())
        val normBr = NormalizedPoint(br.first / targetW.toFloat(), br.second / targetH.toFloat())
        val normBl = NormalizedPoint(bl.first / targetW.toFloat(), bl.second / targetH.toFloat())

        // Sanity check: ensure quad covers a reasonable area (at least 18% width & height)
        val widthOk = (normTr.x - normTl.x) > 0.2f && (normBr.x - normBl.x) > 0.2f
        val heightOk = (normBl.y - normTl.y) > 0.2f && (normBr.y - normTr.y) > 0.2f
        return if (widthOk && heightOk) {
            listOf(normTl, normTr, normBr, normBl)
        } else {
            defaultCorners()
        }
    }

    /**
     * Real Perspective Correction & Crop using Android Matrix.setPolyToPoly.
     */
    fun warpPerspective(
        source: Bitmap,
        corners: List<NormalizedPoint>,
        maxOutputDim: Int = 1800
    ): Bitmap {
        if (corners.size != 4) return source.copy(Bitmap.Config.ARGB_8888, false)
        val w = source.width.toFloat()
        val h = source.height.toFloat()

        val tlX = corners[0].x.coerceIn(0f, 1f) * w
        val tlY = corners[0].y.coerceIn(0f, 1f) * h
        val trX = corners[1].x.coerceIn(0f, 1f) * w
        val trY = corners[1].y.coerceIn(0f, 1f) * h
        val brX = corners[2].x.coerceIn(0f, 1f) * w
        val brY = corners[2].y.coerceIn(0f, 1f) * h
        val blX = corners[3].x.coerceIn(0f, 1f) * w
        val blY = corners[3].y.coerceIn(0f, 1f) * h

        val topWidth = hypot(trX - tlX, trY - tlY)
        val bottomWidth = hypot(brX - blX, brY - blY)
        val leftHeight = hypot(blX - tlX, blY - tlY)
        val rightHeight = hypot(brX - trX, brY - trY)

        var outW = max(topWidth, bottomWidth).roundToInt().coerceAtLeast(100)
        var outH = max(leftHeight, rightHeight).roundToInt().coerceAtLeast(100)

        val scale = min(1f, maxOutputDim.toFloat() / max(outW, outH).toFloat())
        outW = (outW * scale).roundToInt().coerceAtLeast(100)
        outH = (outH * scale).roundToInt().coerceAtLeast(100)

        val srcPoly = floatArrayOf(tlX, tlY, trX, trY, brX, brY, blX, blY)
        val dstPoly = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPoly, 0, dstPoly, 0, 4)
        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (ok) {
            canvas.drawBitmap(source, matrix, paint)
        } else {
            canvas.drawBitmap(source, null, android.graphics.Rect(0, 0, outW, outH), paint)
        }
        return output
    }

    /**
     * Applies Brightness (-100..+100), Contrast (0.5..2.0), and Document Filter
     * (Original, Color Magic, Grayscale, Black & White adaptive threshold).
     */
    fun applyFilterAndAdjustments(
        source: Bitmap,
        filter: ScanFilterPreset,
        brightness: Float = 0f,
        contrast: Float = 1f
    ): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val effectiveContrast = when (filter) {
            ScanFilterPreset.COLOR_ENHANCE -> (contrast * 1.25f).coerceIn(0.5f, 2.5f)
            ScanFilterPreset.BLACK_AND_WHITE -> (contrast * 1.4f).coerceIn(0.5f, 2.8f)
            else -> contrast
        }
        val effectiveBrightness = when (filter) {
            ScanFilterPreset.COLOR_ENHANCE -> brightness + 10f
            else -> brightness
        }

        val cm = ColorMatrix()

        when (filter) {
            ScanFilterPreset.GRAYSCALE, ScanFilterPreset.BLACK_AND_WHITE -> {
                val sat = ColorMatrix().apply { setSaturation(0f) }
                cm.postConcat(sat)
            }
            ScanFilterPreset.COLOR_ENHANCE -> {
                val sat = ColorMatrix().apply { setSaturation(1.22f) }
                cm.postConcat(sat)
            }
            ScanFilterPreset.ORIGINAL -> Unit
        }

        val translate = (-0.5f * effectiveContrast + 0.5f) * 255f + effectiveBrightness
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                effectiveContrast, 0f, 0f, 0f, translate,
                0f, effectiveContrast, 0f, 0f, translate,
                0f, 0f, effectiveContrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(bcMatrix)
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)

        if (filter == ScanFilterPreset.BLACK_AND_WHITE) {
            applyAdaptiveDocumentBinarize(out)
        }
        return out
    }

    /**
     * Fast in-place Otsu-style document thresholding for crisp Black & White scans.
     */
    private fun applyAdaptiveDocumentBinarize(bitmap: Bitmap) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val histogram = IntArray(256)
        for (i in pixels.indices) {
            val luma = pixels[i] and 0xFF
            histogram[luma]++
        }

        // Otsu threshold computation
        val total = pixels.size
        var sum = 0L
        for (t in 0..255) sum += t.toLong() * histogram[t]

        var sumB = 0L
        var wB = 0
        var maxVar = 0.0
        var threshold = 128

        for (t in 0..255) {
            wB += histogram[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toLong() * histogram[t]
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val varBetween = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (varBetween > maxVar) {
                maxVar = varBetween
                threshold = t
            }
        }

        // Slightly bias threshold toward crisp white paper background
        val docCutoff = (threshold * 0.96f).toInt().coerceIn(45, 225)
        for (i in pixels.indices) {
            val luma = pixels[i] and 0xFF
            pixels[i] = if (luma >= docCutoff) 0xFFFFFFFF.toInt() else 0xFF10141A.toInt()
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while ((width / inSampleSize) > maxDim * 1.5f || (height / inSampleSize) > maxDim * 1.5f) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = min(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val newW = (w * ratio).roundToInt().coerceAtLeast(1)
        val newH = (h * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}
