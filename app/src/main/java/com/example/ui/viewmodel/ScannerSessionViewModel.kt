package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.DocumentEntity
import com.example.data.local.DocumentRepository
import com.example.data.local.ScanFilterPreset
import com.example.data.local.SettingsPreferences
import com.example.engine.ImageProcessor
import com.example.engine.NormalizedPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ScanPageDraft(
    val id: String,
    val rawFilePath: String,
    val croppedFilePath: String? = null,
    val corners: List<NormalizedPoint> = ImageProcessor.defaultCorners(),
    val filter: ScanFilterPreset = ScanFilterPreset.COLOR_ENHANCE,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val autoDetected: Boolean = false
)

data class ScannerSessionState(
    val pages: List<ScanPageDraft> = emptyList(),
    val selectedPageIndex: Int = 0,
    val applyFilterToAllPages: Boolean = true,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val currentPage: ScanPageDraft? get() = pages.getOrNull(selectedPageIndex)
}

class ScannerSessionViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val db = AppDatabase.getInstance(context)
    private val repo = DocumentRepository(context, db.documentDao())
    private val prefs = SettingsPreferences(context)
    private val workspaceDir = File(context.cacheDir, "scan_workspace").apply { mkdirs() }

    private val _state = MutableStateFlow(ScannerSessionState())
    val state: StateFlow<ScannerSessionState> = _state.asStateFlow()

    fun startNewSession() {
        workspaceDir.listFiles()?.forEach { it.delete() }
        _state.value = ScannerSessionState()
    }

    fun addCapturedFile(file: File, onReady: () -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null) }
            val settings = prefs.settingsFlow.first()
            val maxDim = if (settings.memorySaverMode) 1600 else 2200
            val page = withContext(Dispatchers.Default) {
                val dest = File(workspaceDir, "raw_${System.currentTimeMillis()}.jpg")
                file.copyTo(dest, overwrite = true)
                val bmp = ImageProcessor.decodeSampledBitmap(dest, maxDim)
                val corners = if (bmp != null) {
                    val detected = ImageProcessor.detectDocumentEdges(bmp)
                    bmp.recycle()
                    detected
                } else {
                    ImageProcessor.defaultCorners()
                }
                ScanPageDraft(
                    id = "pg_${System.nanoTime()}",
                    rawFilePath = dest.absolutePath,
                    corners = corners,
                    filter = settings.defaultFilter,
                    autoDetected = true
                )
            }
            _state.update { s ->
                val updated = s.pages + page
                s.copy(
                    pages = updated,
                    selectedPageIndex = updated.lastIndex,
                    isProcessing = false
                )
            }
            onReady()
        }
    }

    fun importGalleryUris(uris: List<Uri>, clearExisting: Boolean, onDone: () -> Unit) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            if (clearExisting) startNewSession()
            _state.update { it.copy(isProcessing = true, statusMessage = "Detecting document edges...", errorMessage = null) }
            val settings = prefs.settingsFlow.first()
            val maxDim = if (settings.memorySaverMode) 1600 else 2200

            val added = withContext(Dispatchers.Default) {
                uris.mapIndexedNotNull { idx, uri ->
                    val dest = File(workspaceDir, "imp_${System.currentTimeMillis()}_$idx.jpg")
                    val ok = ImageProcessor.importUriToLocalFile(context, uri, dest, maxDim)
                    if (!ok) return@mapIndexedNotNull null
                    val bmp = ImageProcessor.decodeSampledBitmap(dest, 1000)
                    val corners = if (bmp != null) {
                        val c = ImageProcessor.detectDocumentEdges(bmp)
                        bmp.recycle()
                        c
                    } else ImageProcessor.defaultCorners()
                    ScanPageDraft(
                        id = "pg_${System.nanoTime()}_$idx",
                        rawFilePath = dest.absolutePath,
                        corners = corners,
                        filter = settings.defaultFilter,
                        autoDetected = true
                    )
                }
            }

            _state.update { s ->
                val list = s.pages + added
                s.copy(
                    pages = list,
                    selectedPageIndex = if (list.isNotEmpty()) 0 else 0,
                    isProcessing = false,
                    statusMessage = null
                )
            }
            if (added.isNotEmpty()) onDone()
        }
    }

    fun selectPage(index: Int) {
        _state.update { s ->
            if (index in s.pages.indices) s.copy(selectedPageIndex = index) else s
        }
    }

    fun updateCurrentCorners(corners: List<NormalizedPoint>) {
        _state.update { s ->
            val idx = s.selectedPageIndex
            if (idx !in s.pages.indices) return@update s
            val updated = s.pages.toMutableList()
            updated[idx] = updated[idx].copy(corners = corners)
            s.copy(pages = updated)
        }
    }

    fun runAutoDetectForCurrent() {
        val current = _state.value.currentPage ?: return
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true) }
            val detected = withContext(Dispatchers.Default) {
                val bmp = ImageProcessor.decodeSampledBitmap(File(current.rawFilePath), 1000)
                if (bmp != null) {
                    val pts = ImageProcessor.detectDocumentEdges(bmp)
                    bmp.recycle()
                    pts
                } else {
                    ImageProcessor.defaultCorners()
                }
            }
            updateCurrentCorners(detected)
            _state.update { it.copy(isProcessing = false) }
        }
    }

    fun setFullPageCrop() {
        updateCurrentCorners(ImageProcessor.fullCorners())
    }

    fun rotateCurrentRawPage90() {
        val current = _state.value.currentPage ?: return
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true) }
            withContext(Dispatchers.Default) {
                ImageProcessor.rotateBitmapFile90(File(current.rawFilePath))
            }
            val newCorners = withContext(Dispatchers.Default) {
                val bmp = ImageProcessor.decodeSampledBitmap(File(current.rawFilePath), 1000)
                if (bmp != null) {
                    val pts = ImageProcessor.detectDocumentEdges(bmp)
                    bmp.recycle()
                    pts
                } else ImageProcessor.defaultCorners()
            }
            updateCurrentCorners(newCorners)
            _state.update { it.copy(isProcessing = false) }
        }
    }

    fun removePage(index: Int) {
        _state.update { s ->
            if (index !in s.pages.indices) return@update s
            val updated = s.pages.toMutableList().apply { removeAt(index) }
            val nextIdx = if (updated.isEmpty()) 0 else index.coerceAtMost(updated.lastIndex)
            s.copy(pages = updated, selectedPageIndex = nextIdx)
        }
    }

    /**
     * Applies Perspective Correction (Crop) on all pages before entering Filter Settings.
     */
    fun applyPerspectiveCropAll(onComplete: () -> Unit) {
        val pages = _state.value.pages
        if (pages.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, statusMessage = "Applying perspective correction...") }
            val settings = prefs.settingsFlow.first()
            val maxDim = if (settings.memorySaverMode) 1600 else 2100

            val processed = withContext(Dispatchers.Default) {
                pages.mapIndexed { idx, page ->
                    val rawFile = File(page.rawFilePath)
                    val srcBmp = ImageProcessor.decodeSampledBitmap(rawFile, maxDim)
                    if (srcBmp != null) {
                        val warped = ImageProcessor.warpPerspective(srcBmp, page.corners, maxDim)
                        srcBmp.recycle()
                        val cropFile = File(workspaceDir, "crop_${idx}_${System.currentTimeMillis()}.jpg")
                        FileOutputStream(cropFile).use { out ->
                            warped.compress(Bitmap.CompressFormat.JPEG, 92, out)
                        }
                        warped.recycle()
                        page.copy(croppedFilePath = cropFile.absolutePath)
                    } else {
                        page
                    }
                }
            }
            _state.update {
                it.copy(
                    pages = processed,
                    isProcessing = false,
                    statusMessage = null
                )
            }
            onComplete()
        }
    }

    fun updateFilterSettings(
        filter: ScanFilterPreset? = null,
        brightness: Float? = null,
        contrast: Float? = null
    ) {
        _state.update { s ->
            val applyAll = s.applyFilterToAllPages
            val updated = s.pages.mapIndexed { index, page ->
                if (applyAll || index == s.selectedPageIndex) {
                    page.copy(
                        filter = filter ?: page.filter,
                        brightness = brightness ?: page.brightness,
                        contrast = contrast ?: page.contrast
                    )
                } else {
                    page
                }
            }
            s.copy(pages = updated)
        }
    }

    fun toggleApplyFilterToAll(enabled: Boolean) {
        _state.update { it.copy(applyFilterToAllPages = enabled) }
    }

    suspend fun renderFilteredPreviewBitmap(page: ScanPageDraft): Bitmap? = withContext(Dispatchers.Default) {
        val path = page.croppedFilePath ?: page.rawFilePath
        val base = ImageProcessor.decodeSampledBitmap(File(path), 1100) ?: return@withContext null
        val filtered = ImageProcessor.applyFilterAndAdjustments(
            source = base,
            filter = page.filter,
            brightness = page.brightness,
            contrast = page.contrast
        )
        if (filtered !== base) base.recycle()
        filtered
    }

    fun saveSessionAsPdf(
        title: String,
        folderId: Long?,
        password: String?,
        onSaved: (DocumentEntity) -> Unit
    ) {
        val pages = _state.value.pages
        if (pages.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, statusMessage = "Building offline PDF...") }
            try {
                val settings = prefs.settingsFlow.first()
                val maxDim = if (settings.memorySaverMode) 1600 else 2000

                val finalFiles = withContext(Dispatchers.Default) {
                    pages.mapIndexedNotNull { idx, page ->
                        val srcPath = page.croppedFilePath ?: page.rawFilePath
                        val base = ImageProcessor.decodeSampledBitmap(File(srcPath), maxDim) ?: return@mapIndexedNotNull null
                        val enhanced = ImageProcessor.applyFilterAndAdjustments(
                            source = base,
                            filter = page.filter,
                            brightness = page.brightness,
                            contrast = page.contrast
                        )
                        if (enhanced !== base) base.recycle()
                        val outFile = File(workspaceDir, "final_${idx}_${System.currentTimeMillis()}.jpg")
                        FileOutputStream(outFile).use { out ->
                            enhanced.compress(Bitmap.CompressFormat.JPEG, 90, out)
                        }
                        enhanced.recycle()
                        outFile
                    }
                }

                val savedDoc = repo.saveScannedImagesAsPdf(
                    title = title,
                    processedImageFiles = finalFiles,
                    folderId = folderId,
                    jpegQuality = settings.defaultCompressionQuality,
                    password = password?.takeIf { it.isNotEmpty() }
                )
                startNewSession()
                onSaved(savedDoc)
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = null,
                        errorMessage = t.message ?: "Failed to create PDF"
                    )
                }
            }
        }
    }
}
