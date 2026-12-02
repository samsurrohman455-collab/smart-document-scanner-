package com.example.ui.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.DocumentEntity
import com.example.data.local.DocumentRepository
import com.example.data.local.FolderEntity
import com.example.data.local.ScanFilterPreset
import com.example.data.local.SettingsPreferences
import com.example.data.local.UserSettings
import com.example.engine.ImageProcessor
import com.example.engine.OcrEngine
import com.example.engine.OcrLanguage
import com.example.engine.OcrModelStatus
import com.example.engine.PageEditSpec
import com.example.engine.PdfEngine
import com.example.engine.ShareAndPrintHelper
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class OcrUiState(
    val selectedLanguage: OcrLanguage = OcrLanguage.BENGALI_AND_ENGLISH,
    val sourceLabel: String = "No source selected",
    val linkedDocumentId: Long? = null,
    val extractedText: String = "",
    val isRunning: Boolean = false,
    val progressText: String? = null,
    val modelStatus: OcrModelStatus? = null,
    val message: String? = null
)

data class PdfToolStatus(
    val isRunning: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val resultDocumentId: Long? = null
)

class DocumentsViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val db = AppDatabase.getInstance(context)
    val repo = DocumentRepository(context, db.documentDao())
    private val prefs = SettingsPreferences(context)

    val userSettings: StateFlow<UserSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val folders: StateFlow<List<FolderEntity>> = repo.allFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDocuments: StateFlow<List<DocumentEntity>> = repo.allDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentDocuments: StateFlow<List<DocumentEntity>> = repo.recentDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteDocuments: StateFlow<List<DocumentEntity>> = repo.favoriteDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchResults: StateFlow<List<DocumentEntity>> = _searchQuery
        .flatMapLatest { q ->
            if (q.isBlank()) repo.allDocuments else repo.searchDocuments(q.trim())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _ocrState = MutableStateFlow(OcrUiState())
    val ocrState: StateFlow<OcrUiState> = _ocrState.asStateFlow()

    private val _toolStatus = MutableStateFlow(PdfToolStatus())
    val toolStatus: StateFlow<PdfToolStatus> = _toolStatus.asStateFlow()

    init {
        viewModelScope.launch {
            repo.ensureDefaultFolders()
            val status = OcrEngine.ensureModelsInstalled(context)
            _ocrState.update { it.copy(modelStatus = status) }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun completeOnboarding() {
        viewModelScope.launch { prefs.setOnboardingCompleted(true) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setDefaultFilter(filter: ScanFilterPreset) {
        viewModelScope.launch { prefs.setDefaultFilter(filter) }
    }

    fun setMemorySaverMode(enabled: Boolean) {
        viewModelScope.launch { prefs.setMemorySaverMode(enabled) }
    }

    fun setCompressionQuality(quality: Int) {
        viewModelScope.launch { prefs.setCompressionQuality(quality) }
    }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repo.createFolder(name) }
    }

    fun renameFolder(folder: FolderEntity, newName: String) {
        viewModelScope.launch { repo.renameFolder(folder, newName) }
    }

    fun deleteFolder(folder: FolderEntity) {
        viewModelScope.launch { repo.deleteFolder(folder) }
    }

    fun toggleFavorite(doc: DocumentEntity) {
        viewModelScope.launch { repo.toggleFavorite(doc) }
    }

    fun renameDocument(doc: DocumentEntity, newTitle: String) {
        viewModelScope.launch { repo.renameDocument(doc, newTitle) }
    }

    fun moveDocument(doc: DocumentEntity, folderId: Long?) {
        viewModelScope.launch { repo.moveDocument(doc, folderId) }
    }

    fun deleteDocument(doc: DocumentEntity) {
        viewModelScope.launch { repo.deleteDocument(doc) }
    }

    fun markDocumentOpened(docId: Long) {
        viewModelScope.launch { repo.markOpened(docId) }
    }

    fun importPdfFromUri(uri: Uri, folderId: Long? = null, onImported: (DocumentEntity) -> Unit = {}) {
        viewModelScope.launch {
            val name = resolveDisplayName(uri) ?: "Imported_${System.currentTimeMillis()}"
            val doc = repo.importExternalPdf(uri, name, folderId)
            if (doc != null) onImported(doc)
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    // ---- PDF Tools ----

    fun clearToolStatus() {
        _toolStatus.value = PdfToolStatus()
    }

    fun mergePdfs(docs: List<DocumentEntity>, outputTitle: String) {
        if (docs.size < 2) return
        viewModelScope.launch {
            _toolStatus.value = PdfToolStatus(isRunning = true, message = "Merging ${docs.size} PDFs...")
            runCatching {
                repo.mergeDocuments(docs, outputTitle)
            }.onSuccess { merged ->
                _toolStatus.value = PdfToolStatus(
                    isRunning = false,
                    message = "Merged into '${merged.title}' (${merged.pageCount} pages)",
                    resultDocumentId = merged.id
                )
            }.onFailure { err ->
                _toolStatus.value = PdfToolStatus(error = err.message ?: "Failed to merge PDFs")
            }
        }
    }

    fun splitPdf(doc: DocumentEntity, rangesExpr: String, splitEveryPage: Boolean, password: String? = null) {
        viewModelScope.launch {
            _toolStatus.value = PdfToolStatus(isRunning = true, message = "Splitting '${doc.title}'...")
            runCatching {
                repo.splitDocument(doc, rangesExpr, splitEveryPage, password)
            }.onSuccess { created ->
                if (created.isEmpty()) {
                    _toolStatus.value = PdfToolStatus(error = "No valid pages matched the selection.")
                } else {
                    _toolStatus.value = PdfToolStatus(
                        isRunning = false,
                        message = "Created ${created.size} split PDF file(s)",
                        resultDocumentId = created.first().id
                    )
                }
            }.onFailure { err ->
                _toolStatus.value = PdfToolStatus(error = err.message ?: "Failed to split PDF")
            }
        }
    }

    fun compressPdf(doc: DocumentEntity, targetWidth: Int, jpegQuality: Int, password: String? = null) {
        viewModelScope.launch {
            _toolStatus.value = PdfToolStatus(isRunning = true, message = "Compressing '${doc.title}'...")
            runCatching {
                repo.compressDocument(doc, targetWidth, jpegQuality, password)
            }.onSuccess { compressed ->
                val savedKb = ((doc.fileSizeBytes - compressed.fileSizeBytes) / 1024L).coerceAtLeast(0L)
                _toolStatus.value = PdfToolStatus(
                    isRunning = false,
                    message = "Compressed '${compressed.title}' (saved ${savedKb} KB)",
                    resultDocumentId = compressed.id
                )
            }.onFailure { err ->
                _toolStatus.value = PdfToolStatus(error = err.message ?: "Compression failed")
            }
        }
    }

    fun updatePdfPassword(doc: DocumentEntity, currentPassword: String?, newPassword: String?) {
        viewModelScope.launch {
            _toolStatus.value = PdfToolStatus(isRunning = true, message = "Updating PDF encryption...")
            runCatching {
                repo.updatePdfPassword(doc, currentPassword, newPassword)
            }.onSuccess { updated ->
                val msg = if (updated.isPasswordProtected) {
                    "Password protection enabled on '${updated.title}'"
                } else {
                    "Password removed from '${updated.title}'"
                }
                _toolStatus.value = PdfToolStatus(isRunning = false, message = msg, resultDocumentId = updated.id)
            }.onFailure { err ->
                _toolStatus.value = PdfToolStatus(error = err.message ?: "Incorrect password or failed")
            }
        }
    }

    fun rotateAndReorderPdf(doc: DocumentEntity, specs: List<PageEditSpec>, password: String? = null) {
        viewModelScope.launch {
            _toolStatus.value = PdfToolStatus(isRunning = true, message = "Saving page changes...")
            runCatching {
                repo.rotateAndReorderDocument(doc, specs, password)
            }.onSuccess { updated ->
                _toolStatus.value = PdfToolStatus(
                    isRunning = false,
                    message = "Updated pages for '${updated.title}'",
                    resultDocumentId = updated.id
                )
            }.onFailure { err ->
                _toolStatus.value = PdfToolStatus(error = err.message ?: "Failed to update pages")
            }
        }
    }

    // ---- Offline OCR (Bengali & English) ----

    fun setOcrLanguage(lang: OcrLanguage) {
        _ocrState.update { it.copy(selectedLanguage = lang) }
    }

    fun updateOcrText(newText: String) {
        _ocrState.update { it.copy(extractedText = newText) }
    }

    fun runOcrOnImageUri(uri: Uri) {
        val lang = _ocrState.value.selectedLanguage
        viewModelScope.launch {
            _ocrState.update {
                it.copy(
                    isRunning = true,
                    sourceLabel = "Selected Image",
                    linkedDocumentId = null,
                    progressText = "Running ${lang.displayLabel} OCR offline...",
                    message = null
                )
            }
            val result = withContext(Dispatchers.Default) {
                val temp = File.createTempFile("ocr_img_", ".jpg", context.cacheDir)
                val ok = ImageProcessor.importUriToLocalFile(context, uri, temp, maxDimension = 1800)
                if (!ok) {
                    temp.delete()
                    return@withContext ""
                }
                val bmp = ImageProcessor.decodeSampledBitmap(temp, 1800)
                temp.delete()
                if (bmp == null) return@withContext ""
                val text = OcrEngine.recognizeBitmap(context, bmp, lang)
                bmp.recycle()
                text
            }
            _ocrState.update {
                it.copy(
                    isRunning = false,
                    progressText = null,
                    extractedText = result,
                    message = if (result.isBlank()) "No readable text detected. Try a clearer image or switch language." else "Text extracted offline (${result.length} chars)"
                )
            }
        }
    }

    fun runOcrOnDocument(doc: DocumentEntity, password: String? = null, preferEmbeddedText: Boolean = false) {
        val lang = _ocrState.value.selectedLanguage
        viewModelScope.launch {
            _ocrState.update {
                it.copy(
                    isRunning = true,
                    sourceLabel = doc.title,
                    linkedDocumentId = doc.id,
                    progressText = "Preparing '${doc.title}'...",
                    message = null
                )
            }
            val pdfFile = File(doc.filePath)
            val text = if (preferEmbeddedText) {
                val embedded = withContext(Dispatchers.Default) {
                    PdfEngine.extractEmbeddedText(context, pdfFile, password)
                }
                if (embedded.isNotBlank()) embedded
                else OcrEngine.recognizePdf(context, pdfFile, lang, password) { cur, tot ->
                    _ocrState.update { it.copy(progressText = "OCR Page $cur of $tot (${lang.displayLabel})...") }
                }
            } else {
                OcrEngine.recognizePdf(context, pdfFile, lang, password) { cur, tot ->
                    _ocrState.update { it.copy(progressText = "OCR Page $cur of $tot (${lang.displayLabel})...") }
                }
            }

            if (text.isNotBlank()) {
                repo.updateOcrText(doc.id, text)
            }
            _ocrState.update {
                it.copy(
                    isRunning = false,
                    progressText = null,
                    extractedText = text,
                    message = if (text.isBlank()) "No text found. Check language (Bengali / English) or password." else "Extracted & indexed offline (${text.length} chars)"
                )
            }
        }
    }

    fun copyOcrTextToClipboard() {
        val text = _ocrState.value.extractedText
        if (text.isBlank()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("CS OCR Text", text))
        _ocrState.update { it.copy(message = "Copied text to clipboard") }
    }

    fun shareOcrText() {
        val text = _ocrState.value.extractedText
        if (text.isBlank()) return
        ShareAndPrintHelper.shareText(context, text)
    }

    fun exportOcrTextFile() {
        val state = _ocrState.value
        if (state.extractedText.isBlank()) return
        viewModelScope.launch {
            val file = repo.saveOcrTextToFile(state.sourceLabel, state.extractedText)
            ShareAndPrintHelper.shareFile(context, file, "text/plain", "Export Text File")
        }
    }

    fun clearCache(onDone: (Long) -> Unit) {
        viewModelScope.launch {
            val freed = repo.clearTempCache()
            onDone(freed)
        }
    }
}
