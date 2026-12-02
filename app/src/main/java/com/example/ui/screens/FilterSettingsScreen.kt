package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ScanFilterPreset
import com.example.ui.theme.TurquoisePrimary
import com.example.ui.viewmodel.DocumentsViewModel
import com.example.ui.viewmodel.ScannerSessionViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSettingsScreen(
    scannerViewModel: ScannerSessionViewModel,
    docsViewModel: DocumentsViewModel,
    onBack: () -> Unit,
    onPdfSaved: (Long) -> Unit
) {
    val session by scannerViewModel.state.collectAsStateWithLifecycle()
    val folders by docsViewModel.folders.collectAsStateWithLifecycle()
    val currentPage = session.currentPage

    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var titleText by remember {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        mutableStateOf("CS_Scan_$stamp")
    }
    var selectedFolderId by remember(folders) { mutableStateOf(folders.firstOrNull()?.id) }
    var folderMenuExpanded by remember { mutableStateOf(false) }
    var enablePassword by remember { mutableStateOf(false) }
    var pdfPassword by remember { mutableStateOf("") }

    BackHandler(onBack = onBack)

    LaunchedEffect(
        currentPage?.id,
        currentPage?.croppedFilePath,
        currentPage?.filter,
        currentPage?.brightness,
        currentPage?.contrast
    ) {
        if (currentPage != null) {
            previewBmp = scannerViewModel.renderFilteredPreviewBitmap(currentPage)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Filters & PDF Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (currentPage == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("No document page available")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Filtered Preview Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBmp
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Filtered document preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(8.dp)
                    )
                } else {
                    CircularProgressIndicator(color = TurquoisePrimary)
                }

                if (session.pages.size > 1) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            session.pages.forEachIndexed { idx, _ ->
                                val selected = idx == session.selectedPageIndex
                                Text(
                                    text = "P${idx + 1}",
                                    color = if (selected) TurquoisePrimary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { scannerViewModel.selectPage(idx) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Filter Preset Chips
            Text("Document Filter", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ScanFilterPreset.entries) { preset ->
                    FilterChip(
                        selected = currentPage.filter == preset,
                        onClick = { scannerViewModel.updateFilterSettings(filter = preset) },
                        label = { Text(preset.label) },
                        modifier = Modifier.testTag("filter_chip_${preset.name}")
                    )
                }
            }

            // Brightness & Contrast Sliders
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Brightness", style = MaterialTheme.typography.labelLarge)
                        Text("${currentPage.brightness.toInt()}", color = TurquoisePrimary)
                    }
                    Slider(
                        value = currentPage.brightness,
                        onValueChange = { scannerViewModel.updateFilterSettings(brightness = it) },
                        valueRange = -80f..80f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Contrast", style = MaterialTheme.typography.labelLarge)
                        Text(String.format(Locale.US, "%.2fx", currentPage.contrast), color = TurquoisePrimary)
                    }
                    Slider(
                        value = currentPage.contrast,
                        onValueChange = { scannerViewModel.updateFilterSettings(contrast = it) },
                        valueRange = 0.6f..1.9f
                    )

                    if (session.pages.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Apply filter to all ${session.pages.size} pages", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = session.applyFilterToAllPages,
                                onCheckedChange = { scannerViewModel.toggleApplyFilterToAll(it) }
                            )
                        }
                    }
                }
            }

            // Document Name & Destination Folder
            OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                label = { Text("PDF File Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("pdf_title_input")
            )

            ExposedDropdownMenuBox(
                expanded = folderMenuExpanded,
                onExpandedChange = { folderMenuExpanded = it }
            ) {
                val folderName = folders.firstOrNull { it.id == selectedFolderId }?.name ?: "Unfiled (Root)"
                OutlinedTextField(
                    value = folderName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Save to Folder") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = folderMenuExpanded) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                )
                ExposedDropdownMenu(
                    expanded = folderMenuExpanded,
                    onDismissRequest = { folderMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Unfiled (Root)") },
                        onClick = {
                            selectedFolderId = null
                            folderMenuExpanded = false
                        }
                    )
                    folders.forEach { folder ->
                        DropdownMenuItem(
                            text = { Text(folder.name) },
                            onClick = {
                                selectedFolderId = folder.id
                                folderMenuExpanded = false
                            }
                        )
                    }
                }
            }

            // Optional PDF Password Protection
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = TurquoisePrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Password Protect PDF", style = MaterialTheme.typography.titleSmall)
                        }
                        Switch(checked = enablePassword, onCheckedChange = { enablePassword = it })
                    }
                    if (enablePassword) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = pdfPassword,
                            onValueChange = { pdfPassword = it },
                            label = { Text("Enter PDF Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (session.errorMessage != null) {
                Text(
                    text = session.errorMessage ?: "",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    scannerViewModel.saveSessionAsPdf(
                        title = titleText,
                        folderId = selectedFolderId,
                        password = if (enablePassword && pdfPassword.isNotEmpty()) pdfPassword else null
                    ) { saved ->
                        onPdfSaved(saved.id)
                    }
                },
                enabled = !session.isProcessing && (!enablePassword || pdfPassword.isNotBlank()),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_pdf_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (session.isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(session.statusMessage ?: "Saving PDF...")
                } else {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Offline PDF (${session.pages.size} Pages)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
