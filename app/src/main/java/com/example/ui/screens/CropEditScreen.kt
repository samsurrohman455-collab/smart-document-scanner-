package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.engine.ImageProcessor
import com.example.engine.NormalizedPoint
import com.example.ui.theme.TurquoisePrimary
import com.example.ui.viewmodel.ScannerSessionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropEditScreen(
    scannerViewModel: ScannerSessionViewModel,
    onBack: () -> Unit,
    onAddMorePages: () -> Unit,
    onProceedToFilters: () -> Unit
) {
    val state by scannerViewModel.state.collectAsStateWithLifecycle()
    val currentPage = state.currentPage

    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var activeHandleIndex by remember { mutableIntStateOf(-1) }

    BackHandler(onBack = onBack)

    LaunchedEffect(currentPage?.id, currentPage?.rawFilePath, state.isProcessing) {
        if (currentPage != null) {
            val loaded = withContext(Dispatchers.Default) {
                ImageProcessor.decodeSampledBitmap(File(currentPage.rawFilePath), 1200)
            }
            previewBmp = loaded
        } else {
            previewBmp = null
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Crop & Perspective (${state.selectedPageIndex + 1}/${state.pages.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.pages.size > 1 && currentPage != null) {
                        IconButton(onClick = { scannerViewModel.removePage(state.selectedPageIndex) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete Page")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (currentPage == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No pages in scan session")
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onAddMorePages) { Text("Scan Document") }
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Interactive Crop Canvas
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBmp
                if (bmp != null) {
                    val containerW = constraints.maxWidth.toFloat()
                    val containerH = constraints.maxHeight.toFloat()
                    val scale = min(containerW / bmp.width, containerH / bmp.height)
                    val dispW = bmp.width * scale
                    val dispH = bmp.height * scale
                    val offsetX = (containerW - dispW) / 2f
                    val offsetY = (containerH - dispH) / 2f

                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Document to crop",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        val corners = currentPage.corners
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(currentPage.id, corners, dispW, dispH) {
                                    detectDragGestures(
                                        onDragStart = { touch ->
                                            var bestIdx = -1
                                            var bestDist = 110f
                                            corners.forEachIndexed { idx, pt ->
                                                val px = offsetX + pt.x * dispW
                                                val py = offsetY + pt.y * dispH
                                                val d = hypot(touch.x - px, touch.y - py)
                                                if (d < bestDist) {
                                                    bestDist = d
                                                    bestIdx = idx
                                                }
                                            }
                                            activeHandleIndex = bestIdx
                                        },
                                        onDragEnd = { activeHandleIndex = -1 },
                                        onDragCancel = { activeHandleIndex = -1 },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            if (activeHandleIndex in 0..3 && dispW > 0f && dispH > 0f) {
                                                val mutable = corners.toMutableList()
                                                val cur = mutable[activeHandleIndex]
                                                val nx = (cur.x + dragAmount.x / dispW).coerceIn(0f, 1f)
                                                val ny = (cur.y + dragAmount.y / dispH).coerceIn(0f, 1f)
                                                mutable[activeHandleIndex] = NormalizedPoint(nx, ny)
                                                scannerViewModel.updateCurrentCorners(mutable)
                                            }
                                        }
                                    )
                                }
                        ) {
                            if (corners.size == 4) {
                                val pts = corners.map { pt ->
                                    Offset(offsetX + pt.x * dispW, offsetY + pt.y * dispH)
                                }

                                val quadPath = Path().apply {
                                    moveTo(pts[0].x, pts[0].y)
                                    lineTo(pts[1].x, pts[1].y)
                                    lineTo(pts[2].x, pts[2].y)
                                    lineTo(pts[3].x, pts[3].y)
                                    close()
                                }
                                drawPath(
                                    path = quadPath,
                                    color = TurquoisePrimary.copy(alpha = 0.14f)
                                )
                                drawPath(
                                    path = quadPath,
                                    color = TurquoisePrimary,
                                    style = Stroke(width = 2.5.dp.toPx())
                                )

                                // Draggable corner handles
                                pts.forEachIndexed { index, p ->
                                    val radius = if (index == activeHandleIndex) 15.dp.toPx() else 11.dp.toPx()
                                    drawCircle(
                                        color = TurquoisePrimary,
                                        radius = radius,
                                        center = p
                                    )
                                    drawCircle(
                                        color = Color.White,
                                        radius = radius * 0.55f,
                                        center = p
                                    )
                                }
                            }
                        }
                    }
                } else {
                    CircularProgressIndicator(color = TurquoisePrimary)
                }

                if (state.isProcessing) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(state.statusMessage ?: "Processing...")
                        }
                    }
                }
            }

            // Multi-page thumbnail strip + Quick Edit Toolbar
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    if (state.pages.size > 1) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            itemsIndexed(state.pages) { idx, page ->
                                val selected = idx == state.selectedPageIndex
                                Box(
                                    modifier = Modifier
                                        .size(48.dp, 60.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) TurquoisePrimary else MaterialTheme.colorScheme.outline,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { scannerViewModel.selectPage(idx) }
                                ) {
                                    Image(
                                        painter = rememberAsyncImagePainter(File(page.rawFilePath)),
                                        contentDescription = "Page ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(
                            onClick = { scannerViewModel.runAutoDetectForCurrent() },
                            modifier = Modifier.testTag("crop_auto_detect_btn")
                        ) {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Auto")
                        }
                        TextButton(
                            onClick = { scannerViewModel.setFullPageCrop() },
                            modifier = Modifier.testTag("crop_full_btn")
                        ) {
                            Icon(Icons.Filled.CropFree, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Full")
                        }
                        TextButton(
                            onClick = { scannerViewModel.rotateCurrentRawPage90() },
                            modifier = Modifier.testTag("crop_rotate_btn")
                        ) {
                            Icon(Icons.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rotate")
                        }
                        TextButton(onClick = onAddMorePages) {
                            Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onBack,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                scannerViewModel.applyPerspectiveCropAll {
                                    onProceedToFilters()
                                }
                            },
                            enabled = !state.isProcessing,
                            modifier = Modifier
                                .weight(1.6f)
                                .height(48.dp)
                                .testTag("crop_apply_next_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Apply Crop & Filters", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
