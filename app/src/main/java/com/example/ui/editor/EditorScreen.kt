package com.example.ui.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.OutputImageFormat
import com.example.data.local.preferences.LuminaAppSettings
import com.example.domain.model.BackgroundStudioEffect
import com.example.domain.model.FilterCategory
import com.example.domain.model.FrameStyle
import com.example.editor.EditorViewModel
import com.example.ui.theme.AmberPro
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PanelGlass
import com.example.ui.theme.SapphireBlue
import kotlin.math.roundToInt

private enum class EditorTab(val label: String) {
    FILTERS("Filtros"),
    BASIC("Ajustes"),
    ADVANCED("Curvas/HSL"),
    GEOMETRY("Geometría"),
    RETOUCH("Retoque"),
    COMPOSITION("Componer")
}

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    appSettings: LuminaAppSettings,
    onOpenAiStudioWithUri: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(EditorTab.FILTERS) }
    var showSaveCustomFilterDialog by remember { mutableStateOf(false) }
    var customFilterName by remember { mutableStateOf("") }
    var showTextDialog by remember { mutableStateOf(false) }
    var overlayTextInput by remember { mutableStateOf("") }
    var showExportMenu by remember { mutableStateOf(false) }
    var isSpotHealMode by remember { mutableStateOf(false) }
    var isRedEyeMode by remember { mutableStateOf(false) }
    var previewW by remember { mutableFloatStateOf(1f) }
    var previewH by remember { mutableFloatStateOf(1f) }

    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.loadImage(it) } }

    val collagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris -> if (uris.isNotEmpty()) viewModel.buildCollageFromUris(uris) }

    val blendPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.blendWithOverlayUri(it) } }

    val cubeLutPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importCubeLut(it) } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { singlePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.testTag("editor_pick_photo_button")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Abrir foto")
                }
                IconButton(
                    onClick = { viewModel.undo() },
                    enabled = uiState.undoStack.isNotEmpty(),
                    modifier = Modifier.testTag("editor_undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Deshacer")
                }
                IconButton(
                    onClick = { viewModel.redo() },
                    enabled = uiState.redoStack.isNotEmpty(),
                    modifier = Modifier.testTag("editor_redo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Rehacer")
                }
                IconButton(
                    onClick = { viewModel.resetToOriginal() },
                    enabled = uiState.previewSourceBitmap != null,
                    modifier = Modifier.testTag("editor_restore_original_button")
                ) {
                    Icon(Icons.Default.Restore, contentDescription = "Recuperar original")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { viewModel.setBeforeComparison(!uiState.showBeforeOriginal) },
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
                    Button(
                        onClick = { showExportMenu = true },
                        enabled = uiState.previewSourceBitmap != null,
                        modifier = Modifier.testTag("editor_export_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Exportar", fontSize = 12.sp)
                    }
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

        // Canvas Preview Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ObsidianBlack)
                .onSizeChanged {
                    previewW = it.width.toFloat().coerceAtLeast(1f)
                    previewH = it.height.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(isSpotHealMode, isRedEyeMode) {
                    detectTapGestures { offset ->
                        if (isSpotHealMode || isRedEyeMode) {
                            viewModel.addSpotRetouch(offset.x / previewW, offset.y / previewH, isRedEyeMode)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val bmp = if (uiState.showBeforeOriginal) uiState.previewSourceBitmap else uiState.renderedPreviewBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Vista previa de edición",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .background(PanelGlass, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (uiState.showBeforeOriginal) "ORIGINAL (ANTES)" else "EDITADO (DESPUÉS)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.showBeforeOriginal) AmberPro else SapphireBlue
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Default.FilterVintage, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Editor Fotográfico No Destructivo", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Selecciona una foto de tu galería o captura una desde la cámara para editar curvas, HSL, filtros y retoques.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { singlePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    ) {
                        Text("Seleccionar Fotografía")
                    }
                }
            }

            if (uiState.isRendering) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(24.dp), strokeWidth = 2.5.dp)
            }

            (uiState.errorMessage ?: uiState.statusMessage)?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .background(if (uiState.errorMessage != null) CrimsonAlert else PanelGlass, RoundedCornerShape(10.dp))
                        .clickable { viewModel.clearNotices() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Tool Category Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label, fontSize = 12.sp) },
                    modifier = Modifier.testTag("editor_tab_${tab.name.lowercase()}")
                )
            }
        }

        // Active Tool Control Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(235.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val adj = uiState.adjustments
            when (activeTab) {
                EditorTab.FILTERS -> {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = uiState.selectedFilterCategory == cat,
                                onClick = { viewModel.selectFilterCategory(cat) },
                                label = { Text(cat.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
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
                        FilterChip(
                            selected = adj.activeFilterId == null,
                            onClick = { viewModel.updateAdjustments { it.copy(activeFilterId = null) } },
                            label = { Text("Sin filtro", fontSize = 11.sp) }
                        )
                        shown.forEach { f ->
                            val selected = adj.activeFilterId == f.id
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .background(
                                        if (selected) ElectricViolet.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .border(1.dp, if (selected) ElectricViolet else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable {
                                        viewModel.updateAdjustments { it.copy(activeFilterId = f.id) }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(f.name, style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = if (f.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favorito",
                                    tint = if (f.isFavorite) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp).clickable { viewModel.toggleFilterFavorite(f.id) }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    EditorSliderRow("Intensidad", adj.activeFilterIntensity, 0f..1f) { v ->
                        viewModel.updateAdjustments(pushUndo = false) { it.copy(activeFilterIntensity = v) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showSaveCustomFilterDialog = true }) {
                            Text("Guardar filtro propio", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { cubeLutPicker.launch(arrayOf("*/*")) }) {
                            Text(uiState.loadedCubeLutName ?: "Importar LUT .cube", fontSize = 11.sp)
                        }
                    }
                }

                EditorTab.BASIC -> {
                    EditorSliderRow("Exposición", adj.exposure, -2f..2f) { v -> viewModel.updateAdjustments(false) { it.copy(exposure = v) } }
                    EditorSliderRow("Brillo", adj.brightness, -0.5f..0.5f) { v -> viewModel.updateAdjustments(false) { it.copy(brightness = v) } }
                    EditorSliderRow("Contraste", adj.contrast, 0.5f..1.8f) { v -> viewModel.updateAdjustments(false) { it.copy(contrast = v) } }
                    EditorSliderRow("Saturación", adj.saturation, 0f..2f) { v -> viewModel.updateAdjustments(false) { it.copy(saturation = v) } }
                    EditorSliderRow("Vibración", adj.vibrance, -1f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(vibrance = v) } }
                    EditorSliderRow("Temperatura", adj.temperature, -1f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(temperature = v) } }
                    EditorSliderRow("Matiz", adj.tint, -1f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(tint = v) } }
                    EditorSliderRow("Luces", adj.highlights, -1f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(highlights = v) } }
                    EditorSliderRow("Sombras", adj.shadows, -1f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(shadows = v) } }
                    EditorSliderRow("Blancos", adj.whites, -1f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(whites = v) } }
                    EditorSliderRow("Negros", adj.blacks, -1f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(blacks = v) } }
                    EditorSliderRow("Nitidez", adj.sharpness, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(sharpness = v) } }
                    EditorSliderRow("Claridad", adj.clarity, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(clarity = v) } }
                    EditorSliderRow("Textura", adj.texture, -0.5f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(texture = v) } }
                    EditorSliderRow("Dehaze", adj.dehaze, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(dehaze = v) } }
                    EditorSliderRow("Viñeta", adj.vignette, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(vignette = v) } }
                    EditorSliderRow("Grano", adj.grain, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(grain = v) } }
                    EditorSliderRow("Desenfoque", adj.blur, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(blur = v) } }
                    EditorSliderRow("Reducción ruido", adj.noiseReduction, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(noiseReduction = v) } }
                }

                EditorTab.ADVANCED -> {
                    Text("Curvas RGB y por Canal", style = MaterialTheme.typography.titleMedium)
                    EditorSliderRow("Curva RGB", adj.rgbCurveMidY, 0.15f..0.85f) { v -> viewModel.updateAdjustments(false) { it.copy(rgbCurveMidY = v) } }
                    EditorSliderRow("Canal Rojo", adj.redCurveMidY, 0.15f..0.85f) { v -> viewModel.updateAdjustments(false) { it.copy(redCurveMidY = v) } }
                    EditorSliderRow("Canal Verde", adj.greenCurveMidY, 0.15f..0.85f) { v -> viewModel.updateAdjustments(false) { it.copy(greenCurveMidY = v) } }
                    EditorSliderRow("Canal Azul", adj.blueCurveMidY, 0.15f..0.85f) { v -> viewModel.updateAdjustments(false) { it.copy(blueCurveMidY = v) } }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Tonalidad Dividida", style = MaterialTheme.typography.titleMedium)
                    EditorSliderRow("Tono Sombras", adj.splitShadowHue, 0f..360f) { v -> viewModel.updateAdjustments(false) { it.copy(splitShadowHue = v) } }
                    EditorSliderRow("Int. Sombras", adj.splitShadowSat, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(splitShadowSat = v) } }
                    EditorSliderRow("Tono Luces", adj.splitHighlightHue, 0f..360f) { v -> viewModel.updateAdjustments(false) { it.copy(splitHighlightHue = v) } }
                    EditorSliderRow("Int. Luces", adj.splitHighlightSat, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(splitHighlightSat = v) } }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Mezclador HSL (8 bandas)", style = MaterialTheme.typography.titleMedium)
                    adj.hslBands.forEachIndexed { idx, band ->
                        Text(band.bandName, style = MaterialTheme.typography.labelSmall, color = SapphireBlue)
                        EditorSliderRow("Sat ${band.bandName}", band.saturation, -1f..1f) { v ->
                            viewModel.updateAdjustments(false) { cur ->
                                cur.copy(hslBands = cur.hslBands.mapIndexed { i, b -> if (i == idx) b.copy(saturation = v) else b })
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.addLocalMask(isRadial = true) }) {
                            Text("+ Máscara Radial (${adj.localMasks.size})", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { viewModel.addLocalMask(isRadial = false) }) {
                            Text("+ Gradiente Lineal", fontSize = 11.sp)
                        }
                    }
                }

                EditorTab.GEOMETRY -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        OutlinedButton(onClick = { viewModel.updateAdjustments { it.copy(rotation90Steps = (it.rotation90Steps + 1) % 4) } }) {
                            Text("Girar 90°")
                        }
                        OutlinedButton(onClick = { viewModel.updateAdjustments { it.copy(flipHorizontal = !it.flipHorizontal) } }) {
                            Text("Voltear H")
                        }
                        OutlinedButton(onClick = { viewModel.updateAdjustments { it.copy(flipVertical = !it.flipVertical) } }) {
                            Text("Voltear V")
                        }
                    }
                    EditorSliderRow("Enderezar", adj.straightenDegrees, -15f..15f) { v -> viewModel.updateAdjustments(false) { it.copy(straightenDegrees = v) } }
                    EditorSliderRow("Perspectiva", adj.perspectiveVertical, -0.35f..0.35f) { v -> viewModel.updateAdjustments(false) { it.copy(perspectiveVertical = v) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf("Libre" to null, "1:1" to 1f, "4:3" to 4f / 3f, "16:9" to 16f / 9f, "3:2" to 1.5f).forEach { (lbl, r) ->
                            FilterChip(
                                selected = adj.cropAspectRatio == r,
                                onClick = { viewModel.updateAdjustments { it.copy(cropAspectRatio = r) } },
                                label = { Text(lbl, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                EditorTab.RETOUCH -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        FilterChip(
                            selected = isSpotHealMode,
                            onClick = { isSpotHealMode = !isSpotHealMode; isRedEyeMode = false },
                            label = { Text("Tocar: Quitar imperfección (${adj.spotRetouches.count { !it.isRedEye }})", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = isRedEyeMode,
                            onClick = { isRedEyeMode = !isRedEyeMode; isSpotHealMode = false },
                            label = { Text("Tocar: Ojos rojos (${adj.spotRetouches.count { it.isRedEye }})", fontSize = 11.sp) }
                        )
                    }
                    EditorSliderRow("Suavizado piel", adj.skinSmoothing, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(skinSmoothing = v) } }
                    EditorSliderRow("Luz facial", adj.faceLighting, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(faceLighting = v) } }
                    EditorSliderRow("Bokeh retrato", adj.portraitBokeh, 0f..1f) { v -> viewModel.updateAdjustments(false) { it.copy(portraitBokeh = v) } }

                    Text("Estudio de fondo", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        BackgroundStudioEffect.entries.forEach { bg ->
                            FilterChip(
                                selected = adj.backgroundEffect == bg,
                                onClick = { viewModel.updateAdjustments { it.copy(backgroundEffect = bg) } },
                                label = { Text(bg.label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                EditorTab.COMPOSITION -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        FrameStyle.entries.forEach { frame ->
                            FilterChip(
                                selected = adj.frameStyle == frame,
                                onClick = { viewModel.updateAdjustments { it.copy(frameStyle = frame) } },
                                label = { Text(frame.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        OutlinedButton(onClick = { showTextDialog = true }) { Text("+ Añadir Texto") }
                        OutlinedButton(onClick = {
                            viewModel.updateAdjustments {
                                it.copy(watermarkText = if (it.watermarkText.isBlank()) appSettings.watermarkText else "")
                            }
                        }) {
                            Text(if (adj.watermarkText.isBlank()) "+ Marca de agua" else "Quitar marca")
                        }
                        OutlinedButton(onClick = {
                            collagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text("Crear Collage (2-4)") }
                        OutlinedButton(onClick = {
                            blendPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text("Combinar imagen") }
                    }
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
private fun EditorSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(108.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = String.format("%.2f", value),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(42.dp)
        )
    }
}
