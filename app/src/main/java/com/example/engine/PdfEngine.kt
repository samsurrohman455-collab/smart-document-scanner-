package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

data class PageEditSpec(
    val originalPageIndex: Int,
    val rotationDeltaDegrees: Int = 0
)

object PdfEngine {

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    fun isPdfEncrypted(context: Context, file: File): Boolean {
        ensureInitialized(context)
        return try {
            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                doc.isEncrypted
            }
        } catch (_: Throwable) {
            // InvalidPasswordException means encrypted with non-empty password
            true
        }
    }

    fun verifyPassword(context: Context, file: File, password: String): Boolean {
        ensureInitialized(context)
        return try {
            PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly()).use { true }
        } catch (_: Throwable) {
            false
        }
    }

    fun getPageCount(context: Context, file: File, password: String? = null): Int {
        ensureInitialized(context)
        return try {
            val doc = if (password.isNullOrEmpty()) {
                PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
            } else {
                PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly())
            }
            doc.use { it.numberOfPages }
        } catch (_: Throwable) {
            0
        }
    }

    /**
     * Generates a multi-page PDF from processed Bitmap files, optionally encrypted with a password.
     * Also exports a thumbnail JPEG of page 1.
     */
    fun createPdfFromImageFiles(
        context: Context,
        imageFiles: List<File>,
        outputPdf: File,
        thumbnailFile: File?,
        jpegQuality: Int = 82,
        password: String? = null
    ): Int {
        ensureInitialized(context)
        outputPdf.parentFile?.mkdirs()

        val quality = (jpegQuality.coerceIn(30, 98)) / 100f
        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            imageFiles.forEachIndexed { idx, imgFile ->
                val bmp = ImageProcessor.decodeSampledBitmap(imgFile, 1800) ?: return@forEachIndexed
                if (idx == 0 && thumbnailFile != null) {
                    saveThumbnail(bmp, thumbnailFile)
                }

                // A4 proportional page sizing around 595pt width
                val pageWidth = 595f
                val aspect = bmp.height.toFloat() / bmp.width.coerceAtLeast(1)
                val pageHeight = (pageWidth * aspect).coerceIn(200f, 1400f)

                val page = PDPage(PDRectangle(pageWidth, pageHeight))
                doc.addPage(page)

                val pdImage = JPEGFactory.createFromImage(doc, bmp, quality)
                PDPageContentStream(doc, page).use { stream ->
                    stream.drawImage(pdImage, 0f, 0f, pageWidth, pageHeight)
                }
                bmp.recycle()
            }

            if (!password.isNullOrEmpty()) {
                val ap = AccessPermission()
                val spp = StandardProtectionPolicy(password, password, ap).apply {
                    encryptionKeyLength = 128
                }
                doc.protect(spp)
            }
            doc.save(outputPdf)
            return doc.numberOfPages
        }
    }

    fun generateThumbnailForPdf(
        context: Context,
        pdfFile: File,
        thumbnailFile: File,
        password: String? = null
    ): Boolean {
        val bmp = renderPdfPage(context, pdfFile, 0, maxWidth = 420, password = password) ?: return false
        val ok = saveThumbnail(bmp, thumbnailFile)
        bmp.recycle()
        return ok
    }

    private fun saveThumbnail(bitmap: Bitmap, dest: File): Boolean {
        return try {
            dest.parentFile?.mkdirs()
            val maxW = 400f
            val scale = min(1f, maxW / bitmap.width.coerceAtLeast(1))
            val thumb = Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
            FileOutputStream(dest).use { out ->
                thumb.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            if (thumb !== bitmap) thumb.recycle()
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Renders a single PDF page cleanly via Android PdfRenderer.
     * Handles encrypted PDFs by decrypting into an ephemeral cache file and removing it immediately.
     */
    fun renderPdfPage(
        context: Context,
        pdfFile: File,
        pageIndex: Int,
        maxWidth: Int = 1200,
        password: String? = null
    ): Bitmap? {
        if (!pdfFile.exists()) return null
        var tempDecrypted: File? = null
        val targetFile = if (!password.isNullOrEmpty()) {
            ensureInitialized(context)
            tempDecrypted = File.createTempFile("cs_view_", ".pdf", context.cacheDir)
            PDDocument.load(pdfFile, password, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                doc.isAllSecurityToBeRemoved = true
                doc.save(tempDecrypted)
            }
            tempDecrypted
        } else {
            pdfFile
        }

        return try {
            ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex < 0 || pageIndex >= renderer.pageCount) return null
                    renderer.openPage(pageIndex).use { page ->
                        val scale = min(2.0f, maxWidth.toFloat() / page.width.coerceAtLeast(1))
                        val w = (page.width * scale).roundToInt().coerceAtLeast(64)
                        val h = (page.height * scale).roundToInt().coerceAtLeast(64)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            tempDecrypted?.delete()
        }
    }

    fun mergePdfs(
        context: Context,
        inputFiles: List<File>,
        outputFile: File
    ): Int {
        ensureInitialized(context)
        outputFile.parentFile?.mkdirs()
        val merger = PDFMergerUtility()
        merger.destinationFileName = outputFile.absolutePath
        inputFiles.forEach { file ->
            if (file.exists()) merger.addSource(file)
        }
        merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
        return getPageCount(context, outputFile)
    }

    /**
     * Parses page selection expressions like "1-3, 5" (1-based) into 0-based page indices.
     */
    fun parsePageRanges(expr: String, totalPages: Int): List<Int> {
        if (expr.isBlank()) return (0 until totalPages).toList()
        val result = LinkedHashSet<Int>()
        expr.split(",").forEach { part ->
            val trimmed = part.trim()
            if (trimmed.contains("-")) {
                val bounds = trimmed.split("-")
                if (bounds.size == 2) {
                    val start = bounds[0].trim().toIntOrNull()?.coerceIn(1, totalPages)
                    val end = bounds[1].trim().toIntOrNull()?.coerceIn(1, totalPages)
                    if (start != null && end != null && start <= end) {
                        for (p in start..end) result.add(p - 1)
                    }
                }
            } else {
                val single = trimmed.toIntOrNull()
                if (single != null && single in 1..totalPages) {
                    result.add(single - 1)
                }
            }
        }
        return result.toList()
    }

    fun splitPdfByPages(
        context: Context,
        inputFile: File,
        pageIndicesZeroBased: List<Int>,
        outputFile: File,
        password: String? = null
    ): Int {
        ensureInitialized(context)
        outputFile.parentFile?.mkdirs()
        val srcDoc = if (password.isNullOrEmpty()) {
            PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly())
        } else {
            PDDocument.load(inputFile, password, MemoryUsageSetting.setupTempFileOnly())
        }
        srcDoc.use { src ->
            PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { dst ->
                pageIndicesZeroBased.forEach { idx ->
                    if (idx in 0 until src.numberOfPages) {
                        dst.importPage(src.getPage(idx))
                    }
                }
                dst.save(outputFile)
                return dst.numberOfPages
            }
        }
    }

    fun compressPdf(
        context: Context,
        inputFile: File,
        outputFile: File,
        targetMaxWidth: Int,
        jpegQuality: Int,
        password: String? = null
    ): Int {
        ensureInitialized(context)
        outputFile.parentFile?.mkdirs()
        val pageCount = getPageCount(context, inputFile, password)
        if (pageCount <= 0) return 0

        val quality = jpegQuality.coerceIn(25, 92) / 100f
        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
            for (i in 0 until pageCount) {
                val bmp = renderPdfPage(context, inputFile, i, maxWidth = targetMaxWidth, password = password)
                    ?: continue
                val pageWidth = 595f
                val pageHeight = pageWidth * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
                val page = PDPage(PDRectangle(pageWidth, pageHeight))
                outDoc.addPage(page)
                val pdImg = JPEGFactory.createFromImage(outDoc, bmp, quality)
                PDPageContentStream(outDoc, page).use { stream ->
                    stream.drawImage(pdImg, 0f, 0f, pageWidth, pageHeight)
                }
                bmp.recycle()
            }
            outDoc.save(outputFile)
            return outDoc.numberOfPages
        }
    }

    fun setOrRemovePassword(
        context: Context,
        inputFile: File,
        outputFile: File,
        currentPassword: String? = null,
        newPassword: String?
    ) {
        ensureInitialized(context)
        outputFile.parentFile?.mkdirs()
        val doc = if (currentPassword.isNullOrEmpty()) {
            PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly())
        } else {
            PDDocument.load(inputFile, currentPassword, MemoryUsageSetting.setupTempFileOnly())
        }
        doc.use { pd ->
            if (newPassword.isNullOrEmpty()) {
                pd.isAllSecurityToBeRemoved = true
            } else {
                val ap = AccessPermission()
                val spp = StandardProtectionPolicy(newPassword, newPassword, ap).apply {
                    encryptionKeyLength = 128
                }
                pd.protect(spp)
            }
            pd.save(outputFile)
        }
    }

    fun rotateAndReorderPages(
        context: Context,
        inputFile: File,
        outputFile: File,
        specs: List<PageEditSpec>,
        password: String? = null
    ): Int {
        ensureInitialized(context)
        outputFile.parentFile?.mkdirs()
        val srcDoc = if (password.isNullOrEmpty()) {
            PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly())
        } else {
            PDDocument.load(inputFile, password, MemoryUsageSetting.setupTempFileOnly())
        }
        srcDoc.use { src ->
            PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { dst ->
                specs.forEach { spec ->
                    if (spec.originalPageIndex in 0 until src.numberOfPages) {
                        val imported = dst.importPage(src.getPage(spec.originalPageIndex))
                        val newRotation = ((imported.rotation + spec.rotationDeltaDegrees) % 360 + 360) % 360
                        imported.rotation = newRotation
                    }
                }
                dst.save(outputFile)
                return dst.numberOfPages
            }
        }
    }

    fun extractEmbeddedText(
        context: Context,
        pdfFile: File,
        password: String? = null
    ): String {
        ensureInitialized(context)
        return try {
            val doc = if (password.isNullOrEmpty()) {
                PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly())
            } else {
                PDDocument.load(pdfFile, password, MemoryUsageSetting.setupTempFileOnly())
            }
            doc.use {
                PDFTextStripper().getText(it).trim()
            }
        } catch (_: Throwable) {
            ""
        }
    }
}
