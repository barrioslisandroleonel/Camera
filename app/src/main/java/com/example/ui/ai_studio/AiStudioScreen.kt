package com.example.ui.ai_studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai_studio.AiStudioViewModel
import com.example.core.OutputImageFormat
import com.example.data.local.preferences.LuminaAppSettings
import com.example.domain.model.AiEnhancementPreset
import com.example.domain.model.AiOperationState
import com.example.domain.model.AiReconstructionOrigin
import com.example.domain.model.AiStudioTool
import com.example.domain.model.EditorAdjustments
import com.example.ui.common.ImageCoordinateUtils
import com.example.ui.common.IosSegmentedControl
import com.example.ui.common.ProHardwarePill
import com.example.ui.common.ProInstrumentCard
import com.example.ui.common.ProScoreGaugeBar
import com.example.ui.common.ProStudioButton
import com.example.ui.common.ProTactileSlider
import com.example.ui.common.ProTelemetryPill
import com.example.ui.theme.AmberPro
import com.example.ui.theme.BezelHairline
import com.example.ui.theme.CinemaRecRed
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DeepInstrumentBlack
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.IosIndigo
import com.example.ui.theme.IosOrange
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelGlassStrong
import com.example.ui.theme.SapphireBlue
import com.example.ui.theme.luminaGlassSurface
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiStudioScreen(
    viewModel: AiStudioViewModel,
    appSettings: LuminaAppSettings,
    onOpenInEditor: (Uri, Uri?) -> Unit = { _, _ -> },
    onApplyDiagnosticToEditor: (Uri, Uri?, EditorAdjustments, String) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isBusy = viewModel.isOperationBusy()
    var canvasW by remember { mutableFloatStateOf(1f) }
    var canvasH by remember { mutableFloatStateOf(1f) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.loadSourceImage(it) } }

    val activeToolGroup = remember(uiState.selectedTool) { AiToolGroup.forTool(uiState.selectedTool) }
    var selectedGroup by remember { mutableStateOf(activeToolGroup) }
    LaunchedEffect(uiState.selectedTool) {
        selectedGroup = AiToolGroup.forTool(uiState.selectedTool)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Clean iOS AI Studio Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Lumina AI Studio",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    uiState.selectedTool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("ai_pick_photo_button")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Seleccionar foto")
                }
                if (uiState.resultBitmap != null) {
                    IconButton(
                        onClick = { viewModel.toggleCompareOriginal(!uiState.showBeforeOriginal) },
                        modifier = Modifier.testTag("ai_compare_button")
                    ) {
                        Icon(
                            Icons.Default.Compare,
                            contentDescription = "Comparar original y resultado",
                            tint = if (uiState.showBeforeOriginal) AmberPro else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { viewModel.clearResult() },
                        modifier = Modifier.testTag("ai_reset_result_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Descartar resultado IA")
                    }
                    IconButton(
                        onClick = {
                            val existing = uiState.lastSavedUri
                            if (existing != null) {
                                onOpenInEditor(existing, uiState.sourceUri)
                            } else {
                                viewModel.saveAiResultToGallery(appSettings) { savedUri, origUri ->
                                    onOpenInEditor(savedUri, origUri)
                                }
                            }
                        },
                        modifier = Modifier.testTag("ai_send_to_editor_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Abrir resultado en Editor", tint = SapphireBlue)
                    }
                    IconButton(
                        onClick = { viewModel.saveAiResultToGallery(appSettings) },
                        modifier = Modifier.testTag("ai_save_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Guardar resultado", tint = EmeraldFocus)
                    }
                }
            }
        }

        // Clean 3-Category Segmented Control + Adaptive FlowRow Tool Pills
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IosSegmentedControl(
                options = AiToolGroup.entries.map { it.label },
                selectedIndex = AiToolGroup.entries.indexOf(selectedGroup),
                onSelect = { idx ->
                    val group = AiToolGroup.entries[idx]
                    selectedGroup = group
                    if (AiToolGroup.forTool(uiState.selectedTool) != group) {
                        viewModel.selectTool(group.tools.first())
                    }
                }
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                selectedGroup.tools.forEach { tool ->
                    ProHardwarePill(
                        label = tool.label,
                        icon = toolIconFor(tool),
                        selected = uiState.selectedTool == tool,
                        onClick = { viewModel.selectTool(tool) },
                        accentColor = selectedGroup.accentColor,
                        modifier = Modifier.testTag("ai_tool_${tool.name.lowercase()}")
                    )
                }
            }
        }

        // Hero Image Viewport
        val activeDisplayBmp = when {
            uiState.showBeforeOriginal -> uiState.sourceBitmap
            uiState.resultBitmap != null -> uiState.resultBitmap
            else -> uiState.sourceBitmap
        }
        val canDrawMask = uiState.selectedTool == AiStudioTool.OBJECT_REMOVER &&
            uiState.sourceBitmap != null &&
            uiState.resultBitmap == null

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.45f)
                .heightIn(min = 210.dp)
                .background(DeepInstrumentBlack)
                .onSizeChanged {
                    canvasW = it.width.toFloat().coerceAtLeast(1f)
                    canvasH = it.height.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(canDrawMask, uiState.sourceBitmap) {
                    val src = uiState.sourceBitmap
                    if (canDrawMask && src != null) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            ImageCoordinateUtils.containerOffsetToNormalizedImage(
                                offset = change.position,
                                containerWidth = canvasW,
                                containerHeight = canvasH,
                                imageWidth = src.width,
                                imageHeight = src.height
                            )?.let { (nx, ny) -> viewModel.addMaskPoint(nx, ny) }
                        }
                    }
                }
                .pointerInput(canDrawMask, uiState.sourceBitmap) {
                    val src = uiState.sourceBitmap
                    if (canDrawMask && src != null) {
                        detectTapGestures { offset ->
                            ImageCoordinateUtils.containerOffsetToNormalizedImage(
                                offset = offset,
                                containerWidth = canvasW,
                                containerHeight = canvasH,
                                imageWidth = src.width,
                                imageHeight = src.height
                            )?.let { (nx, ny) -> viewModel.addMaskPoint(nx, ny) }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (activeDisplayBmp != null) {
                Image(
                    bitmap = activeDisplayBmp.asImageBitmap(),
                    contentDescription = "Fotografía en AI Studio",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                if (canDrawMask && uiState.maskBrushPoints.isNotEmpty()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val fitted = ImageCoordinateUtils.computeFittedImageRect(
                            size.width, size.height, activeDisplayBmp.width, activeDisplayBmp.height
                        )
                        val radPx = (minOf(fitted.width, fitted.height) * 0.045f).coerceIn(8.dp.toPx(), 24.dp.toPx())
                        uiState.maskBrushPoints.forEach { (nx, ny) ->
                            val pt = ImageCoordinateUtils.normalizedImageToContainerOffset(
                                nx, ny, size.width, size.height, activeDisplayBmp.width, activeDisplayBmp.height
                            )
                            drawCircle(
                                color = CinemaRecRed.copy(alpha = 0.55f),
                                radius = radPx,
                                center = pt
                            )
                        }
                    }
                }

                if (uiState.resultBitmap != null) {
                    Text(
                        text = if (uiState.showBeforeOriginal) "Original" else "Procesado",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .background(Color.Black.copy(alpha = 0.56f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                } else if (canDrawMask && uiState.maskBrushPoints.isNotEmpty()) {
                    Text(
                        text = "${uiState.maskBrushPoints.size} puntos de máscara",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .background(Color.Black.copy(alpha = 0.56f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(20.dp)
                        .background(PanelGlassStrong, RoundedCornerShape(18.dp))
                        .border(0.85.dp, BezelHairline, RoundedCornerShape(18.dp))
                        .padding(20.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(44.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Selecciona una fotografía real para analizar o restaurar", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Spacer(modifier = Modifier.height(12.dp))
                    ProStudioButton(
                        text = "Elegir Fotografía",
                        icon = Icons.Default.AddPhotoAlternate,
                        isPrimary = true,
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    )
                }
            }

            // Loading & Cancel Overlay
            if (uiState.operationState is AiOperationState.Loading) {
                val load = uiState.operationState as AiOperationState.Loading
                Column(
                    modifier = Modifier
                        .background(PanelGlassStrong, RoundedCornerShape(16.dp))
                        .border(0.9.dp, SapphireBlue.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = SapphireBlue)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(load.stageLabel, style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Spacer(modifier = Modifier.height(10.dp))
                    ProStudioButton(
                        text = "Cancelar Operación IA",
                        icon = Icons.Default.Cancel,
                        isDanger = true,
                        onClick = { viewModel.cancelActiveOperation() },
                        modifier = Modifier.testTag("ai_cancel_button")
                    )
                }
            }
        }

        // Tool Controls & Output Section
        Column(
            modifier = Modifier
                .weight(0.55f)
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Error, Streaming, or Success / Diagnostic Cards
            when (val op = uiState.operationState) {
                is AiOperationState.Error -> {
                    ProInstrumentCard(
                        title = if (op.appCheckFailed) "App Check / Conexión Gemini" else "Error de operación",
                        accentColor = CrimsonAlert
                    ) {
                        Text(text = op.message, style = MaterialTheme.typography.bodySmall, color = CrimsonAlert)
                        if (op.appCheckFailed) {
                            Text(
                                text = "Puedes probar la conexión o revisar el token en Ajustes > Diagnóstico.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (op.isRetryable) {
                                ProStudioButton(
                                    text = "Reintentar",
                                    icon = Icons.Default.Refresh,
                                    enabled = !isBusy && uiState.sourceBitmap != null,
                                    onClick = { retryCurrentAiTool(viewModel, uiState.selectedTool, appSettings) },
                                    modifier = Modifier.weight(1f).testTag("ai_retry_button")
                                )
                            }
                            if (op.localFallbackAvailable) {
                                ProStudioButton(
                                    text = "Usar motor local",
                                    icon = Icons.Default.AutoFixHigh,
                                    isPrimary = true,
                                    enabled = !isBusy && uiState.sourceBitmap != null,
                                    onClick = { viewModel.runLocalFallbackForCurrentTool() },
                                    modifier = Modifier.weight(1f).testTag("ai_local_fallback_button")
                                )
                            }
                        }
                    }
                }
                is AiOperationState.Success -> {
                    ProInstrumentCard(
                        title = op.message,
                        accentColor = EmeraldFocus,
                        rightBadge = op.diagnostic?.let { "${it.overallScore}/100" }
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val originColor = when (op.reconstructionOrigin) {
                                AiReconstructionOrigin.OPTICAL_LOCAL_RECOVERY -> EmeraldFocus
                                AiReconstructionOrigin.COMPUTATIONAL_HYBRID -> SapphireBlue
                                AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED -> AmberPro
                            }
                            ProTelemetryPill(
                                label = "ORIGEN",
                                value = op.reconstructionOrigin.badgeText,
                                dotColor = originColor,
                                accentColor = originColor
                            )
                            op.processingTimeMs?.let { ms ->
                                ProTelemetryPill(
                                    label = "TIEMPO",
                                    value = "$ms ms",
                                    accentColor = SapphireBlue
                                )
                            }
                            if (op.outputWidth != null && op.outputHeight != null) {
                                ProTelemetryPill(
                                    label = "RESOLUCIÓN",
                                    value = "${op.outputWidth}×${op.outputHeight}",
                                    accentColor = Color.White
                                )
                            }
                            if (op.isEstimatedReconstruction && op.reconstructionOrigin != AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED) {
                                ProTelemetryPill(
                                    label = "AVISO",
                                    value = "DETALLES FINOS ESTIMADOS",
                                    dotColor = AmberPro,
                                    accentColor = AmberPro
                                )
                            }
                        }
                        op.diagnostic?.let { d ->
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ProTelemetryPill(label = "DESENFOQUE", value = d.blurType, accentColor = Color.White)
                                ProTelemetryPill(label = "RUIDO", value = d.noiseLevel, accentColor = Color.White)
                                ProTelemetryPill(label = "ROSTRO", value = if (d.faceDetected) "DETECTADO" else "NO", accentColor = SapphireBlue)
                            }
                            ProScoreGaugeBar("Nitidez", "${d.sharpnessScore}/100", d.sharpnessScore / 100f, SapphireBlue)
                            ProScoreGaugeBar("Iluminación", "${d.lightingScore}/100", d.lightingScore / 100f, AmberPro)
                            ProScoreGaugeBar("Contraste", "${d.contrastScore}/100", d.contrastScore / 100f, ElectricViolet)
                            ProScoreGaugeBar("Colorimetría", "${d.colorScore}/100", d.colorScore / 100f, EmeraldFocus)
                            Text(d.summary, style = MaterialTheme.typography.bodySmall)
                            uiState.sourceUri?.let { srcUri ->
                                ProStudioButton(
                                    text = "Aplicar Diagnóstico en Editor",
                                    icon = Icons.Default.Edit,
                                    isPrimary = true,
                                    onClick = {
                                        val adj = viewModel.buildAdjustmentsFromDiagnostic(
                                            diag = d,
                                            preset = uiState.enhancementPreset,
                                            intensity = uiState.enhanceIntensity
                                        )
                                        onApplyDiagnosticToEditor(
                                            srcUri,
                                            srcUri,
                                            adj,
                                            "Diagnóstico Gemini (${uiState.enhancementPreset.label}) cargado"
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
                is AiOperationState.Streaming -> {
                    ProInstrumentCard(title = "Analizando con Gemini...", accentColor = ElectricViolet) {
                        Text(op.partialText, style = MaterialTheme.typography.bodySmall)
                    }
                }
                else -> Unit
            }

            when (uiState.selectedTool) {
                AiStudioTool.AUTO_ENHANCE -> {
                    ProInstrumentCard(
                        title = "Revelado automático",
                        accentColor = ElectricViolet
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AiEnhancementPreset.entries.forEach { preset ->
                                ProHardwarePill(
                                    label = preset.label,
                                    selected = uiState.enhancementPreset == preset,
                                    onClick = { viewModel.setEnhancementPreset(preset) },
                                    accentColor = ElectricViolet
                                )
                            }
                        }
                        ProTactileSlider(
                            label = "Intensidad de procesado",
                            value = uiState.enhanceIntensity,
                            valueRange = 0.2f..1.5f,
                            neutralValue = 1f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = ElectricViolet,
                            onDarkCanvas = false,
                            onValueChange = viewModel::setEnhanceIntensity
                        )
                        if (appSettings.aiPreferLocalWhenPossible) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                ProStudioButton(
                                    text = "Local",
                                    isPrimary = true,
                                    enabled = !isBusy && uiState.sourceBitmap != null,
                                    onClick = { viewModel.runAutoEnhanceLocal() },
                                    modifier = Modifier.weight(1f).testTag("ai_enhance_local_button")
                                )
                                ProStudioButton(
                                    text = "Gemini IA",
                                    icon = Icons.Default.AutoAwesome,
                                    enabled = !isBusy && uiState.sourceBitmap != null,
                                    onClick = { viewModel.runAutoEnhanceWithAi(appSettings) },
                                    modifier = Modifier.weight(1f).testTag("ai_enhance_button")
                                )
                            }
                        } else {
                            ProStudioButton(
                                text = "Mejorar con Gemini IA",
                                icon = Icons.Default.AutoAwesome,
                                isPrimary = true,
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runAutoEnhanceWithAi(appSettings) },
                                modifier = Modifier.fillMaxWidth().testTag("ai_enhance_button")
                            )
                            ProStudioButton(
                                text = "Mejora rápida local",
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runAutoEnhanceLocal() },
                                modifier = Modifier.fillMaxWidth().testTag("ai_enhance_local_button")
                            )
                        }
                    }
                }

                AiStudioTool.DEBLUR_PRO -> {
                    ProInstrumentCard(
                        title = "AI Deblur Pro",
                        accentColor = SapphireBlue,
                        rightBadge = uiState.localBlurSummary
                    ) {
                        ProTactileSlider(
                            label = "Recuperación de Movimiento",
                            value = uiState.deblurRecovery,
                            valueRange = 0f..1f,
                            neutralValue = 0.5f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = SapphireBlue,
                            onDarkCanvas = false,
                            onValueChange = {
                                viewModel.updateDeblurParams(it, uiState.deblurSharpness, uiState.deblurDenoise, uiState.deblurTexturePreserve, uiState.deblurFaceProtect)
                            }
                        )
                        ProTactileSlider(
                            label = "Micro-Nitidez Óptica",
                            value = uiState.deblurSharpness,
                            valueRange = 0f..1f,
                            neutralValue = 0.5f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = ElectricViolet,
                            onDarkCanvas = false,
                            onValueChange = {
                                viewModel.updateDeblurParams(uiState.deblurRecovery, it, uiState.deblurDenoise, uiState.deblurTexturePreserve, uiState.deblurFaceProtect)
                            }
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Protección natural facial", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = uiState.deblurFaceProtect, onCheckedChange = {
                                viewModel.updateDeblurParams(uiState.deblurRecovery, uiState.deblurSharpness, uiState.deblurDenoise, uiState.deblurTexturePreserve, it)
                            })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProStudioButton(
                                text = "Local",
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runDeblurPro(false, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                            ProStudioButton(
                                text = "Gemini IA",
                                icon = Icons.Default.AutoAwesome,
                                isPrimary = true,
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runDeblurPro(true, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AiStudioTool.SUPER_RES -> {
                    ProInstrumentCard(title = "Super Resolution", accentColor = AmberPro) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            listOf(2, 4).forEach { scale ->
                                ProHardwarePill(
                                    label = "Escala ${scale}x",
                                    selected = uiState.superResScale == scale,
                                    onClick = { viewModel.setSuperResParams(scale, uiState.superResFormat) },
                                    accentColor = AmberPro
                                )
                            }
                            listOf(OutputImageFormat.JPEG, OutputImageFormat.PNG, OutputImageFormat.WEBP).forEach { fmt ->
                                ProHardwarePill(
                                    label = fmt.extension.uppercase(),
                                    selected = uiState.superResFormat == fmt,
                                    onClick = { viewModel.setSuperResParams(uiState.superResScale, fmt) },
                                    accentColor = SapphireBlue
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProStudioButton(
                                text = "Escalar ${uiState.superResScale}x Local",
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runSuperResolution(false, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                            ProStudioButton(
                                text = "Gemini IA",
                                icon = Icons.Default.AutoAwesome,
                                isPrimary = true,
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runSuperResolution(true, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AiStudioTool.DENOISE -> {
                    ProInstrumentCard(title = "AI Denoise", accentColor = SapphireBlue) {
                        ProTactileSlider(
                            label = "Reducción de ruido cromático/luma",
                            value = uiState.denoiseStrength,
                            valueRange = 0f..1f,
                            neutralValue = 0.5f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = SapphireBlue,
                            onDarkCanvas = false,
                            onValueChange = { viewModel.setDenoiseParams(it, uiState.denoisePreserveGrain) }
                        )
                        ProTactileSlider(
                            label = "Conservar grano fílmico",
                            value = uiState.denoisePreserveGrain,
                            valueRange = 0f..1f,
                            neutralValue = 0.2f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = AmberPro,
                            onDarkCanvas = false,
                            onValueChange = { viewModel.setDenoiseParams(uiState.denoiseStrength, it) }
                        )
                        ProStudioButton(
                            text = "Ejecutar AI Denoise (Local)",
                            isPrimary = true,
                            enabled = !isBusy && uiState.sourceBitmap != null,
                            onClick = { viewModel.runAiDenoise() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                AiStudioTool.PORTRAIT_AI -> {
                    ProInstrumentCard(title = "Retrato Studio", accentColor = ElectricViolet) {
                        Text("Optimiza iluminación facial, contraste ocular y tono natural de piel preservando identidad.", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProStudioButton(
                                text = "Local",
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runPortraitEnhancement(false, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                            ProStudioButton(
                                text = "Gemini IA",
                                icon = Icons.Default.AutoAwesome,
                                isPrimary = true,
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runPortraitEnhancement(true, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AiStudioTool.OBJECT_REMOVER -> {
                    ProInstrumentCard(
                        title = "Borrador inteligente",
                        accentColor = CinemaRecRed,
                        rightBadge = "${uiState.maskBrushPoints.size} pts"
                    ) {
                        Text(
                            if (uiState.resultBitmap != null) "Resultado listo. Pulsa Reiniciar arriba para marcar otra zona."
                            else "Pinta directamente con el dedo sobre la imagen para marcar los objetos a eliminar.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            ProStudioButton(
                                text = "Deshacer",
                                icon = Icons.AutoMirrored.Filled.Undo,
                                enabled = !isBusy && uiState.maskBrushPoints.isNotEmpty(),
                                onClick = { viewModel.undoLastMaskPoint() }
                            )
                            ProStudioButton(
                                text = "Limpiar",
                                enabled = !isBusy && uiState.maskBrushPoints.isNotEmpty(),
                                isDanger = true,
                                onClick = { viewModel.clearMaskPoints() }
                            )
                            ProStudioButton(
                                text = "Local",
                                enabled = !isBusy && uiState.sourceBitmap != null && uiState.maskBrushPoints.isNotEmpty(),
                                onClick = { viewModel.runObjectRemover(false, appSettings) }
                            )
                            ProStudioButton(
                                text = "Gemini IA",
                                icon = Icons.Default.AutoAwesome,
                                isPrimary = true,
                                enabled = !isBusy && uiState.sourceBitmap != null && uiState.maskBrushPoints.isNotEmpty(),
                                onClick = { viewModel.runObjectRemover(true, appSettings) }
                            )
                        }
                    }
                }

                AiStudioTool.BACKGROUND_STUDIO -> {
                    ProInstrumentCard(title = "Fondo Studio", accentColor = ElectricViolet) {
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            ProStudioButton(text = "Desenfocar", enabled = !isBusy && uiState.sourceBitmap != null, onClick = { viewModel.runBackgroundStudio("BLUR", appSettings) })
                            ProStudioButton(text = "Estudio oscuro", enabled = !isBusy && uiState.sourceBitmap != null, onClick = { viewModel.runBackgroundStudio("STUDIO_LOCAL", appSettings) })
                            ProStudioButton(text = "Transparente", enabled = !isBusy && uiState.sourceBitmap != null, onClick = { viewModel.runBackgroundStudio("TRANSPARENT", appSettings) })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            listOf(
                                "Fondo de estudio minimalista gris grafito suave",
                                "Atardecer dorado con bokeh cinematográfico",
                                "Cafetería urbana con luces cálidas desenfocadas",
                                "Fondo blanco limpio de galería profesional"
                            ).forEach { bgIdea ->
                                ProHardwarePill(
                                    label = bgIdea,
                                    selected = uiState.backgroundPrompt == bgIdea,
                                    onClick = { viewModel.setBackgroundPrompt(bgIdea) },
                                    accentColor = SapphireBlue
                                )
                            }
                        }
                        OutlinedTextField(
                            value = uiState.backgroundPrompt,
                            onValueChange = viewModel::setBackgroundPrompt,
                            label = { Text("Descripción del nuevo fondo") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        ProStudioButton(
                            text = "Sustituir fondo con Gemini IA",
                            icon = Icons.Default.AutoAwesome,
                            isPrimary = true,
                            enabled = !isBusy && uiState.sourceBitmap != null,
                            onClick = { viewModel.runBackgroundStudio("PROMPT", appSettings) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                AiStudioTool.PHOTO_RESTORE -> {
                    ProInstrumentCard(title = "Restauración fotográfica", accentColor = AmberPro) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Colorear fotografía en blanco y negro", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = uiState.restoreColorizeBw, onCheckedChange = viewModel::setRestoreColorize)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProStudioButton(
                                text = "Local",
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runPhotoRestore(false, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                            ProStudioButton(
                                text = "Gemini IA",
                                icon = Icons.Default.AutoAwesome,
                                isPrimary = true,
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runPhotoRestore(true, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AiStudioTool.COLORIZATION -> {
                    ProInstrumentCard(title = "Colorización", accentColor = IosOrange) {
                        ProTactileSlider(
                            label = "Calidez orgánica",
                            value = uiState.colorizeWarmth,
                            valueRange = 0f..1f,
                            neutralValue = 0.35f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = IosOrange,
                            onDarkCanvas = false,
                            onValueChange = { viewModel.setColorizeParams(it, uiState.colorizeVibrance) }
                        )
                        ProTactileSlider(
                            label = "Riqueza de color",
                            value = uiState.colorizeVibrance,
                            valueRange = 0.1f..1.2f,
                            neutralValue = 0.55f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = AmberPro,
                            onDarkCanvas = false,
                            onValueChange = { viewModel.setColorizeParams(uiState.colorizeWarmth, it) }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProStudioButton(
                                text = "Local",
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runColorization(false, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                            ProStudioButton(
                                text = "Gemini IA",
                                icon = Icons.Default.AutoAwesome,
                                isPrimary = true,
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runColorization(true, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AiStudioTool.LIGHT_CORRECTION -> {
                    ProInstrumentCard(title = "Corrección de luz", accentColor = AmberPro) {
                        ProTactileSlider(
                            label = "Relleno de sombras",
                            value = uiState.lightFillStrength,
                            valueRange = 0f..1f,
                            neutralValue = 0.45f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = AmberPro,
                            onDarkCanvas = false,
                            onValueChange = { viewModel.setLightCorrectionParams(it, uiState.lightHighlightRecover) }
                        )
                        ProTactileSlider(
                            label = "Control altas luces",
                            value = uiState.lightHighlightRecover,
                            valueRange = 0f..1f,
                            neutralValue = 0.35f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = SapphireBlue,
                            onDarkCanvas = false,
                            onValueChange = { viewModel.setLightCorrectionParams(uiState.lightFillStrength, it) }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProStudioButton(
                                text = "Local",
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runLightCorrection(false, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                            ProStudioButton(
                                text = "Gemini IA",
                                icon = Icons.Default.AutoAwesome,
                                isPrimary = true,
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runLightCorrection(true, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AiStudioTool.DETAIL_RECOVERY -> {
                    ProInstrumentCard(title = "Detalle fino", accentColor = EmeraldFocus) {
                        ProTactileSlider(
                            label = "Recuperación multiescala",
                            value = uiState.detailRecoveryStrength,
                            valueRange = 0.1f..1f,
                            neutralValue = 0.6f,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                            accentColor = EmeraldFocus,
                            onDarkCanvas = false,
                            onValueChange = viewModel::setDetailRecoveryStrength
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProStudioButton(
                                text = "Local",
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runDetailRecovery(false, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                            ProStudioButton(
                                text = "Gemini IA",
                                icon = Icons.Default.AutoAwesome,
                                isPrimary = true,
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.runDetailRecovery(true, appSettings) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AiStudioTool.GENERATIVE_EDIT -> {
                    ProInstrumentCard(title = "Edición generativa", accentColor = ElectricViolet) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            listOf(
                                "Mejora la iluminación sin modificar mi rostro",
                                "Haz que parezca una fotografía de estudio",
                                "Cambia el cielo por uno natural",
                                "Crea una iluminación cinematográfica"
                            ).forEach { suggestion ->
                                ProHardwarePill(
                                    label = suggestion,
                                    selected = uiState.generativePrompt == suggestion,
                                    onClick = { viewModel.setGenerativePrompt(suggestion) },
                                    accentColor = ElectricViolet
                                )
                            }
                        }
                        OutlinedTextField(
                            value = uiState.generativePrompt,
                            onValueChange = viewModel::setGenerativePrompt,
                            label = { Text("Instrucción para Gemini") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        ProStudioButton(
                            text = "Aplicar con Gemini IA",
                            icon = Icons.Default.AutoAwesome,
                            isPrimary = true,
                            enabled = !isBusy && uiState.sourceBitmap != null && uiState.generativePrompt.isNotBlank(),
                            onClick = { viewModel.runGenerativeEdit(appSettings) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (uiState.generativeHistory.isNotEmpty()) {
                            Text(
                                "Historial: ${uiState.generativeHistory.joinToString(" → ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                AiStudioTool.ASSISTANT_CHAT -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(
                            "¿Cómo puedo mejorar esta fotografía?",
                            "¿Qué filtro combina mejor?",
                            "¿Está bien expuesta?",
                            "¿Tiene demasiado ruido?"
                        ).forEach { q ->
                            ProHardwarePill(
                                label = q,
                                selected = false,
                                enabled = !isBusy && uiState.sourceBitmap != null,
                                onClick = { viewModel.sendAssistantMessage(q, appSettings) },
                                accentColor = SapphireBlue
                            )
                        }
                    }
                    uiState.chatMessages.forEach { msg ->
                        ProInstrumentCard(
                            title = if (msg.isUser) "Tu consulta" else "Copiloto Lumina",
                            accentColor = if (msg.isUser) ElectricViolet else SapphireBlue
                        ) {
                            Text(msg.text, style = MaterialTheme.typography.bodySmall)
                            if (msg.actionableAdjustment != null && msg.actionLabel != null) {
                                ProStudioButton(
                                    text = msg.actionLabel,
                                    icon = Icons.Default.AutoFixHigh,
                                    isPrimary = true,
                                    onClick = { viewModel.applyAssistantSuggestedAdjustment(msg.actionableAdjustment) }
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = uiState.chatInput,
                            onValueChange = viewModel::setChatInput,
                            placeholder = { Text("Pregunta sobre esta fotografía...") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = { viewModel.sendAssistantMessage(null, appSettings) },
                            enabled = !isBusy && uiState.sourceBitmap != null && uiState.chatInput.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .background(ElectricViolet.copy(alpha = 0.2f), CircleShape)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar pregunta", tint = ElectricViolet)
                        }
                    }
                }
            }
        }
    }

    if (uiState.showRemoteConsentDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissRemoteConsent() },
            icon = { Icon(Icons.Default.Security, contentDescription = null, tint = ElectricViolet) },
            title = { Text("Confirmar procesamiento seguro en Gemini") },
            text = {
                Text(
                    "Esta acción enviará una versión optimizada de la fotografía seleccionada a Gemini a través de Firebase AI Logic protegido con App Check:\n\n" +
                        "• ${uiState.pendingRemoteActionLabel.orEmpty()}\n\n" +
                        "Tu fotografía original local permanecerá intacta."
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmRemoteConsentAndRun() }) {
                    Text("Autorizar y Continuar")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRemoteConsent() }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

private fun retryCurrentAiTool(
    viewModel: AiStudioViewModel,
    tool: AiStudioTool,
    appSettings: LuminaAppSettings
) {
    when (tool) {
        AiStudioTool.AUTO_ENHANCE -> viewModel.runAutoEnhanceWithAi(appSettings)
        AiStudioTool.DEBLUR_PRO -> viewModel.runDeblurPro(true, appSettings)
        AiStudioTool.SUPER_RES -> viewModel.runSuperResolution(true, appSettings)
        AiStudioTool.DENOISE -> viewModel.runAiDenoise()
        AiStudioTool.PORTRAIT_AI -> viewModel.runPortraitEnhancement(true, appSettings)
        AiStudioTool.OBJECT_REMOVER -> viewModel.runObjectRemover(true, appSettings)
        AiStudioTool.BACKGROUND_STUDIO -> viewModel.runBackgroundStudio("PROMPT", appSettings)
        AiStudioTool.PHOTO_RESTORE -> viewModel.runPhotoRestore(true, appSettings)
        AiStudioTool.COLORIZATION -> viewModel.runColorization(true, appSettings)
        AiStudioTool.LIGHT_CORRECTION -> viewModel.runLightCorrection(true, appSettings)
        AiStudioTool.DETAIL_RECOVERY -> viewModel.runDetailRecovery(true, appSettings)
        AiStudioTool.GENERATIVE_EDIT -> viewModel.runGenerativeEdit(appSettings)
        AiStudioTool.ASSISTANT_CHAT -> viewModel.sendAssistantMessage(null, appSettings)
    }
}

private enum class AiToolGroup(
    val label: String,
    val accentColor: Color,
    val tools: List<AiStudioTool>
) {
    ENHANCE(
        label = "Mejora",
        accentColor = SapphireBlue,
        tools = listOf(
            AiStudioTool.AUTO_ENHANCE,
            AiStudioTool.DEBLUR_PRO,
            AiStudioTool.SUPER_RES,
            AiStudioTool.DENOISE,
            AiStudioTool.LIGHT_CORRECTION,
            AiStudioTool.DETAIL_RECOVERY
        )
    ),
    RESTORE(
        label = "Restauración",
        accentColor = EmeraldFocus,
        tools = listOf(
            AiStudioTool.PHOTO_RESTORE,
            AiStudioTool.COLORIZATION,
            AiStudioTool.PORTRAIT_AI
        )
    ),
    EDIT(
        label = "Edición",
        accentColor = IosIndigo,
        tools = listOf(
            AiStudioTool.OBJECT_REMOVER,
            AiStudioTool.BACKGROUND_STUDIO,
            AiStudioTool.GENERATIVE_EDIT,
            AiStudioTool.ASSISTANT_CHAT
        )
    );

    companion object {
        fun forTool(tool: AiStudioTool): AiToolGroup =
            entries.firstOrNull { tool in it.tools } ?: ENHANCE
    }
}

private fun toolIconFor(tool: AiStudioTool): ImageVector = when (tool) {
    AiStudioTool.AUTO_ENHANCE -> Icons.Default.AutoAwesome
    AiStudioTool.DEBLUR_PRO -> Icons.Default.CenterFocusStrong
    AiStudioTool.SUPER_RES -> Icons.Default.Hd
    AiStudioTool.DENOISE -> Icons.Default.BlurOn
    AiStudioTool.PORTRAIT_AI -> Icons.Default.Face
    AiStudioTool.OBJECT_REMOVER -> Icons.Default.Brush
    AiStudioTool.BACKGROUND_STUDIO -> Icons.Default.Layers
    AiStudioTool.PHOTO_RESTORE -> Icons.Default.HistoryEdu
    AiStudioTool.COLORIZATION -> Icons.Default.Palette
    AiStudioTool.LIGHT_CORRECTION -> Icons.Default.Flare
    AiStudioTool.DETAIL_RECOVERY -> Icons.Default.Grain
    AiStudioTool.GENERATIVE_EDIT -> Icons.Default.AutoFixHigh
    AiStudioTool.ASSISTANT_CHAT -> Icons.Default.Chat
}
