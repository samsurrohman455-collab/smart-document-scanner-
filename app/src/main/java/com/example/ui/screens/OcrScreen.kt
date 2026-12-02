package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DocumentEntity
import com.example.engine.OcrLanguage
import com.example.ui.components.CsBottomBar
import com.example.ui.components.MainNavTab
import com.example.ui.theme.BengaliBodyFamily
import com.example.ui.theme.TurquoisePrimary
import com.example.ui.viewmodel.DocumentsViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OcrScreen(
    preselectedDocId: Long?,
    docsViewModel: DocumentsViewModel,
    onBack: () -> Unit,
    onNavigateTab: (MainNavTab) -> Unit
) {
    val ocrState by docsViewModel.ocrState.collectAsStateWithLifecycle()
    val allDocs by docsViewModel.allDocuments.collectAsStateWithLifecycle()
    var showPdfPickerDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            docsViewModel.runOcrOnImageUri(uri)
        }
    }

    LaunchedEffect(preselectedDocId, allDocs) {
        if (preselectedDocId != null && ocrState.linkedDocumentId != preselectedDocId && !ocrState.isRunning) {
            val target = allDocs.firstOrNull { it.id == preselectedDocId }
            if (target != null && !target.isPasswordProtected) {
                docsViewModel.runOcrOnDocument(target)
            }
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Offline Bengali & English OCR", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            CsBottomBar(currentTab = MainNavTab.OCR, onSelectTab = onNavigateTab)
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Bundled On-device Model Status Pill
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = TurquoisePrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    val status = ocrState.modelStatus
                    Text(
                        text = if (status != null && status.benReady && status.engReady) {
                            "Bundled Tesseract Offline Models Ready (বাংলা + English)"
                        } else {
                            "Preparing bundled offline OCR models..."
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Language Mode Selector
            Text("Recognition Language", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OcrLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = ocrState.selectedLanguage == lang,
                        onClick = { docsViewModel.setOcrLanguage(lang) },
                        label = {
                            Text(
                                lang.displayLabel,
                                fontFamily = BengaliBodyFamily,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("ocr_lang_${lang.tessCode}")
                    )
                }
            }

            // Source Pickers (Image to Text / PDF to Text)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !ocrState.isRunning,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_pick_image_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Image to Text")
                }

                OutlinedButton(
                    onClick = { showPdfPickerDialog = true },
                    enabled = !ocrState.isRunning,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_pick_pdf_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF to Text")
                }
            }

            if (ocrState.isRunning) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(ocrState.progressText ?: "Extracting text offline...")
                    }
                }
            }

            if (ocrState.message != null) {
                Text(
                    text = ocrState.message!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = TurquoisePrimary
                )
            }

            // Editable Extracted Text Area with Noto Sans Bengali support
            OutlinedTextField(
                value = ocrState.extractedText,
                onValueChange = { docsViewModel.updateOcrText(it) },
                label = { Text("Extracted Text (${ocrState.sourceLabel})") },
                placeholder = { Text("Pick an image or PDF above to extract বাংলা or English text completely offline...") },
                textStyle = TextStyle(
                    fontFamily = BengaliBodyFamily,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                ),
                minLines = 8,
                maxLines = 14,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ocr_result_field")
            )

            // Action Buttons: Copy, Share, Export TXT
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { docsViewModel.copyOcrTextToClipboard() },
                    enabled = ocrState.extractedText.isNotBlank(),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_copy_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy")
                }

                OutlinedButton(
                    onClick = { docsViewModel.shareOcrText() },
                    enabled = ocrState.extractedText.isNotBlank(),
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }

                OutlinedButton(
                    onClick = { docsViewModel.exportOcrTextFile() },
                    enabled = ocrState.extractedText.isNotBlank(),
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(".TXT")
                }
            }
        }
    }

    if (showPdfPickerDialog) {
        val eligible = allDocs.filter { !it.isPasswordProtected }
        AlertDialog(
            onDismissRequest = { showPdfPickerDialog = false },
            title = { Text("Select PDF for Offline OCR") },
            text = {
                if (eligible.isEmpty()) {
                    Text("No unencrypted PDFs available. Scan or import a PDF first.")
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(eligible, key = { it.id }) { doc: DocumentEntity ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showPdfPickerDialog = false
                                        docsViewModel.runOcrOnDocument(doc)
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(doc.title, fontWeight = FontWeight.SemiBold)
                                    Text("${doc.pageCount} page(s)", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPdfPickerDialog = false }) { Text("Close") }
            }
        )
    }
}
