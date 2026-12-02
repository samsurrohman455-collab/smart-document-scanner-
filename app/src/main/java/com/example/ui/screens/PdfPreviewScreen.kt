package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.PdfEngine
import com.example.engine.ShareAndPrintHelper
import com.example.ui.components.TextPromptDialog
import com.example.ui.components.formatFileSize
import com.example.ui.viewmodel.DocumentsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfPreviewScreen(
    documentId: Long,
    docsViewModel: DocumentsViewModel,
    onBack: () -> Unit,
    onOpenOcrForDoc: (Long) -> Unit,
    onOpenToolsForDoc: (Long) -> Unit
) {
    val context = LocalContext.current
    val docFlow = remember(documentId) { docsViewModel.repo.observeDocumentById(documentId) }
    val doc by docFlow.collectAsStateWithLifecycle(initialValue = null)

    var currentPage by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(1) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(false) }

    var unlockedPassword by remember { mutableStateOf<String?>(null) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var passwordInput by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    BackHandler(onBack = onBack)

    LaunchedEffect(doc?.id, doc?.filePath, doc?.isPasswordProtected, unlockedPassword) {
        val currentDoc = doc ?: return@LaunchedEffect
        val file = File(currentDoc.filePath)
        if (!file.exists()) return@LaunchedEffect

        val encrypted = withContext(Dispatchers.IO) {
            PdfEngine.isPdfEncrypted(context, file)
        }
        if (encrypted && unlockedPassword == null) {
            showPasswordDialog = true
        } else {
            val count = withContext(Dispatchers.IO) {
                PdfEngine.getPageCount(context, file, unlockedPassword)
            }
            totalPages = count.coerceAtLeast(1)
            if (currentPage >= totalPages) currentPage = 0
        }
    }

    LaunchedEffect(doc?.filePath, doc?.updatedAt, currentPage, unlockedPassword, totalPages) {
        val currentDoc = doc ?: return@LaunchedEffect
        val file = File(currentDoc.filePath)
        if (!file.exists()) return@LaunchedEffect
        if (currentDoc.isPasswordProtected && unlockedPassword == null) return@LaunchedEffect

        isRendering = true
        val bmp = withContext(Dispatchers.IO) {
            PdfEngine.renderPdfPage(
                context = context,
                pdfFile = file,
                pageIndex = currentPage,
                maxWidth = 1400,
                password = unlockedPassword
            )
        }
        pageBitmap = bmp
        zoomScale = 1f
        offsetX = 0f
        offsetY = 0f
        isRendering = false
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = doc?.title ?: "PDF Preview",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        doc?.let {
                            Text(
                                text = "Page ${currentPage + 1} of $totalPages • ${formatFileSize(it.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    doc?.let { d ->
                        IconButton(onClick = { docsViewModel.toggleFavorite(d) }) {
                            Icon(
                                imageVector = if (d.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Favorite",
                                tint = if (d.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { showRenameDialog = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Rename")
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            doc?.let { d ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.navigationBarsPadding().padding(vertical = 8.dp)) {
                        if (totalPages > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { if (currentPage > 0) currentPage-- },
                                    enabled = currentPage > 0
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Page")
                                }
                                Text(
                                    text = "Page ${currentPage + 1} / $totalPages",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                IconButton(
                                    onClick = { if (currentPage < totalPages - 1) currentPage++ },
                                    enabled = currentPage < totalPages - 1
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Page")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            PreviewBarAction(Icons.Filled.Share, "Share") {
                                ShareAndPrintHelper.shareFile(context, File(d.filePath), "application/pdf", "Share PDF")
                            }
                            PreviewBarAction(Icons.Filled.Print, "Print") {
                                ShareAndPrintHelper.printPdf(context, File(d.filePath), d.title, unlockedPassword)
                            }
                            PreviewBarAction(Icons.Filled.TextSnippet, "OCR") {
                                onOpenOcrForDoc(d.id)
                            }
                            PreviewBarAction(Icons.Filled.Build, "PDF Tools") {
                                onOpenToolsForDoc(d.id)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color.Black.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center
        ) {
            when {
                doc == null -> Text("Document not found", color = Color.White)
                doc?.isPasswordProtected == true && unlockedPassword == null -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Password Protected PDF", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { showPasswordDialog = true }) {
                            Text("Unlock PDF")
                        }
                    }
                }
                isRendering -> CircularProgressIndicator()
                pageBitmap != null -> {
                    Image(
                        bitmap = pageBitmap!!.asImageBitmap(),
                        contentDescription = "PDF Page ${currentPage + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    zoomScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                    if (zoomScale > 1f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                }
                            }
                            .graphicsLayer(
                                scaleX = zoomScale,
                                scaleY = zoomScale,
                                translationX = offsetX,
                                translationY = offsetY
                            )
                    )
                }
                else -> Text("Unable to render PDF page", color = Color.White)
            }
        }
    }

    if (showPasswordDialog && doc != null) {
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Enter PDF Password") },
            text = {
                Column {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            passwordError = null
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = passwordError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (passwordError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(passwordError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val ok = PdfEngine.verifyPassword(context, File(doc!!.filePath), passwordInput)
                    if (ok) {
                        unlockedPassword = passwordInput
                        showPasswordDialog = false
                    } else {
                        passwordError = "Incorrect password"
                    }
                }) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPasswordDialog = false
                    onBack()
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRenameDialog && doc != null) {
        TextPromptDialog(
            title = "Rename PDF",
            initialValue = doc!!.title,
            label = "Document Name",
            onDismiss = { showRenameDialog = false },
            onConfirm = { newTitle ->
                docsViewModel.renameDocument(doc!!, newTitle)
                showRenameDialog = false
            }
        )
    }

    if (showDeleteConfirm && doc != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Document?") },
            text = { Text("Permanently remove '${doc!!.title}' from local device storage?") },
            confirmButton = {
                Button(onClick = {
                    docsViewModel.deleteDocument(doc!!)
                    showDeleteConfirm = false
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PreviewBarAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .padding(horizontal = 6.dp)
            .testTag("preview_action_${label.lowercase()}")
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
        }
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
