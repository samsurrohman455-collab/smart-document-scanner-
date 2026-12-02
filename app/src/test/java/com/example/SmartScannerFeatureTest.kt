package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DocumentRepository
import com.example.data.local.ScanFilterPreset
import com.example.engine.ImageProcessor
import com.example.engine.OcrEngine
import com.example.engine.PdfEngine
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.CsPdfScannerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartScannerFeatureTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: DocumentRepository
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = DocumentRepository(context, db.documentDao())
        tempDir = File(context.cacheDir, "test_suite_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    private fun createSyntheticDocumentBitmap(width: Int = 400, height: Int = 520): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(20, 24, 34)) // Dark desk background
        val paperPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(50f, 60f, 350f, 460f, paperPaint) // Bright paper sheet
        val textPaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 6f
        }
        canvas.drawLine(90f, 130f, 310f, 130f, textPaint)
        canvas.drawLine(90f, 180f, 280f, 180f, textPaint)
        return bmp
    }

    @Test
    fun `edge detection, perspective crop, and B&W and Color filters work offline`() {
        val src = createSyntheticDocumentBitmap()
        val corners = ImageProcessor.detectDocumentEdges(src)
        assertEquals(4, corners.size)
        // Top-left corner should lie inside the paper margin rather than frame edge (0,0)
        assertTrue(corners[0].x in 0.05f..0.3f)
        assertTrue(corners[0].y in 0.05f..0.3f)

        val warped = ImageProcessor.warpPerspective(src, corners, maxOutputDim = 600)
        assertTrue(warped.width >= 100 && warped.height >= 100)

        val bw = ImageProcessor.applyFilterAndAdjustments(
            source = warped,
            filter = ScanFilterPreset.BLACK_AND_WHITE,
            brightness = 5f,
            contrast = 1.2f
        )
        assertEquals(warped.width, bw.width)
        assertEquals(warped.height, bw.height)

        val color = ImageProcessor.applyFilterAndAdjustments(
            source = warped,
            filter = ScanFilterPreset.COLOR_ENHANCE
        )
        assertEquals(warped.width, color.width)

        src.recycle()
        warped.recycle()
        bw.recycle()
        color.recycle()
    }

    @Test
    fun `pdf creation, merge, split, and password protection work offline`() {
        val img1 = File(tempDir, "page1.jpg")
        val img2 = File(tempDir, "page2.jpg")
        listOf(img1, img2).forEach { file ->
            val bmp = createSyntheticDocumentBitmap()
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()
        }

        val pdf1 = File(tempDir, "doc1.pdf")
        val pdf2 = File(tempDir, "doc2.pdf")
        val pages1 = PdfEngine.createPdfFromImageFiles(context, listOf(img1), pdf1, null, jpegQuality = 80)
        val pages2 = PdfEngine.createPdfFromImageFiles(context, listOf(img2), pdf2, null, jpegQuality = 80)
        assertEquals(1, pages1)
        assertEquals(1, pages2)
        assertTrue(pdf1.exists() && pdf1.length() > 0L)

        // Merge
        val merged = File(tempDir, "merged.pdf")
        val mergedPages = PdfEngine.mergePdfs(context, listOf(pdf1, pdf2), merged)
        assertEquals(2, mergedPages)

        // Split page 2 only
        val splitOut = File(tempDir, "split_p2.pdf")
        val splitPages = PdfEngine.splitPdfByPages(context, merged, listOf(1), splitOut)
        assertEquals(1, splitPages)

        // Password protect & verify
        val locked = File(tempDir, "locked.pdf")
        PdfEngine.setOrRemovePassword(context, merged, locked, currentPassword = null, newPassword = "secret123")
        assertTrue(PdfEngine.isPdfEncrypted(context, locked))
        assertTrue(PdfEngine.verifyPassword(context, locked, "secret123"))
        assertFalse(PdfEngine.verifyPassword(context, locked, "wrongpass"))
        assertEquals(2, PdfEngine.getPageCount(context, locked, "secret123"))

        // Remove password
        val unlocked = File(tempDir, "unlocked.pdf")
        PdfEngine.setOrRemovePassword(context, locked, unlocked, currentPassword = "secret123", newPassword = null)
        assertFalse(PdfEngine.isPdfEncrypted(context, unlocked))
    }

    @Test
    fun `offline Bengali and English OCR models are bundled in assets`() = runBlocking {
        val status = OcrEngine.ensureModelsInstalled(context)
        assertTrue("English tessdata model must be ready", status.engReady)
        assertTrue("Bengali tessdata model must be ready", status.benReady)
        assertTrue(status.engSizeKb > 1000)
        assertTrue(status.benSizeKb > 500)
    }

    @Test
    fun `local storage, folders, favorites, recent scans, and search work via Room`() = runBlocking {
        repo.ensureDefaultFolders()
        val folders = repo.allFolders.first()
        assertTrue(folders.isNotEmpty())

        val img = File(tempDir, "scan.jpg")
        val bmp = createSyntheticDocumentBitmap()
        FileOutputStream(img).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()

        val saved = repo.saveScannedImagesAsPdf(
            title = "NID Card Copy",
            processedImageFiles = listOf(img),
            folderId = folders.first().id,
            jpegQuality = 80,
            password = null
        )
        repo.updateOcrText(saved.id, "বাংলাদেশ জাতীয় পরিচয়পত্র Dhaka")
        repo.toggleFavorite(saved)

        val favorites = repo.favoriteDocuments.first()
        assertEquals(1, favorites.size)
        assertEquals("NID Card Copy", favorites.first().title)

        val recent = repo.recentDocuments.first()
        assertEquals(1, recent.size)

        // Search by title and by Bengali OCR keyword
        val byTitle = repo.searchDocuments("NID").first()
        val byBengaliOcr = repo.searchDocuments("পরিচয়পত্র").first()
        assertEquals(1, byTitle.size)
        assertEquals(1, byBengaliOcr.size)

        repo.deleteDocument(favorites.first())
        assertTrue(repo.allDocuments.first().isEmpty())
    }

    @Test
    fun `welcome screen renders Smart Document Scanner and triggers callback`() {
        var started = false
        composeRule.setContent {
            CsPdfScannerTheme(themeMode = AppThemeMode.DARK_NAVY) {
                WelcomeScreen(onGetStarted = { started = true })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Smart Document Scanner").assertIsDisplayed()
        composeRule.onNodeWithTag("get_started_button").performClick()
        composeRule.waitForIdle()
        assertTrue(started)
    }
}
