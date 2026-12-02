package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class OcrLanguage(val tessCode: String, val displayLabel: String) {
    ENGLISH("eng", "English"),
    BENGALI("ben", "বাংলা (Bengali)"),
    BENGALI_AND_ENGLISH("ben+eng", "বাংলা + English")
}

data class OcrModelStatus(
    val engReady: Boolean,
    val benReady: Boolean,
    val engSizeKb: Long,
    val benSizeKb: Long
)

object OcrEngine {
    private val mutex = Mutex()

    private fun getTessRootDir(context: Context): File =
        File(context.filesDir, "ocr").apply { mkdirs() }

    private fun getTessDataDir(context: Context): File =
        File(getTessRootDir(context), "tessdata").apply { mkdirs() }

    /**
     * Copies bundled ben.traineddata and eng.traineddata from APK assets to internal app storage
     * completely offline on first run.
     */
    suspend fun ensureModelsInstalled(context: Context): OcrModelStatus = withContext(Dispatchers.IO) {
        val tessDir = getTessDataDir(context)
        listOf("eng.traineddata", "ben.traineddata").forEach { filename ->
            val target = File(tessDir, filename)
            if (!target.exists() || target.length() == 0L) {
                context.assets.open("tessdata/$filename").use { input ->
                    FileOutputStream(target).use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
        val engFile = File(tessDir, "eng.traineddata")
        val benFile = File(tessDir, "ben.traineddata")
        OcrModelStatus(
            engReady = engFile.exists() && engFile.length() > 0L,
            benReady = benFile.exists() && benFile.length() > 0L,
            engSizeKb = engFile.length() / 1024L,
            benSizeKb = benFile.length() / 1024L
        )
    }

    suspend fun recognizeBitmap(
        context: Context,
        bitmap: Bitmap,
        language: OcrLanguage
    ): String = mutex.withLock {
        ensureModelsInstalled(context)
        withContext(Dispatchers.Default) {
            val dataPath = getTessRootDir(context).absolutePath
            val api = TessBaseAPI()
            try {
                val ok = api.init(dataPath, language.tessCode)
                if (!ok) {
                    return@withContext ""
                }
                api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
                api.setImage(bitmap)
                (api.utF8Text ?: "").trim()
            } finally {
                runCatching { api.recycle() }
            }
        }
    }

    suspend fun recognizePdf(
        context: Context,
        pdfFile: File,
        language: OcrLanguage,
        password: String? = null,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): String = mutex.withLock {
        ensureModelsInstalled(context)
        val total = PdfEngine.getPageCount(context, pdfFile, password)
        if (total <= 0) return@withLock ""

        withContext(Dispatchers.Default) {
            val dataPath = getTessRootDir(context).absolutePath
            val api = TessBaseAPI()
            val sb = StringBuilder()
            try {
                val ok = api.init(dataPath, language.tessCode)
                if (!ok) return@withContext ""
                api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO

                for (pageIndex in 0 until total) {
                    onPageProgress(pageIndex + 1, total)
                    // 1400px maxWidth keeps memory low on 4GB RAM devices while preserving crisp Bengali glyphs
                    val pageBmp = PdfEngine.renderPdfPage(
                        context = context,
                        pdfFile = pdfFile,
                        pageIndex = pageIndex,
                        maxWidth = 1400,
                        password = password
                    ) ?: continue

                    api.setImage(pageBmp)
                    val pageText = (api.utF8Text ?: "").trim()
                    pageBmp.recycle()

                    if (pageText.isNotEmpty()) {
                        if (total > 1) {
                            sb.append("--- Page ").append(pageIndex + 1).append(" ---\n")
                        }
                        sb.append(pageText).append("\n\n")
                    }
                }
                sb.toString().trim()
            } finally {
                runCatching { api.recycle() }
            }
        }
    }
}
