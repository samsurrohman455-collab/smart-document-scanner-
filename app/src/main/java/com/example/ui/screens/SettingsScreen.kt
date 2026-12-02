package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ScanFilterPreset
import com.example.ui.components.formatFileSize
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.TurquoisePrimary
import com.example.ui.viewmodel.DocumentsViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    docsViewModel: DocumentsViewModel,
    onBack: () -> Unit
) {
    val settings by docsViewModel.userSettings.collectAsStateWithLifecycle()
    val allDocs by docsViewModel.allDocuments.collectAsStateWithLifecycle()
    val ocrState by docsViewModel.ocrState.collectAsStateWithLifecycle()
    var cacheMessage by remember { mutableStateOf<String?>(null) }

    val totalBytes = remember(allDocs) { allDocs.sumOf { it.fileSizeBytes } }

    BackHandler(onBack = onBack)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Settings & Privacy", fontWeight = FontWeight.Bold) },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Theme Selector
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.themeMode == AppThemeMode.DARK_NAVY,
                            onClick = { docsViewModel.setThemeMode(AppThemeMode.DARK_NAVY) },
                            label = { Text("Dark Navy") }
                        )
                        FilterChip(
                            selected = settings.themeMode == AppThemeMode.LIGHT_PAPER,
                            onClick = { docsViewModel.setThemeMode(AppThemeMode.LIGHT_PAPER) },
                            label = { Text("Light Paper") }
                        )
                        FilterChip(
                            selected = settings.themeMode == AppThemeMode.SYSTEM,
                            onClick = { docsViewModel.setThemeMode(AppThemeMode.SYSTEM) },
                            label = { Text("System") }
                        )
                    }
                }
            }

            // Scanner & 4GB RAM Memory Optimization
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = TurquoisePrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scanner & 4GB RAM Optimization", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Memory Saver Mode", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Caps scan resolution at 1600px for fast performance on 4GB RAM phones.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.memorySaverMode,
                            onCheckedChange = { docsViewModel.setMemorySaverMode(it) }
                        )
                    }

                    Text("Default PDF Image Quality: ${settings.defaultCompressionQuality}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.defaultCompressionQuality.toFloat(),
                        onValueChange = { docsViewModel.setCompressionQuality(it.toInt()) },
                        valueRange = 45f..95f
                    )

                    Text("Default Scan Filter", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScanFilterPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.defaultFilter == preset,
                                onClick = { docsViewModel.setDefaultFilter(preset) },
                                label = { Text(preset.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            // Offline OCR Models & Local Storage
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Offline OCR Models & Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val ms = ocrState.modelStatus
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = TurquoisePrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "English (eng.traineddata): ${ms?.engSizeKb ?: 0} KB bundled",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = TurquoisePrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Bengali (ben.traineddata): ${ms?.benSizeKb ?: 0} KB bundled",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Documents Stored Locally: ${allDocs.size} PDFs (${formatFileSize(totalBytes)})",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(
                        onClick = {
                            docsViewModel.clearCache { freed ->
                                cacheMessage = "Cleared ${formatFileSize(freed)} of temporary scan cache"
                            }
                        }
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Clear Temporary Scan Cache")
                    }
                    cacheMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = TurquoisePrimary)
                    }
                }
            }

            // Security & Offline Audit Card
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = TurquoisePrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("100% Offline Security Guarantee", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text("• No INTERNET permission in AndroidManifest.xml", style = MaterialTheme.typography.bodySmall)
                    Text("• No Cloud storage, servers, or third-party analytics", style = MaterialTheme.typography.bodySmall)
                    Text("• All PDFs, thumbnails & SQLite records stay private on device", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
