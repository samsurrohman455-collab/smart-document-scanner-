package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.engine.PageEditSpec
import com.example.engine.PdfEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class DocumentRepository(
    private val context: Context,
    private val dao: DocumentDao
) {
    private val docsDir: File = File(context.filesDir, "documents").apply { mkdirs() }
    private val thumbsDir: File = File(context.filesDir, "thumbnails").apply { mkdirs() }
    private val ocrExportsDir: File = File(context.filesDir, "ocr").apply { mkdirs() }

    val allFolders: Flow<List<FolderEntity>> = dao.observeFolders()
    val allDocuments: Flow<List<DocumentEntity>> = dao.observeAllDocuments()
    val recentDocuments: Flow<List<DocumentEntity>> = dao.observeRecentDocuments(12)
    val favoriteDocuments: Flow<List<DocumentEntity>> = dao.observeFavoriteDocuments()

    fun observeDocumentsInFolder(folderId: Long): Flow<List<DocumentEntity>> =
        dao.observeDocumentsInFolder(folderId)

    fun searchDocuments(query: String): Flow<List<DocumentEntity>> =
        dao.searchDocuments(query)

    fun observeDocumentById(id: Long): Flow<DocumentEntity?> =
        dao.observeDocumentById(id)

    suspend fun getDocumentById(id: Long): DocumentEntity? =
        dao.getDocumentById(id)

    suspend fun ensureDefaultFolders() = withContext(Dispatchers.IO) {
        if (dao.getFolderCount() == 0) {
            dao.insertFolder(FolderEntity(name = "General", colorHex = 0xFF00D2B8))
            dao.insertFolder(FolderEntity(name = "ID & Certificates", colorHex = 0xFF38BDF8))
            dao.insertFolder(FolderEntity(name = "Receipts & Bills", colorHex = 0xFFFFB020))
        }
    }

    suspend fun createFolder(name: String, colorHex: Long = 0xFF00D2B8): Long =
        dao.insertFolder(FolderEntity(name = name.trim(), colorHex = colorHex))

    suspend fun renameFolder(folder: FolderEntity, newName: String) {
        if (newName.isNotBlank()) {
            dao.updateFolder(folder.copy(name = newName.trim()))
        }
    }

    suspend fun deleteFolder(folder: FolderEntity) {
        dao.detachDocumentsFromFolder(folder.id)
        dao.deleteFolder(folder)
    }

    suspend fun saveScannedImagesAsPdf(
        title: String,
        processedImageFiles: List<File>,
        folderId: Long?,
        jpegQuality: Int,
        password: String?
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val safeTitle = title.trim().ifEmpty { "Scan_${System.currentTimeMillis()}" }
        val stamp = System.currentTimeMillis()
        val pdfFile = File(docsDir, "CS_${stamp}.pdf")
        val thumbFile = File(thumbsDir, "thumb_${stamp}.jpg")

        val pages = PdfEngine.createPdfFromImageFiles(
            context = context,
            imageFiles = processedImageFiles,
            outputPdf = pdfFile,
            thumbnailFile = thumbFile,
            jpegQuality = jpegQuality,
            password = password
        )

        val entity = DocumentEntity(
            title = safeTitle,
            filePath = pdfFile.absolutePath,
            thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
            folderId = folderId,
            pageCount = pages,
            fileSizeBytes = pdfFile.length(),
            isPasswordProtected = !password.isNullOrEmpty(),
            createdAt = stamp,
            updatedAt = stamp,
            lastOpenedAt = stamp
        )
        val id = dao.insertDocument(entity)
        entity.copy(id = id)
    }

    suspend fun importExternalPdf(
        uri: Uri,
        displayTitle: String,
        folderId: Long? = null
    ): DocumentEntity? = withContext(Dispatchers.IO) {
        val stamp = System.currentTimeMillis()
        val pdfFile = File(docsDir, "IMP_${stamp}.pdf")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(pdfFile).use { output ->
                    input.copyTo(output)
                }
            }
            pdfFile.exists() && pdfFile.length() > 0L
        }.getOrDefault(false)
        if (!copied) return@withContext null

        val encrypted = PdfEngine.isPdfEncrypted(context, pdfFile)
        val pages = if (encrypted) 1 else PdfEngine.getPageCount(context, pdfFile).coerceAtLeast(1)
        val thumbFile = File(thumbsDir, "thumb_${stamp}.jpg")
        val hasThumb = if (!encrypted) {
            PdfEngine.generateThumbnailForPdf(context, pdfFile, thumbFile)
        } else false

        val entity = DocumentEntity(
            title = displayTitle.removeSuffix(".pdf").ifBlank { "Imported_PDF" },
            filePath = pdfFile.absolutePath,
            thumbnailPath = if (hasThumb) thumbFile.absolutePath else null,
            folderId = folderId,
            pageCount = pages,
            fileSizeBytes = pdfFile.length(),
            isPasswordProtected = encrypted,
            createdAt = stamp,
            updatedAt = stamp,
            lastOpenedAt = stamp
        )
        val id = dao.insertDocument(entity)
        entity.copy(id = id)
    }

    suspend fun mergeDocuments(docs: List<DocumentEntity>, outputTitle: String): DocumentEntity =
        withContext(Dispatchers.IO) {
            val stamp = System.currentTimeMillis()
            val outPdf = File(docsDir, "MERGED_${stamp}.pdf")
            val thumbFile = File(thumbsDir, "thumb_${stamp}.jpg")
            val pages = PdfEngine.mergePdfs(context, docs.map { File(it.filePath) }, outPdf)
            PdfEngine.generateThumbnailForPdf(context, outPdf, thumbFile)

            val entity = DocumentEntity(
                title = outputTitle.trim().ifEmpty { "Merged_Document" },
                filePath = outPdf.absolutePath,
                thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
                folderId = docs.firstOrNull()?.folderId,
                pageCount = pages,
                fileSizeBytes = outPdf.length(),
                createdAt = stamp,
                updatedAt = stamp,
                lastOpenedAt = stamp
            )
            val id = dao.insertDocument(entity)
            entity.copy(id = id)
        }

    suspend fun splitDocument(
        doc: DocumentEntity,
        pageRangesExpr: String,
        splitEveryPage: Boolean,
        password: String? = null
    ): List<DocumentEntity> = withContext(Dispatchers.IO) {
        val srcFile = File(doc.filePath)
        val total = PdfEngine.getPageCount(context, srcFile, password)
        if (total <= 0) return@withContext emptyList()

        val created = ArrayList<DocumentEntity>()
        if (splitEveryPage) {
            for (p in 0 until total) {
                val stamp = System.currentTimeMillis() + p
                val outPdf = File(docsDir, "SPLIT_${stamp}.pdf")
                val thumbFile = File(thumbsDir, "thumb_${stamp}.jpg")
                val count = PdfEngine.splitPdfByPages(context, srcFile, listOf(p), outPdf, password)
                PdfEngine.generateThumbnailForPdf(context, outPdf, thumbFile)
                val entity = DocumentEntity(
                    title = "${doc.title}_Page_${p + 1}",
                    filePath = outPdf.absolutePath,
                    thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
                    folderId = doc.folderId,
                    pageCount = count,
                    fileSizeBytes = outPdf.length(),
                    createdAt = stamp,
                    updatedAt = stamp,
                    lastOpenedAt = stamp
                )
                val id = dao.insertDocument(entity)
                created.add(entity.copy(id = id))
            }
        } else {
            val pages = PdfEngine.parsePageRanges(pageRangesExpr, total)
            if (pages.isNotEmpty()) {
                val stamp = System.currentTimeMillis()
                val outPdf = File(docsDir, "SPLIT_${stamp}.pdf")
                val thumbFile = File(thumbsDir, "thumb_${stamp}.jpg")
                val count = PdfEngine.splitPdfByPages(context, srcFile, pages, outPdf, password)
                PdfEngine.generateThumbnailForPdf(context, outPdf, thumbFile)
                val entity = DocumentEntity(
                    title = "${doc.title}_Split",
                    filePath = outPdf.absolutePath,
                    thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
                    folderId = doc.folderId,
                    pageCount = count,
                    fileSizeBytes = outPdf.length(),
                    createdAt = stamp,
                    updatedAt = stamp,
                    lastOpenedAt = stamp
                )
                val id = dao.insertDocument(entity)
                created.add(entity.copy(id = id))
            }
        }
        created
    }

    suspend fun compressDocument(
        doc: DocumentEntity,
        targetWidth: Int,
        jpegQuality: Int,
        password: String? = null
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val stamp = System.currentTimeMillis()
        val outPdf = File(docsDir, "COMP_${stamp}.pdf")
        val thumbFile = File(thumbsDir, "thumb_${stamp}.jpg")
        val count = PdfEngine.compressPdf(
            context = context,
            inputFile = File(doc.filePath),
            outputFile = outPdf,
            targetMaxWidth = targetWidth,
            jpegQuality = jpegQuality,
            password = password
        )
        PdfEngine.generateThumbnailForPdf(context, outPdf, thumbFile)

        val entity = DocumentEntity(
            title = "${doc.title}_Compressed",
            filePath = outPdf.absolutePath,
            thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
            folderId = doc.folderId,
            pageCount = count,
            fileSizeBytes = outPdf.length(),
            createdAt = stamp,
            updatedAt = stamp,
            lastOpenedAt = stamp
        )
        val id = dao.insertDocument(entity)
        entity.copy(id = id)
    }

    suspend fun updatePdfPassword(
        doc: DocumentEntity,
        currentPassword: String?,
        newPassword: String?
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val tempOut = File(docsDir, "TMP_PWD_${System.currentTimeMillis()}.pdf")
        PdfEngine.setOrRemovePassword(
            context = context,
            inputFile = File(doc.filePath),
            outputFile = tempOut,
            currentPassword = currentPassword,
            newPassword = newPassword
        )
        val origFile = File(doc.filePath)
        tempOut.copyTo(origFile, overwrite = true)
        tempOut.delete()

        val updated = doc.copy(
            isPasswordProtected = !newPassword.isNullOrEmpty(),
            fileSizeBytes = origFile.length(),
            updatedAt = System.currentTimeMillis()
        )
        dao.updateDocument(updated)
        updated
    }

    suspend fun rotateAndReorderDocument(
        doc: DocumentEntity,
        specs: List<PageEditSpec>,
        password: String? = null
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val tempOut = File(docsDir, "TMP_EDIT_${System.currentTimeMillis()}.pdf")
        val count = PdfEngine.rotateAndReorderPages(
            context = context,
            inputFile = File(doc.filePath),
            outputFile = tempOut,
            specs = specs,
            password = password
        )
        val origFile = File(doc.filePath)
        tempOut.copyTo(origFile, overwrite = true)
        tempOut.delete()

        val thumbFile = doc.thumbnailPath?.let { File(it) }
            ?: File(thumbsDir, "thumb_${System.currentTimeMillis()}.jpg")
        PdfEngine.generateThumbnailForPdf(context, origFile, thumbFile, password)

        val updated = doc.copy(
            pageCount = count,
            fileSizeBytes = origFile.length(),
            thumbnailPath = thumbFile.absolutePath,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateDocument(updated)
        updated
    }

    suspend fun saveOcrTextToFile(title: String, text: String): File = withContext(Dispatchers.IO) {
        val safeName = title.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "ocr_extract" }
        val file = File(ocrExportsDir, "${safeName}_${System.currentTimeMillis()}.txt")
        file.writeText(text)
        file
    }

    suspend fun toggleFavorite(doc: DocumentEntity) {
        dao.setFavorite(doc.id, !doc.isFavorite)
    }

    suspend fun renameDocument(doc: DocumentEntity, newTitle: String) {
        if (newTitle.isNotBlank()) {
            dao.renameDocument(doc.id, newTitle.trim())
        }
    }

    suspend fun moveDocument(doc: DocumentEntity, folderId: Long?) {
        dao.moveToFolder(doc.id, folderId)
    }

    suspend fun updateOcrText(docId: Long, text: String) {
        dao.updateOcrText(docId, text)
    }

    suspend fun markOpened(docId: Long) {
        dao.markOpened(docId)
    }

    suspend fun deleteDocument(doc: DocumentEntity) = withContext(Dispatchers.IO) {
        runCatching { File(doc.filePath).delete() }
        doc.thumbnailPath?.let { runCatching { File(it).delete() } }
        dao.deleteDocument(doc)
    }

    suspend fun clearTempCache(): Long = withContext(Dispatchers.IO) {
        var cleared = 0L
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.isFile) {
                cleared += f.length()
                f.delete()
            }
        }
        cleared
    }
}
