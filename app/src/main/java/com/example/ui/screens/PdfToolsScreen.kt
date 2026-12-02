package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DocumentEntity
import com.example.engine.PageEditSpec
import com.example.engine.PdfEngine
import com.example.ui.components.CsBottomBar
import com.example.ui.components.MainNavTab
import com.example.ui.components.formatFileSize
import com.example.ui.theme.TurquoisePrimary
import com.example.ui.viewmodel.DocumentsViewModel
import com.example.ui.viewmodel.ScannerSessionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class ActivePdfTool(val title: String, val subtitle: String, val icon: ImageVector) {
    IMAGE_TO_PDF("Image(s) to PDF", "Convert 1 or multiple photos to PDF", Icons.Filled.PhotoLibrary),
    MERGE("Merge PDFs", "Combine 2 or more PDFs into one file", Icons.AutoMirrored.Filled.MergeType),
    SPLIT("Split PDF", "Extract page ranges or split every page", Icons.AutoMirrored.Filled.CallSplit),
    COMPRESS("Compress PDF", "Reduce PDF file size offline", Icons.Filled.Compress),
    PASSWORD("Password Lock / Unlock", "Encrypt or remove PDF password", Icons.Filled.Lock),
    ROTATE_REORDER("Rotate & Reorder Pages", "Rotate 90° and change page order", Icons.Filled.SwapVert)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToolsScreen(
    preselectedDocId: Long?,
    docsViewModel: DocumentsViewModel,
    scannerViewModel: ScannerSessionViewModel,
    onBack: () -> Unit,
    onNavigateTab: (MainNavTab) -> Unit,
    onOpenCropEdit: () -> Unit,
    onOpenPreview: (Long) -> Unit
) {
    val docs by docsViewModel.allDocuments.collectAsStateWithLifecycle()
    val toolStatus by docsViewModel.toolStatus.collectAsStateWithLifecycle()

    var activeTool by remember {
        mutableStateOf(if (preselectedDocId != null) ActivePdfTool.ROTATE_REORDER else null)
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scannerViewModel.importGalleryUris(uris, clearExisting = true) {
                onOpenCropEdit()
            }
        }
    }

    BackHandler {
        if (activeTool != null) {
            docsViewModel.clearToolStatus()
            activeTool = null
        } else {
            onBack()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = activeTool?.title ?: "PDF Tools",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (activeTool != null) {
                            docsViewModel.clearToolStatus()
                            activeTool = null
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (activeTool == null) {
                CsBottomBar(currentTab = MainNavTab.TOOLS, onSelectTab = onNavigateTab)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (activeTool == null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(ActivePdfTool.entries) { tool ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    docsViewModel.clearToolStatus()
                                    if (tool == ActivePdfTool.IMAGE_TO_PDF) {
                                        imagePickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } else {
                                        activeTool = tool
                                    }
                                }
                                .testTag("tool_${tool.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = tool.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tool.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        tool.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Tool Result Banner
                if (toolStatus.message != null || toolStatus.error != null) {
                    Surface(
                        color = if (toolStatus.error != null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                if (toolStatus.isRunning) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(10.dp))
                                } else if (toolStatus.error == null) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = TurquoisePrimary)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = toolStatus.error ?: toolStatus.message ?: "",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            toolStatus.resultDocumentId?.let { resultId ->
                                OutlinedButton(onClick = { onOpenPreview(resultId) }) {
                                    Text("Open")
                                }
                            }
                        }
                    }
                }

                when (activeTool) {
                    ActivePdfTool.MERGE -> MergeToolPane(docs, toolStatus.isRunning) { selected, title ->
                        docsViewModel.mergePdfs(selected, title)
                    }
                    ActivePdfTool.SPLIT -> SplitToolPane(docs, preselectedDocId, toolStatus.isRunning) { doc, expr, every, pwd ->
                        docsViewModel.splitPdf(doc, expr, every, pwd)
                    }
                    ActivePdfTool.COMPRESS -> CompressToolPane(docs, preselectedDocId, toolStatus.isRunning) { doc, w, q, pwd ->
                        docsViewModel.compressPdf(doc, w, q, pwd)
                    }
                    ActivePdfTool.PASSWORD -> PasswordToolPane(docs, preselectedDocId, toolStatus.isRunning) { doc, cur, next ->
                        docsViewModel.updatePdfPassword(doc, cur, next)
                    }
                    ActivePdfTool.ROTATE_REORDER -> RotateReorderToolPane(docs, preselectedDocId, toolStatus.isRunning) { doc, specs, pwd ->
                        docsViewModel.rotateAndReorderPdf(doc, specs, pwd)
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun MergeToolPane(
    docs: List<DocumentEntity>,
    isRunning: Boolean,
    onMerge: (List<DocumentEntity>, String) -> Unit
) {
    val unencryptedDocs = remember(docs) { docs.filter { !it.isPasswordProtected } }
    val selected = remember { mutableStateListOf<DocumentEntity>() }
    var outputTitle by remember { mutableStateOf("Merged_${System.currentTimeMillis() % 10000}") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Select 2 or more PDFs to merge:", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = outputTitle,
            onValueChange = { outputTitle = it },
            label = { Text("Merged File Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(unencryptedDocs, key = { it.id }) { doc ->
                val isChecked = selected.any { it.id == doc.id }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (isChecked) selected.removeAll { it.id == doc.id } else selected.add(doc)
                    }
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isChecked, onCheckedChange = { checked ->
                            if (checked) selected.add(doc) else selected.removeAll { it.id == doc.id }
                        })
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(doc.title, fontWeight = FontWeight.Medium)
                            Text("${doc.pageCount} pages • ${formatFileSize(doc.fileSizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Button(
            onClick = { onMerge(selected.toList(), outputTitle) },
            enabled = selected.size >= 2 && !isRunning,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Merge ${selected.size} PDFs", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SplitToolPane(
    docs: List<DocumentEntity>,
    preselectedId: Long?,
    isRunning: Boolean,
    onSplit: (DocumentEntity, String, Boolean, String?) -> Unit
) {
    var selectedDoc by remember(docs, preselectedId) {
        mutableStateOf(docs.firstOrNull { it.id == preselectedId } ?: docs.firstOrNull())
    }
    var splitEveryPage by remember { mutableStateOf(false) }
    var rangeExpr by remember { mutableStateOf("1-2") }
    var password by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DocumentPickerList(docs, selectedDoc) { selectedDoc = it }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Split every page into separate PDF", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = splitEveryPage, onCheckedChange = { splitEveryPage = it })
        }
        if (!splitEveryPage) {
            OutlinedTextField(
                value = rangeExpr,
                onValueChange = { rangeExpr = it },
                label = { Text("Pages to extract (e.g. 1-3, 5)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (selectedDoc?.isPasswordProtected == true) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Current PDF Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = {
                selectedDoc?.let { onSplit(it, rangeExpr, splitEveryPage, password.ifBlank { null }) }
            },
            enabled = selectedDoc != null && !isRunning,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Split PDF", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CompressToolPane(
    docs: List<DocumentEntity>,
    preselectedId: Long?,
    isRunning: Boolean,
    onCompress: (DocumentEntity, Int, Int, String?) -> Unit
) {
    var selectedDoc by remember(docs, preselectedId) {
        mutableStateOf(docs.firstOrNull { it.id == preselectedId } ?: docs.firstOrNull())
    }
    var level by remember { mutableIntStateOf(1) } // 0 = High Quality, 1 = Balanced, 2 = Max Compression
    var password by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DocumentPickerList(docs, selectedDoc) { selectedDoc = it }
        Text("Compression Preset", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = level == 0, onClick = { level = 0 }, label = { Text("Light (80%)") })
            FilterChip(selected = level == 1, onClick = { level = 1 }, label = { Text("Balanced (60%)") })
            FilterChip(selected = level == 2, onClick = { level = 2 }, label = { Text("Small (40%)") })
        }
        if (selectedDoc?.isPasswordProtected == true) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Current PDF Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = {
                val (w, q) = when (level) {
                    0 -> 1400 to 80
                    1 -> 1050 to 60
                    else -> 800 to 40
                }
                selectedDoc?.let { onCompress(it, w, q, password.ifBlank { null }) }
            },
            enabled = selectedDoc != null && !isRunning,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Compress PDF Now", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PasswordToolPane(
    docs: List<DocumentEntity>,
    preselectedId: Long?,
    isRunning: Boolean,
    onUpdatePassword: (DocumentEntity, String?, String?) -> Unit
) {
    var selectedDoc by remember(docs, preselectedId) {
        mutableStateOf(docs.firstOrNull { it.id == preselectedId } ?: docs.firstOrNull())
    }
    var currentPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var removeLock by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DocumentPickerList(docs, selectedDoc) { selectedDoc = it }
        if (selectedDoc?.isPasswordProtected == true) {
            OutlinedTextField(
                value = currentPwd,
                onValueChange = { currentPwd = it },
                label = { Text("Current Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Remove Password Protection", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = removeLock, onCheckedChange = { removeLock = it })
            }
        }
        if (!removeLock) {
            OutlinedTextField(
                value = newPwd,
                onValueChange = { newPwd = it },
                label = { Text("New Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = {
                selectedDoc?.let {
                    onUpdatePassword(
                        it,
                        currentPwd.ifBlank { null },
                        if (removeLock) null else newPwd
                    )
                }
            },
            enabled = selectedDoc != null && !isRunning && (removeLock || newPwd.isNotBlank()),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text(if (removeLock) "Remove Password" else "Apply Password Protection", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RotateReorderToolPane(
    docs: List<DocumentEntity>,
    preselectedId: Long?,
    isRunning: Boolean,
    onApply: (DocumentEntity, List<PageEditSpec>, String?) -> Unit
) {
    val context = LocalContext.current
    val unencrypted = remember(docs) { docs.filter { !it.isPasswordProtected } }
    var selectedDoc by remember(unencrypted, preselectedId) {
        mutableStateOf(unencrypted.firstOrNull { it.id == preselectedId } ?: unencrypted.firstOrNull())
    }
    val specs = remember { mutableStateListOf<PageEditSpec>() }
    val thumbs = remember { mutableStateListOf<Bitmap?>() }

    LaunchedEffect(selectedDoc?.id, selectedDoc?.updatedAt) {
        specs.clear()
        thumbs.clear()
        val d = selectedDoc ?: return@LaunchedEffect
        val file = File(d.filePath)
        val count = withContext(Dispatchers.IO) { PdfEngine.getPageCount(context, file) }
        for (i in 0 until count) {
            specs.add(PageEditSpec(originalPageIndex = i, rotationDeltaDegrees = 0))
            val bmp = withContext(Dispatchers.IO) { PdfEngine.renderPdfPage(context, file, i, maxWidth = 300) }
            thumbs.add(bmp)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DocumentPickerList(unencrypted, selectedDoc) { selectedDoc = it }
        Text("Pages (${specs.size}) — Rotate or Reorder:", style = MaterialTheme.typography.titleSmall)
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(specs.size) { index ->
                val spec = specs[index]
                val thumb = thumbs.getOrNull(spec.originalPageIndex)
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp, 56.dp).clip(RoundedCornerShape(6.dp)).background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = "Page ${spec.originalPageIndex + 1}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().graphicsLayer(rotationZ = spec.rotationDeltaDegrees.toFloat())
                                )
                            } else {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Page ${spec.originalPageIndex + 1}", fontWeight = FontWeight.SemiBold)
                            Text("Rotation: +${spec.rotationDeltaDegrees}°", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {
                            specs[index] = spec.copy(rotationDeltaDegrees = (spec.rotationDeltaDegrees + 90) % 360)
                        }) {
                            Icon(Icons.Filled.RotateRight, contentDescription = "Rotate 90°")
                        }
                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    val item = specs.removeAt(index)
                                    specs.add(index - 1, item)
                                }
                            },
                            enabled = index > 0
                        ) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Move Up")
                        }
                        IconButton(
                            onClick = {
                                if (index < specs.lastIndex) {
                                    val item = specs.removeAt(index)
                                    specs.add(index + 1, item)
                                }
                            },
                            enabled = index < specs.lastIndex
                        ) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Move Down")
                        }
                    }
                }
            }
        }
        Button(
            onClick = { selectedDoc?.let { onApply(it, specs.toList(), null) } },
            enabled = selectedDoc != null && specs.isNotEmpty() && !isRunning,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Save Page Changes", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DocumentPickerList(
    docs: List<DocumentEntity>,
    selectedDoc: DocumentEntity?,
    onSelect: (DocumentEntity) -> Unit
) {
    Text("Target PDF:", style = MaterialTheme.typography.titleSmall)
    if (docs.isEmpty()) {
        Text("No PDFs in library yet. Scan or import one first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    LazyColumn(modifier = Modifier.height(160.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(docs, key = { it.id }) { doc ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().clickable { onSelect(doc) }
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selectedDoc?.id == doc.id, onClick = { onSelect(doc) })
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(doc.title, maxLines = 1, fontWeight = FontWeight.Medium)
                        Text("${doc.pageCount} pg • ${formatFileSize(doc.fileSizeBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
