package com.example.ui.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CropRotate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.OutputImageFormat
import com.example.data.local.preferences.LuminaAppSettings
import com.example.domain.model.BackgroundStudioEffect
import com.example.domain.model.BlendLayerMode
import com.example.domain.model.FilterCategory
import com.example.domain.model.FrameStyle
import com.example.editor.EditorViewModel
import com.example.ui.common.ImageCoordinateUtils
import com.example.ui.common.ProHardwarePill
import com.example.ui.common.ProInstrumentCard
import com.example.ui.common.ProStudioButton
import com.example.ui.common.ProTactileSlider
import com.example.ui.common.ProTelemetryPill
import com.example.ui.theme.AmberPro
import com.example.ui.theme.AnodizedButtonBg
import com.example.ui.theme.BezelHairline
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DeepInstrumentBlack
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelGlassStrong
import com.example.ui.theme.SapphireBlue
import java.util.Locale
import kotlin.math.roundToInt

private enum class EditorTab(val label: String, val icon: ImageVector) {
    FILTERS("Filtros", Icons.Default.FilterVintage),
    BASIC("Ajustes", Icons.Default.Tune),
    ADVANCED("Curvas/HSL", Icons.Default.ShowChart),
    GEOMETRY("Geometría", Icons.Default.CropRotate),
    RETOUCH("Retoque", Icons.Default.Brush),
    COMPOSITION("Componer", Icons.Default.Layers)
}

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    appSettings: LuminaAppSettings,
    onOpenAiStudioWithUri: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val performHaptic: (HapticFeedbackType) -> Unit = { type ->
        if (appSettings.hapticFeedbackEnabled) haptic.performHapticFeedback(type)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(EditorTab.FILTERS) }
    var selectedHslBandIndex by remember { mutableIntStateOf(0) }
    var showSaveCustomFilterDialog by remember { mutableStateOf(false) }
    var customFilterName by remember { mutableStateOf("") }
    var showTextDialog by remember { mutableStateOf(false) }
    var overlayTextInput by remember { mutableStateOf("") }
    var showExportMenu by remember { mutableStateOf(false) }
    var isSpotHealMode by remember { mutableStateOf(false) }
    var isRedEyeMode by remember { mutableStateOf(false) }
    var selectedMaskId by remember { mutableStateOf<String?>(null) }
    var previewW by remember { mutableFloatStateOf(1f) }
    var previewH by remember { mutableFloatStateOf(1f) }
    var selectedBlendMode by remember { mutableStateOf(BlendLayerMode.LIGHTEN) }
    var selectedBlendAlpha by remember { mutableFloatStateOf(0.55f) }

    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage != null) {
            kotlinx.coroutines.delay(2600L)
            viewModel.clearNotices()
        }
    }

    LaunchedEffect(uiState.adjustments.localMasks) {
        val masks = uiState.adjustments.localMasks
        if (masks.isEmpty()) {
            selectedMaskId = null
        } else if (selectedMaskId == null || masks.none { it.id == selectedMaskId }) {
            selectedMaskId = masks.last().id
        }
    }

    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.loadImage(it) } }

    val collagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris -> if (uris.isNotEmpty()) viewModel.buildCollageFromUris(uris) }

    val blendPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.blendWithOverlayUri(it, selectedBlendAlpha, selectedBlendMode) } }

    val cubeLutPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importCubeLut(it) } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Darkroom Top Instrument Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = { singlePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.testTag("editor_pick_photo_button")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Abrir foto")
                }
                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        viewModel.undo()
                    },
                    enabled = uiState.undoStack.isNotEmpty(),
                    modifier = Modifier.testTag("editor_undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Deshacer")
                }
                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        viewModel.redo()
                    },
                    enabled = uiState.redoStack.isNotEmpty(),
                    modifier = Modifier.testTag("editor_redo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Rehacer")
                }
                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.LongPress)
                        viewModel.resetToOriginal()
                    },
                    enabled = uiState.previewSourceBitmap != null,
                    modifier = Modifier.testTag("editor_restore_original_button")
                ) {
                    Icon(Icons.Default.Restore, contentDescription = "Recuperar original")
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        viewModel.copyCurrentAdjustments()
                    },
                    enabled = uiState.previewSourceBitmap != null,
                    modifier = Modifier.testTag("editor_copy_recipe_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copiar ajustes")
                }
                if (uiState.hasCopiedRecipe) {
                    IconButton(
                        onClick = {
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            viewModel.pasteCopiedAdjustments()
                        },
                        enabled = uiState.previewSourceBitmap != null,
                        modifier = Modifier.testTag("editor_paste_recipe_button")
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Pegar ajustes", tint = AmberPro)
                    }
                }
                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        viewModel.setBeforeComparison(!uiState.showBeforeOriginal)
                    },
                    enabled = uiState.previewSourceBitmap != null,
                    modifier = Modifier.testTag("editor_compare_button")
                ) {
                    Icon(
                        Icons.Default.Compare,
                        contentDescription = "Comparar antes y después",
                        tint = if (uiState.showBeforeOriginal) AmberPro else MaterialTheme.colorScheme.onSurface
                    )
                }

                uiState.sourceUri?.let { uri ->
                    IconButton(
                        onClick = { onOpenAiStudioWithUri(uri) },
                        modifier = Modifier.testTag("editor_open_ai_button")
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = "Abrir en AI Studio", tint = ElectricViolet)
                    }
                }

                Box {
                    ProStudioButton(
                        text = "Exportar",
                        icon = Icons.Default.Save,
                        isPrimary = true,
                        enabled = uiState.previewSourceBitmap != null,
                        onClick = { showExportMenu = true },
                        modifier = Modifier.testTag("editor_export_button")
                    )
                    DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                        listOf(
                            OutputImageFormat.JPEG,
                            OutputImageFormat.PNG,
                            OutputImageFormat.WEBP,
                            OutputImageFormat.HEIF
                        ).forEach { fmt ->
                            DropdownMenuItem(
                                text = { Text("Exportar como ${fmt.label}") },
                                onClick = {
                                    showExportMenu = false
                                    viewModel.exportEditedPhoto(appSettings, fmt)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Darkroom Viewport Canvas
        val displayedBmp = if (uiState.showBeforeOriginal) uiState.previewSourceBitmap else uiState.renderedPreviewBitmap
        val spotTapActive = activeTab == EditorTab.RETOUCH && (isSpotHealMode || isRedEyeMode) && displayedBmp != null
        val maskTapActive = activeTab == EditorTab.ADVANCED && selectedMaskId != null && displayedBmp != null && !uiState.showBeforeOriginal

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(DeepInstrumentBlack)
                .onSizeChanged {
                    previewW = it.width.toFloat().coerceAtLeast(1f)
                    previewH = it.height.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(spotTapActive, maskTapActive, selectedMaskId, isRedEyeMode, displayedBmp) {
                    if ((spotTapActive || maskTapActive) && displayedBmp != null) {
                        detectTapGestures { offset ->
                            ImageCoordinateUtils.containerOffsetToNormalizedImage(
                                offset = offset,
                                containerWidth = previewW,
                                containerHeight = previewH,
                                imageWidth = displayedBmp.width,
                                imageHeight = displayedBmp.height
                            )?.let { (nx, ny) ->
                                performHaptic(HapticFeedbackType.TextHandleMove)
                                if (spotTapActive) {
                                    viewModel.addSpotRetouch(nx, ny, isRedEyeMode)
                                } else if (maskTapActive && selectedMaskId != null) {
                                    viewModel.moveLocalMaskCenter(selectedMaskId!!, nx, ny)
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (displayedBmp != null) {
                Image(
                    bitmap = displayedBmp.asImageBitmap(),
                    contentDescription = "Vista previa de edición",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                // Darkroom Framing Guides when Geometry tab is active
                if (activeTab == EditorTab.GEOMETRY && !uiState.showBeforeOriginal) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val fitted = ImageCoordinateUtils.computeFittedImageRect(
                            size.width, size.height, displayedBmp.width, displayedBmp.height
                        )
                        drawRect(
                            color = AmberPro.copy(alpha = 0.72f),
                            topLeft = Offset(fitted.left, fitted.top),
                            size = Size(fitted.width, fitted.height),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                        // Rule of thirds interior lines
                        for (i in 1..2) {
                            val x = fitted.left + fitted.width * i / 3f
                            val y = fitted.top + fitted.height * i / 3f
                            drawLine(Color.White.copy(alpha = 0.28f), Offset(x, fitted.top), Offset(x, fitted.bottom), 0.9.dp.toPx())
                            drawLine(Color.White.copy(alpha = 0.28f), Offset(fitted.left, y), Offset(fitted.right, y), 0.9.dp.toPx())
                        }
                    }
                }

                // Visual Mask Reticle when ADVANCED tab & active local mask
                if (maskTapActive) {
                    val activeMask = uiState.adjustments.localMasks.find { it.id == selectedMaskId }
                    if (activeMask != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val fitted = ImageCoordinateUtils.computeFittedImageRect(
                                size.width, size.height, displayedBmp.width, displayedBmp.height
                            )
                            val center = ImageCoordinateUtils.normalizedImageToContainerOffset(
                                activeMask.centerX,
                                activeMask.centerY,
                                size.width,
                                size.height,
                                displayedBmp.width,
                                displayedBmp.height
                            )
                            if (activeMask.isRadial) {
                                val rPx = activeMask.radius * minOf(fitted.width, fitted.height) * 0.5f
                                drawCircle(
                                    color = SapphireBlue.copy(alpha = 0.8f),
                                    radius = rPx.coerceAtLeast(18.dp.toPx()),
                                    center = center,
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            } else {
                                drawLine(
                                    color = SapphireBlue.copy(alpha = 0.85f),
                                    start = Offset(fitted.left, center.y),
                                    end = Offset(fitted.right, center.y),
                                    strokeWidth = 1.6.dp.toPx()
                                )
                            }
                            drawCircle(color = AmberPro, radius = 5.dp.toPx(), center = center)
                        }
                    }
                }

                // Spot Retouch markers aligned to fitted image coordinates
                if (spotTapActive && uiState.adjustments.spotRetouches.isNotEmpty() && !uiState.showBeforeOriginal) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        uiState.adjustments.spotRetouches.forEach { spot ->
                            val pt = ImageCoordinateUtils.normalizedImageToContainerOffset(
                                spot.x, spot.y, size.width, size.height, displayedBmp.width, displayedBmp.height
                            )
                            val c = if (spot.isRedEye) CrimsonAlert else SapphireBlue
                            drawCircle(
                                color = c,
                                radius = 10.dp.toPx(),
                                center = pt,
                                style = Stroke(width = 1.6.dp.toPx())
                            )
                            drawCircle(color = c, radius = 2.dp.toPx(), center = pt)
                        }
                    }
                }

                // Top-left & Top-right Darkroom Telemetry Pills
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProTelemetryPill(
                        label = if (uiState.showBeforeOriginal) "VISTA" else "MOTOR 16-BIT",
                        value = if (uiState.showBeforeOriginal) "ORIGINAL" else "EDITADO",
                        dotColor = if (uiState.showBeforeOriginal) AmberPro else EmeraldFocus,
                        accentColor = if (uiState.showBeforeOriginal) AmberPro else SapphireBlue
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (uiState.undoStack.isNotEmpty()) {
                            ProTelemetryPill(
                                label = "HIST",
                                value = "${uiState.undoStack.size}",
                                accentColor = Color.White
                            )
                        }
                        ProTelemetryPill(
                            label = "RES",
                            value = "${displayedBmp.width}×${displayedBmp.height}",
                            accentColor = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(24.dp)
                        .background(PanelGlassStrong, RoundedCornerShape(20.dp))
                        .border(0.85.dp, BezelHairline, RoundedCornerShape(20.dp))
                        .padding(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .background(ElectricViolet.copy(alpha = 0.16f), CircleShape)
                            .border(1.dp, ElectricViolet.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.FilterVintage, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(32.dp))
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("LABORATORIO NO DESTRUCTIVO", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, letterSpacing = 1.sp), color = SapphireBlue)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Editor Fotográfico Pro", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Curvas RGB por canal, mezclador HSL de 8 bandas, LUTs .cube, máscaras radiales y retoque puntual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    ProStudioButton(
                        text = "Cargar Fotografía",
                        icon = Icons.Default.AddPhotoAlternate,
                        isPrimary = true,
                        onClick = { singlePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (uiState.isRendering) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .background(PanelGlassStrong, CircleShape)
                        .border(0.75.dp, BezelHairline, CircleShape)
                        .padding(6.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = SapphireBlue)
                }
            }

            (uiState.errorMessage ?: uiState.statusMessage)?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .background(if (uiState.errorMessage != null) CrimsonAlert else PanelGlassStrong, RoundedCornerShape(10.dp))
                        .border(0.75.dp, BezelHairline, RoundedCornerShape(10.dp))
                        .clickable { viewModel.clearNotices() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Studio Tool Dock Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorTab.entries.forEach { tab ->
                ProHardwarePill(
                    label = tab.label,
                    icon = tab.icon,
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("editor_tab_${tab.name.lowercase()}")
                )
            }
        }

        // Active Tool Control Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(255.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val adj = uiState.adjustments
            val commitSlider = { viewModel.commitSliderUndoCheckpoint() }

            when (activeTab) {
                EditorTab.FILTERS -> {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterCategory.entries.forEach { cat ->
                            ProHardwarePill(
                                label = cat.label,
                                selected = uiState.selectedFilterCategory == cat,
                                onClick = { viewModel.selectFilterCategory(cat) },
                                accentColor = SapphireBlue
                            )
                        }
                    }
                    val shown = uiState.allFilters.filter {
                        when (uiState.selectedFilterCategory) {
                            FilterCategory.ALL -> true
                            FilterCategory.FAVORITES -> it.isFavorite
                            else -> it.category == uiState.selectedFilterCategory
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProHardwarePill(
                            label = "Sin filtro",
                            selected = adj.activeFilterId == null,
                            onClick = { viewModel.updateAdjustments { it.copy(activeFilterId = null) } },
                            accentColor = SapphireBlue
                        )
                        shown.forEach { f ->
                            val selected = adj.activeFilterId == f.id
                            val swatchColor = when {
                                f.isMonochrome -> Color(0xFF94A3B8)
                                f.temperature > 0.1f -> Color(0xFFF59E0B)
                                f.temperature < -0.1f -> Color(0xFF38BDF8)
                                else -> ElectricViolet
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) ElectricViolet.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface
                                    )
                                    .border(
                                        if (selected) 1.2.dp else 0.75.dp,
                                        if (selected) ElectricViolet else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.updateAdjustments { it.copy(activeFilterId = f.id) }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(swatchColor, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    f.name,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Icon(
                                    imageVector = if (f.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favorito",
                                    tint = if (f.isFavorite) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp).clickable { viewModel.toggleFilterFavorite(f.id) }
                                )
                            }
                        }
                    }
                    ProTactileSlider(
                        label = "Intensidad de Filtro / LUT",
                        value = adj.activeFilterIntensity,
                        valueRange = 0f..1f,
                        neutralValue = 1f,
                        valueFormatter = { "${(it * 100).roundToInt()}%" },
                        accentColor = ElectricViolet,
                        onDarkCanvas = false,
                        onValueChange = { v -> viewModel.updateAdjustments(pushUndo = false) { it.copy(activeFilterIntensity = v) } },
                        onValueChangeFinished = commitSlider
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        ProStudioButton(
                            text = "Guardar preset propio",
                            onClick = { showSaveCustomFilterDialog = true }
                        )
                        ProStudioButton(
                            text = uiState.loadedCubeLutName ?: "Importar LUT .cube",
                            onClick = { cubeLutPicker.launch(arrayOf("*/*")) }
                        )
                        if (uiState.loadedCubeLut != null) {
                            ProStudioButton(
                                text = "Quitar LUT",
                                isDanger = true,
                                onClick = { viewModel.clearCubeLut() }
                            )
                        }
                    }
                }

                EditorTab.BASIC -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorSliderKicker("EXPOSICIÓN Y RANGO DINÁMICO")
                        ProStudioButton(
                            text = "Auto Tono Pro",
                            icon = Icons.Default.AutoAwesome,
                            isPrimary = true,
                            onClick = { viewModel.applyAutoTone() }
                        )
                    }
                    EditorSliderRow("Exposición", adj.exposure, -2f..2f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(exposure = v) } }
                    EditorSliderRow("Brillo", adj.brightness, -0.5f..0.5f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(brightness = v) } }
                    EditorSliderRow("Contraste", adj.contrast, 0.5f..1.8f, 1f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(contrast = v) } }
                    EditorSliderRow("Luces", adj.highlights, -1f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(highlights = v) } }
                    EditorSliderRow("Sombras", adj.shadows, -1f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(shadows = v) } }
                    EditorSliderRow("Blancos", adj.whites, -1f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(whites = v) } }
                    EditorSliderRow("Negros", adj.blacks, -1f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(blacks = v) } }

                    EditorSliderKicker("COLOR Y TEMPERATURA")
                    EditorSliderRow("Saturación", adj.saturation, 0f..2f, 1f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(saturation = v) } }
                    EditorSliderRow("Vibración", adj.vibrance, -1f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(vibrance = v) } }
                    ProTactileSlider(
                        label = "Temperatura",
                        value = adj.temperature,
                        valueRange = -1f..1f,
                        neutralValue = 0f,
                        accentColor = AmberPro,
                        trackGradient = listOf(Color(0xFF38BDF8), Color(0xFFE2E8F0), Color(0xFFF59E0B)),
                        onDarkCanvas = false,
                        onValueChange = { v -> viewModel.updateAdjustments(false) { it.copy(temperature = v) } },
                        onValueChangeFinished = commitSlider
                    )
                    EditorSliderRow("Matiz", adj.tint, -1f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(tint = v) } }

                    EditorSliderKicker("BALANCE DE COLOR RGB")
                    EditorSliderRow("Cian ↔ Rojo", adj.colorBalanceCyanRed, -0.4f..0.4f, 0f, commitSlider, CrimsonAlert) { v -> viewModel.updateAdjustments(false) { it.copy(colorBalanceCyanRed = v) } }
                    EditorSliderRow("Magenta ↔ Verde", adj.colorBalanceMagentaGreen, -0.4f..0.4f, 0f, commitSlider, EmeraldFocus) { v -> viewModel.updateAdjustments(false) { it.copy(colorBalanceMagentaGreen = v) } }
                    EditorSliderRow("Amarillo ↔ Azul", adj.colorBalanceYellowBlue, -0.4f..0.4f, 0f, commitSlider, SapphireBlue) { v -> viewModel.updateAdjustments(false) { it.copy(colorBalanceYellowBlue = v) } }

                    EditorSliderKicker("DETALLE, ÓPTICA Y PELÍCULA")
                    EditorSliderRow("Nitidez", adj.sharpness, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(sharpness = v) } }
                    EditorSliderRow("Claridad", adj.clarity, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(clarity = v) } }
                    EditorSliderRow("Textura", adj.texture, -0.5f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(texture = v) } }
                    EditorSliderRow("Dehaze", adj.dehaze, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(dehaze = v) } }
                    EditorSliderRow("Viñeta", adj.vignette, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(vignette = v) } }
                    EditorSliderRow("Grano", adj.grain, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(grain = v) } }
                    EditorSliderRow("Desenfoque", adj.blur, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(blur = v) } }
                    EditorSliderRow("Reducción ruido", adj.noiseReduction, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(noiseReduction = v) } }
                }

                EditorTab.ADVANCED -> {
                    EditorSliderKicker("CURVA TONAL EN VIVO (RGB + CANALES)")
                    LiveToneCurveVisualizer(
                        rgbMidY = adj.rgbCurveMidY,
                        redMidY = adj.redCurveMidY,
                        greenMidY = adj.greenCurveMidY,
                        blueMidY = adj.blueCurveMidY
                    )
                    EditorSliderRow("Curva RGB", adj.rgbCurveMidY, 0.15f..0.85f, 0.5f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(rgbCurveMidY = v) } }
                    EditorSliderRow("Canal Rojo", adj.redCurveMidY, 0.15f..0.85f, 0.5f, commitSlider, CrimsonAlert) { v -> viewModel.updateAdjustments(false) { it.copy(redCurveMidY = v) } }
                    EditorSliderRow("Canal Verde", adj.greenCurveMidY, 0.15f..0.85f, 0.5f, commitSlider, EmeraldFocus) { v -> viewModel.updateAdjustments(false) { it.copy(greenCurveMidY = v) } }
                    EditorSliderRow("Canal Azul", adj.blueCurveMidY, 0.15f..0.85f, 0.5f, commitSlider, SapphireBlue) { v -> viewModel.updateAdjustments(false) { it.copy(blueCurveMidY = v) } }

                    EditorSliderKicker("TONALIDAD DIVIDIDA (COLOR GRADING)")
                    val hueSpectrum = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                    ProTactileSlider(
                        label = "Tono Sombras",
                        value = adj.splitShadowHue,
                        valueRange = 0f..360f,
                        neutralValue = 210f,
                        valueFormatter = { "${it.roundToInt()}°" },
                        trackGradient = hueSpectrum,
                        onDarkCanvas = false,
                        onValueChange = { v -> viewModel.updateAdjustments(false) { it.copy(splitShadowHue = v) } },
                        onValueChangeFinished = commitSlider
                    )
                    EditorSliderRow("Int. Sombras", adj.splitShadowSat, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(splitShadowSat = v) } }
                    ProTactileSlider(
                        label = "Tono Luces",
                        value = adj.splitHighlightHue,
                        valueRange = 0f..360f,
                        neutralValue = 40f,
                        valueFormatter = { "${it.roundToInt()}°" },
                        trackGradient = hueSpectrum,
                        onDarkCanvas = false,
                        onValueChange = { v -> viewModel.updateAdjustments(false) { it.copy(splitHighlightHue = v) } },
                        onValueChangeFinished = commitSlider
                    )
                    EditorSliderRow("Int. Luces", adj.splitHighlightSat, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(splitHighlightSat = v) } }

                    EditorSliderKicker("MEZCLADOR HSL (8 BANDAS ESPECTRALES)")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val bandColors = listOf(
                            Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFEAB308), Color(0xFF22C55E),
                            Color(0xFF06B6D4), Color(0xFF3B82F6), Color(0xFF8B5CF6), Color(0xFFEC4899)
                        )
                        adj.hslBands.forEachIndexed { idx, band ->
                            ProHardwarePill(
                                label = band.bandName,
                                selected = selectedHslBandIndex == idx,
                                onClick = { selectedHslBandIndex = idx },
                                accentColor = bandColors.getOrElse(idx) { ElectricViolet }
                            )
                        }
                    }
                    adj.hslBands.getOrNull(selectedHslBandIndex)?.let { band ->
                        EditorSliderRow("Tono (${band.bandName})", band.hueShift, -1f..1f, 0f, commitSlider) { v ->
                            viewModel.updateHslBand(selectedHslBandIndex, v, band.saturation, band.luminance)
                        }
                        EditorSliderRow("Saturación", band.saturation, -1f..1f, 0f, commitSlider) { v ->
                            viewModel.updateHslBand(selectedHslBandIndex, band.hueShift, v, band.luminance)
                        }
                        EditorSliderRow("Luminancia", band.luminance, -1f..1f, 0f, commitSlider) { v ->
                            viewModel.updateHslBand(selectedHslBandIndex, band.hueShift, band.saturation, v)
                        }
                    }

                    EditorSliderKicker("MÁSCARAS LOCALES (${adj.localMasks.size}) · TOCA EL VISOR PARA MOVER")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        ProStudioButton(text = "+ Máscara Radial", onClick = { viewModel.addLocalMask(isRadial = true) })
                        ProStudioButton(text = "+ Gradiente Lineal", onClick = { viewModel.addLocalMask(isRadial = false) })
                        if (adj.localMasks.isNotEmpty()) {
                            ProStudioButton(text = "Limpiar máscaras", isDanger = true, onClick = { viewModel.clearLocalMasks() })
                        }
                    }
                    adj.localMasks.forEachIndexed { mIdx, mask ->
                        val isFocusedMask = mask.id == selectedMaskId
                        ProInstrumentCard(
                            title = if (mask.isRadial) "Máscara Radial #${mIdx + 1}" else "Gradiente Lineal #${mIdx + 1}",
                            accentColor = if (isFocusedMask) AmberPro else SapphireBlue,
                            rightBadge = if (isFocusedMask) "ACTIVA" else "LOCAL"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProHardwarePill(
                                    label = if (isFocusedMask) "Colocando en visor" else "Seleccionar en visor",
                                    selected = isFocusedMask,
                                    onClick = { selectedMaskId = mask.id },
                                    accentColor = AmberPro
                                )
                                IconButton(onClick = { viewModel.removeLocalMask(mask.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Eliminar máscara", modifier = Modifier.size(16.dp))
                                }
                            }
                            EditorSliderRow("Exp. local", mask.exposure, -1f..1f, 0f, commitSlider) { v ->
                                viewModel.updateLocalMask(mask.id, v, mask.saturation)
                            }
                            EditorSliderRow("Sat. local", mask.saturation, -1f..1f, 0f, commitSlider) { v ->
                                viewModel.updateLocalMask(mask.id, mask.exposure, v)
                            }
                            EditorSliderRow("Claridad local", mask.clarity, -0.5f..1f, 0f, commitSlider) { v ->
                                viewModel.updateLocalMask(mask.id, mask.exposure, mask.saturation, clarity = v)
                            }
                            EditorSliderRow("Alcance / Radio", mask.radius, 0.1f..0.8f, 0.35f, commitSlider) { v ->
                                viewModel.updateLocalMask(mask.id, mask.exposure, mask.saturation, radius = v)
                            }
                            EditorSliderRow("Posición X", mask.centerX, 0.05f..0.95f, 0.5f, commitSlider) { v ->
                                viewModel.updateLocalMask(mask.id, mask.exposure, mask.saturation, centerX = v)
                            }
                            EditorSliderRow("Posición Y", mask.centerY, 0.05f..0.95f, 0.5f, commitSlider) { v ->
                                viewModel.updateLocalMask(mask.id, mask.exposure, mask.saturation, centerY = v)
                            }
                        }
                    }
                }

                EditorTab.GEOMETRY -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        ProStudioButton(
                            text = "Girar 90°",
                            icon = Icons.Default.Rotate90DegreesCw,
                            onClick = { viewModel.updateAdjustments { it.copy(rotation90Steps = (it.rotation90Steps + 1) % 4) } }
                        )
                        ProStudioButton(
                            text = "Voltear H",
                            icon = Icons.Default.Flip,
                            onClick = { viewModel.updateAdjustments { it.copy(flipHorizontal = !it.flipHorizontal) } }
                        )
                        ProStudioButton(
                            text = "Voltear V",
                            icon = Icons.Default.Flip,
                            onClick = { viewModel.updateAdjustments { it.copy(flipVertical = !it.flipVertical) } }
                        )
                    }
                    ProTactileSlider(
                        label = "Enderezar Horizonte",
                        value = adj.straightenDegrees,
                        valueRange = -15f..15f,
                        neutralValue = 0f,
                        valueFormatter = { String.format(Locale.US, "%+.1f°", it) },
                        accentColor = AmberPro,
                        onDarkCanvas = false,
                        onValueChange = { v -> viewModel.updateAdjustments(false) { it.copy(straightenDegrees = v) } },
                        onValueChangeFinished = commitSlider
                    )
                    EditorSliderRow("Perspectiva Vertical", adj.perspectiveVertical, -0.35f..0.35f, 0f, commitSlider) { v ->
                        viewModel.updateAdjustments(false) { it.copy(perspectiveVertical = v) }
                    }
                    EditorSliderRow("Corrección de Lente (Barril/Cojín)", adj.lensDistortion, -0.35f..0.35f, 0f, commitSlider, SapphireBlue) { v ->
                        viewModel.updateAdjustments(false) { it.copy(lensDistortion = v) }
                    }
                    EditorSliderKicker("PROPORCIÓN DE RECORTE")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(
                            "Libre" to null,
                            "1:1" to 1f,
                            "4:5" to 4f / 5f,
                            "4:3" to 4f / 3f,
                            "3:2" to 1.5f,
                            "16:9" to 16f / 9f,
                            "9:16" to 9f / 16f,
                            "21:9" to 21f / 9f
                        ).forEach { (lbl, r) ->
                            ProHardwarePill(
                                label = lbl,
                                selected = adj.cropAspectRatio == r,
                                onClick = { viewModel.updateAdjustments { it.copy(cropAspectRatio = r) } },
                                accentColor = AmberPro
                            )
                        }
                    }
                }

                EditorTab.RETOUCH -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        ProHardwarePill(
                            label = "Quitar imperfección",
                            badgeText = "${adj.spotRetouches.count { !it.isRedEye }}",
                            selected = isSpotHealMode,
                            onClick = { isSpotHealMode = !isSpotHealMode; isRedEyeMode = false },
                            accentColor = SapphireBlue
                        )
                        ProHardwarePill(
                            label = "Ojos rojos",
                            badgeText = "${adj.spotRetouches.count { it.isRedEye }}",
                            selected = isRedEyeMode,
                            onClick = { isRedEyeMode = !isRedEyeMode; isSpotHealMode = false },
                            accentColor = CrimsonAlert
                        )
                        if (adj.spotRetouches.isNotEmpty()) {
                            ProStudioButton(text = "Deshacer punto", onClick = { viewModel.removeLastSpotRetouch() })
                        }
                    }
                    EditorSliderRow("Suavizado piel", adj.skinSmoothing, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(skinSmoothing = v) } }
                    EditorSliderRow("Luz facial", adj.faceLighting, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(faceLighting = v) } }
                    EditorSliderRow("Bokeh retrato", adj.portraitBokeh, 0f..1f, 0f, commitSlider) { v -> viewModel.updateAdjustments(false) { it.copy(portraitBokeh = v) } }

                    EditorSliderKicker("ESTUDIO DE FONDO")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        BackgroundStudioEffect.entries.forEach { bg ->
                            ProHardwarePill(
                                label = bg.label,
                                selected = adj.backgroundEffect == bg,
                                onClick = { viewModel.updateAdjustments { it.copy(backgroundEffect = bg) } },
                                accentColor = ElectricViolet
                            )
                        }
                    }
                }

                EditorTab.COMPOSITION -> {
                    EditorSliderKicker("MARCOS DE GALERÍA Y CINE")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        FrameStyle.entries.forEach { frame ->
                            ProHardwarePill(
                                label = frame.label,
                                selected = adj.frameStyle == frame,
                                onClick = { viewModel.updateAdjustments { it.copy(frameStyle = frame) } },
                                accentColor = AmberPro
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        ProStudioButton(text = "+ Añadir Texto", onClick = { showTextDialog = true })
                        if (adj.textOverlays.isNotEmpty()) {
                            ProStudioButton(text = "Quitar texto", icon = Icons.Default.Delete, isDanger = true, onClick = { viewModel.removeLastTextOverlay() })
                        }
                        ProStudioButton(
                            text = if (adj.watermarkText.isBlank()) "+ Marca de agua" else "Quitar marca",
                            onClick = {
                                viewModel.updateAdjustments {
                                    it.copy(watermarkText = if (it.watermarkText.isBlank()) appSettings.watermarkText else "")
                                }
                            }
                        )
                        ProStudioButton(
                            text = "Crear Collage (2-4)",
                            onClick = { collagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        )
                    }
                    EditorSliderKicker("CAPAS Y FUSIÓN DE IMÁGENES")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        BlendLayerMode.entries.forEach { mode ->
                            ProHardwarePill(
                                label = mode.label,
                                selected = selectedBlendMode == mode,
                                onClick = { selectedBlendMode = mode },
                                accentColor = ElectricViolet
                            )
                        }
                    }
                    ProTactileSlider(
                        label = "Opacidad de Capa",
                        value = selectedBlendAlpha,
                        valueRange = 0.1f..1f,
                        neutralValue = 0.55f,
                        valueFormatter = { "${(it * 100).roundToInt()}%" },
                        accentColor = ElectricViolet,
                        onDarkCanvas = false,
                        onValueChange = { selectedBlendAlpha = it }
                    )
                    ProStudioButton(
                        text = "Superponer Imagen (${selectedBlendMode.label})",
                        icon = Icons.Default.Layers,
                        isPrimary = true,
                        onClick = { blendPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showSaveCustomFilterDialog) {
        AlertDialog(
            onDismissRequest = { showSaveCustomFilterDialog = false },
            title = { Text("Guardar filtro personalizado") },
            text = {
                OutlinedTextField(
                    value = customFilterName,
                    onValueChange = { customFilterName = it },
                    label = { Text("Nombre del filtro") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveCurrentAsCustomFilter(customFilterName)
                    customFilterName = ""
                    showSaveCustomFilterDialog = false
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { showSaveCustomFilterDialog = false }) { Text("Cancelar") } }
        )
    }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Añadir texto a la foto") },
            text = {
                OutlinedTextField(
                    value = overlayTextInput,
                    onValueChange = { overlayTextInput = it },
                    label = { Text("Texto") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addTextOverlay(overlayTextInput)
                    overlayTextInput = ""
                    showTextDialog = false
                }) { Text("Añadir") }
            },
            dismissButton = { TextButton(onClick = { showTextDialog = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun EditorSliderKicker(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = JetBrainsMonoFamily,
            letterSpacing = 0.9.sp
        ),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 10.sp,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun EditorSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    neutralValue: Float,
    onCommitUndo: () -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
    onValueChange: (Float) -> Unit
) {
    ProTactileSlider(
        label = label,
        value = value,
        valueRange = range,
        neutralValue = neutralValue,
        valueFormatter = { String.format(Locale.US, "%.2f", it) },
        accentColor = accentColor,
        onDarkCanvas = false,
        onValueChange = onValueChange,
        onValueChangeFinished = onCommitUndo
    )
}

@Composable
private fun LiveToneCurveVisualizer(
    rgbMidY: Float,
    redMidY: Float,
    greenMidY: Float,
    blueMidY: Float
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0D14))
            .border(0.8.dp, BezelHairline, RoundedCornerShape(12.dp))
            .padding(6.dp)
    ) {
        val w = size.width
        val h = size.height
        // Calibration grid
        listOf(0.25f, 0.5f, 0.75f).forEach { f ->
            drawLine(Color.White.copy(alpha = 0.08f), Offset(w * f, 0f), Offset(w * f, h), 0.8.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, h * f), Offset(w, h * f), 0.8.dp.toPx())
        }
        // Linear diagonal baseline
        drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, h), Offset(w, 0f), 1.dp.toPx())

        drawBezierMidCurve(redMidY, Color(0x99EF4444), w, h, 1.5.dp.toPx())
        drawBezierMidCurve(greenMidY, Color(0x9910B981), w, h, 1.5.dp.toPx())
        drawBezierMidCurve(blueMidY, Color(0x9938BDF8), w, h, 1.5.dp.toPx())
        drawBezierMidCurve(rgbMidY, Color.White, w, h, 2.2.dp.toPx())
    }
}

private fun DrawScope.drawBezierMidCurve(
    midY: Float,
    color: Color,
    w: Float,
    h: Float,
    strokeWidth: Float
) {
    val ctrlY = h - (midY.coerceIn(0.05f, 0.95f) * h)
    val path = Path().apply {
        moveTo(0f, h)
        quadraticTo(w * 0.5f, ctrlY, w, 0f)
    }
    drawPath(path = path, color = color, style = Stroke(width = strokeWidth))
}
