package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DocumentEntity
import com.example.engine.ShareAndPrintHelper
import com.example.ui.components.CsBottomBar
import com.example.ui.components.CsBrandLogo
import com.example.ui.components.DocumentListCard
import com.example.ui.components.EmptyDocumentsCard
import com.example.ui.components.MainNavTab
import com.example.ui.components.MoveToFolderDialog
import com.example.ui.components.TextPromptDialog
import com.example.ui.components.formatFileSize
import com.example.ui.viewmodel.DocumentsViewModel
import com.example.ui.viewmodel.ScannerSessionViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    docsViewModel: DocumentsViewModel,
    scannerViewModel: ScannerSessionViewModel,
    onOpenCamera: () -> Unit,
    onOpenCropEdit: () -> Unit,
    onOpenDocuments: (initialTab: String) -> Unit,
    onOpenPdfTools: () -> Unit,
    onOpenOcr: (docId: Long?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPdfPreview: (Long) -> Unit
) {
    val context = LocalContext.current
    val recentDocs by docsViewModel.recentDocuments.collectAsStateWithLifecycle()
    val allDocs by docsViewModel.allDocuments.collectAsStateWithLifecycle()
    val folders by docsViewModel.folders.collectAsStateWithLifecycle()
    val searchQuery by docsViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by docsViewModel.searchResults.collectAsStateWithLifecycle()

    var selectedDocForSheet by remember { mutableStateOf<DocumentEntity?>(null) }
    var renameDocTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var moveDocTarget by remember { mutableStateOf<DocumentEntity?>(null) }

    val folderMap = remember(folders) { folders.associateBy { it.id } }

    // Zero-permission Photo Picker for importing images directly to scan session
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scannerViewModel.importGalleryUris(uris, clearExisting = true) {
                onOpenCropEdit()
            }
        }
    }

    // Zero-permission SAF PDF Picker
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            docsViewModel.importPdfFromUri(uri) { imported ->
                onOpenPdfPreview(imported.id)
            }
        }
    }

    val totalBytes = remember(allDocs) { allDocs.sumOf { it.fileSizeBytes } }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            CsBottomBar(
                currentTab = MainNavTab.HOME,
                onSelectTab = { tab ->
                    when (tab) {
                        MainNavTab.HOME -> Unit
                        MainNavTab.DOCUMENTS -> onOpenDocuments("ALL")
                        MainNavTab.TOOLS -> onOpenPdfTools()
                        MainNavTab.OCR -> onOpenOcr(null)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    scannerViewModel.startNewSession()
                    onOpenCamera()
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_scan")
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = "Scan Document")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Branded Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CsBrandLogo(size = 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Smart Document Scanner",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "100% Offline Local Vault",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_button")
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            }

            // Live Offline Search Bar (matches title & indexed OCR text)
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { docsViewModel.setSearchQuery(it) },
                    placeholder = { Text("Search PDFs or extracted OCR text...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { docsViewModel.setSearchQuery("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_search_input")
                )
            }

            if (searchQuery.isBlank()) {
                // Hero Quick Scan Action Card
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surface,
                                        MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Column {
                            Text(
                                text = "Smart Document Scanner",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Auto edge detection, perspective fix, B&W / Color filters & instant PDF.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        scannerViewModel.startNewSession()
                                        onOpenCamera()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("hero_scan_camera_btn"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Camera Scan", fontWeight = FontWeight.SemiBold)
                                }

                                OutlinedButton(
                                    onClick = {
                                        imagePickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("hero_import_images_btn"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("From Photos")
                                }
                            }
                        }
                    }
                }

                // Quick Access 2x2 Grid
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickActionTile(
                                icon = Icons.Filled.Build,
                                title = "PDF Tools",
                                subtitle = "Merge, Split, Lock",
                                accent = Color(0xFF00D2B8),
                                onClick = onOpenPdfTools,
                                modifier = Modifier.weight(1f).testTag("tile_pdf_tools")
                            )
                            QuickActionTile(
                                icon = Icons.AutoMirrored.Filled.TextSnippet,
                                title = "Offline OCR",
                                subtitle = "বাংলা & English",
                                accent = Color(0xFF38BDF8),
                                onClick = { onOpenOcr(null) },
                                modifier = Modifier.weight(1f).testTag("tile_ocr")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickActionTile(
                                icon = Icons.Filled.FolderOpen,
                                title = "My Documents",
                                subtitle = "${allDocs.size} PDFs • ${folders.size} Folders",
                                accent = Color(0xFFFFB020),
                                onClick = { onOpenDocuments("ALL") },
                                modifier = Modifier.weight(1f).testTag("tile_my_docs")
                            )
                            QuickActionTile(
                                icon = Icons.Filled.PictureAsPdf,
                                title = "Import PDF",
                                subtitle = "Open device PDF",
                                accent = Color(0xFFA78BFA),
                                onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                modifier = Modifier.weight(1f).testTag("tile_import_pdf")
                            )
                        }
                    }
                }

                // Local Vault Stats Strip
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Local Device Storage", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${allDocs.size} Documents • ${formatFileSize(totalBytes)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            TextButton(onClick = { onOpenDocuments("FAVORITES") }) {
                                Text("Favourites")
                            }
                        }
                    }
                }

                // Recent Scans Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Scans",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (allDocs.isNotEmpty()) {
                            TextButton(onClick = { onOpenDocuments("RECENT") }) {
                                Text("See All")
                            }
                        }
                    }
                }

                if (recentDocs.isEmpty()) {
                    item {
                        EmptyDocumentsCard(
                            title = "No Scanned PDFs Yet",
                            subtitle = "Tap Camera Scan or From Photos to create your first offline PDF document.",
                            actionLabel = "Scan First Document",
                            onAction = {
                                scannerViewModel.startNewSession()
                                onOpenCamera()
                            }
                        )
                    }
                } else {
                    items(recentDocs, key = { it.id }) { doc ->
                        DocumentListCard(
                            doc = doc,
                            folderName = doc.folderId?.let { folderMap[it]?.name },
                            onClick = {
                                docsViewModel.markDocumentOpened(doc.id)
                                onOpenPdfPreview(doc.id)
                            },
                            onToggleFavorite = { docsViewModel.toggleFavorite(doc) },
                            onMoreClick = { selectedDocForSheet = doc }
                        )
                    }
                }
            } else {
                // Search Results Mode
                item {
                    Text(
                        text = "Search Results (${searchResults.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (searchResults.isEmpty()) {
                    item {
                        EmptyDocumentsCard(
                            title = "No matching documents",
                            subtitle = "Try another filename or OCR keyword."
                        )
                    }
                } else {
                    items(searchResults, key = { it.id }) { doc ->
                        DocumentListCard(
                            doc = doc,
                            folderName = doc.folderId?.let { folderMap[it]?.name },
                            onClick = {
                                docsViewModel.markDocumentOpened(doc.id)
                                onOpenPdfPreview(doc.id)
                            },
                            onToggleFavorite = { docsViewModel.toggleFavorite(doc) },
                            onMoreClick = { selectedDocForSheet = doc }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(64.dp)) }
        }
    }

    // Document Action Bottom Sheet
    selectedDocForSheet?.let { doc ->
        ModalBottomSheet(onDismissRequest = { selectedDocForSheet = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(doc.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                SheetActionRow(Icons.Filled.PictureAsPdf, "Open PDF Preview") {
                    selectedDocForSheet = null
                    onOpenPdfPreview(doc.id)
                }
                SheetActionRow(Icons.AutoMirrored.Filled.TextSnippet, "Extract Text (Bengali / English OCR)") {
                    selectedDocForSheet = null
                    onOpenOcr(doc.id)
                }
                SheetActionRow(Icons.Filled.Share, "Share PDF") {
                    selectedDocForSheet = null
                    ShareAndPrintHelper.shareFile(context, File(doc.filePath), "application/pdf", "Share PDF")
                }
                SheetActionRow(Icons.Filled.Edit, "Rename") {
                    selectedDocForSheet = null
                    renameDocTarget = doc
                }
                SheetActionRow(Icons.AutoMirrored.Filled.DriveFileMove, "Move to Folder") {
                    selectedDocForSheet = null
                    moveDocTarget = doc
                }
                SheetActionRow(Icons.Filled.Delete, "Delete Document", isDestructive = true) {
                    selectedDocForSheet = null
                    docsViewModel.deleteDocument(doc)
                }
            }
        }
    }

    renameDocTarget?.let { doc ->
        TextPromptDialog(
            title = "Rename Document",
            initialValue = doc.title,
            label = "Document Name",
            onDismiss = { renameDocTarget = null },
            onConfirm = { newName ->
                docsViewModel.renameDocument(doc, newName)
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

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SheetActionRow(
    icon: ImageVector,
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}
