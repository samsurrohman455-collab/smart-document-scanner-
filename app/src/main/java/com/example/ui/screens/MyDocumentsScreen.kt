package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DocumentEntity
import com.example.data.local.FolderEntity
import com.example.engine.ShareAndPrintHelper
import com.example.ui.components.CsBottomBar
import com.example.ui.components.DocumentListCard
import com.example.ui.components.EmptyDocumentsCard
import com.example.ui.components.MainNavTab
import com.example.ui.components.MoveToFolderDialog
import com.example.ui.components.TextPromptDialog
import com.example.ui.viewmodel.DocumentsViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyDocumentsScreen(
    initialTab: String,
    initialFolderId: Long?,
    docsViewModel: DocumentsViewModel,
    onBack: () -> Unit,
    onNavigateTab: (MainNavTab) -> Unit,
    onOpenCamera: () -> Unit,
    onOpenPreview: (Long) -> Unit,
    onOpenOcr: (Long) -> Unit
) {
    val context = LocalContext.current
    val allDocs by docsViewModel.allDocuments.collectAsStateWithLifecycle()
    val recentDocs by docsViewModel.recentDocuments.collectAsStateWithLifecycle()
    val favDocs by docsViewModel.favoriteDocuments.collectAsStateWithLifecycle()
    val folders by docsViewModel.folders.collectAsStateWithLifecycle()
    val searchQuery by docsViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by docsViewModel.searchResults.collectAsStateWithLifecycle()

    val tabs = listOf("All", "Recent", "Favourites", "Folders")
    var selectedTab by remember(initialTab) {
        mutableIntStateOf(
            when (initialTab.uppercase()) {
                "RECENT" -> 1
                "FAVORITES", "FAVOURITES" -> 2
                "FOLDERS" -> 3
                else -> 0
            }
        )
    }
    var selectedFolderId by remember(initialFolderId) { mutableStateOf(initialFolderId) }
    val selectedFolder = remember(selectedFolderId, folders) {
        folders.firstOrNull { it.id == selectedFolderId }
    }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameFolderTarget by remember { mutableStateOf<FolderEntity?>(null) }
    var docForSheet by remember { mutableStateOf<DocumentEntity?>(null) }
    var renameDocTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var moveDocTarget by remember { mutableStateOf<DocumentEntity?>(null) }

    val folderMap = remember(folders) { folders.associateBy { it.id } }

    val importPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            docsViewModel.importPdfFromUri(uri, selectedFolder?.id) { imported ->
                onOpenPreview(imported.id)
            }
        }
    }

    BackHandler {
        if (selectedFolderId != null) selectedFolderId = null else onBack()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = selectedFolder?.name ?: "My Documents",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectedFolderId != null) selectedFolderId = null else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { importPdfLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.testTag("docs_import_pdf_btn")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = "Import PDF")
                    }
                    IconButton(
                        onClick = { showCreateFolderDialog = true },
                        modifier = Modifier.testTag("docs_new_folder_btn")
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = "Create Folder")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            CsBottomBar(currentTab = MainNavTab.DOCUMENTS, onSelectTab = onNavigateTab)
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenCamera,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Scan New Document")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { docsViewModel.setSearchQuery(it) },
                placeholder = { Text("Search documents or OCR text...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { docsViewModel.setSearchQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (selectedFolder == null && searchQuery.isBlank()) {
                TabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title, maxLines = 1) }
                        )
                    }
                }
            }

            val displayedDocs = remember(
                searchQuery, searchResults, selectedTab, selectedFolder,
                allDocs, recentDocs, favDocs
            ) {
                when {
                    searchQuery.isNotBlank() -> searchResults
                    selectedFolderId != null -> allDocs.filter { it.folderId == selectedFolderId }
                    selectedTab == 1 -> recentDocs
                    selectedTab == 2 -> favDocs
                    else -> allDocs
                }
            }

            if (selectedTab == 3 && selectedFolder == null && searchQuery.isBlank()) {
                // Folder Manager View
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(folders, key = { it.id }) { folder ->
                        val count = allDocs.count { it.folderId == folder.id }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { selectedFolderId = folder.id }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = Color(folder.colorHex),
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(folder.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "$count document(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { renameFolderTarget = folder }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Rename Folder")
                                }
                                IconButton(onClick = { docsViewModel.deleteFolder(folder) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Folder")
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (displayedDocs.isEmpty()) {
                        item {
                            EmptyDocumentsCard(
                                title = if (selectedTab == 2) "No Favourite Documents" else "No Documents Here",
                                subtitle = "Scan a document or import a PDF from your device.",
                                actionLabel = "Scan Now",
                                onAction = onOpenCamera
                            )
                        }
                    } else {
                        items(displayedDocs, key = { it.id }) { doc ->
                            DocumentListCard(
                                doc = doc,
                                folderName = doc.folderId?.let { folderMap[it]?.name },
                                onClick = {
                                    docsViewModel.markDocumentOpened(doc.id)
                                    onOpenPreview(doc.id)
                                },
                                onToggleFavorite = { docsViewModel.toggleFavorite(doc) },
                                onMoreClick = { docForSheet = doc }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(64.dp)) }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        TextPromptDialog(
            title = "Create Folder",
            initialValue = "",
            label = "Folder Name",
            confirmText = "Create",
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name ->
                docsViewModel.createFolder(name)
                showCreateFolderDialog = false
            }
        )
    }

    renameFolderTarget?.let { folder ->
        TextPromptDialog(
            title = "Rename Folder",
            initialValue = folder.name,
            label = "Folder Name",
            onDismiss = { renameFolderTarget = null },
            onConfirm = { name ->
                docsViewModel.renameFolder(folder, name)
                renameFolderTarget = null
            }
        )
    }

    docForSheet?.let { doc ->
        ModalBottomSheet(onDismissRequest = { docForSheet = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(doc.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                SheetActionRow(Icons.Filled.PictureAsPdf, "Open PDF Preview") {
                    docForSheet = null
                    onOpenPreview(doc.id)
                }
                SheetActionRow(Icons.AutoMirrored.Filled.TextSnippet, "Extract Text (OCR)") {
                    docForSheet = null
                    onOpenOcr(doc.id)
                }
                SheetActionRow(Icons.Filled.Share, "Share PDF") {
                    docForSheet = null
                    ShareAndPrintHelper.shareFile(context, File(doc.filePath), "application/pdf", "Share PDF")
                }
                SheetActionRow(Icons.Filled.Edit, "Rename") {
                    docForSheet = null
                    renameDocTarget = doc
                }
                SheetActionRow(Icons.AutoMirrored.Filled.DriveFileMove, "Move to Folder") {
                    docForSheet = null
                    moveDocTarget = doc
                }
                SheetActionRow(Icons.Filled.Delete, "Delete File", isDestructive = true) {
                    docForSheet = null
                    docsViewModel.deleteDocument(doc)
                }
            }
        }
    }

    renameDocTarget?.let { doc ->
        TextPromptDialog(
            title = "Rename Document",
            initialValue = doc.title,
            label = "File Name",
            onDismiss = { renameDocTarget = null },
            onConfirm = { name ->
                docsViewModel.renameDocument(doc, name)
                renameDocTarget = null
            }
        )
    }

    moveDocTarget?.let { doc ->
        MoveToFolderDialog(
            folders = folders,
            currentFolderId = doc.folderId,
            onDismiss = { moveDocTarget = null },
            onSelectFolder = { folderId ->
                docsViewModel.moveDocument(doc, folderId)
                moveDocTarget = null
            }
        )
    }
}
