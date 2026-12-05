package com.example.ui.ai_studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai_studio.AiStudioViewModel
import com.example.core.OutputImageFormat
import com.example.data.local.preferences.LuminaAppSettings
import com.example.domain.model.AiEnhancementPreset
import com.example.domain.model.AiOperationState
import com.example.domain.model.AiStudioTool
import com.example.ui.theme.AmberPro
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PanelGlass
import com.example.ui.theme.SapphireBlue

@Composable
fun AiStudioScreen(
    viewModel: AiStudioViewModel,
    appSettings: LuminaAppSettings,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var canvasW by remember { mutableFloatStateOf(1f) }
    var canvasH by remember { mutableFloatStateOf(1f) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.loadSourceImage(it) } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("LUMINA AI STUDIO", style = MaterialTheme.typography.titleMedium, color = ElectricViolet)
                Text(uiState.selectedTool.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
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
                        onClick = { viewModel.saveAiResultToGallery(appSettings) },
                        modifier = Modifier.testTag("ai_save_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Guardar resultado", tint = EmeraldFocus)
                    }
                }
            }
        }

        // Tool selector strip (all 10 AI tools)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiStudioTool.entries.forEach { tool ->
                FilterChip(
                    selected = uiState.selectedTool == tool,
                    onClick = { viewModel.selectTool(tool) },
                    label = { Text(tool.label, fontSize = 11.sp) },
                    modifier = Modifier.testTag("ai_tool_${tool.name.lowercase()}")
                )
            }
        }

        // Image Canvas Preview (Supports Object Remover brush strokes!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(ObsidianBlack)
                .onSizeChanged {
                    canvasW = it.width.toFloat().coerceAtLeast(1f)
                    canvasH = it.height.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(uiState.selectedTool, uiState.sourceBitmap) {
                    if (uiState.selectedTool == AiStudioTool.OBJECT_REMOVER && uiState.sourceBitmap != null) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            viewModel.addMaskPoint(
                                (change.position.x / canvasW).coerceIn(0f, 1f),
                                (change.position.y / canvasH).coerceIn(0f, 1f)
                            )
                        }
                    }
                }
                .pointerInput(uiState.selectedTool, uiState.sourceBitmap) {
                    if (uiState.selectedTool == AiStudioTool.OBJECT_REMOVER && uiState.sourceBitmap != null) {
                        detectTapGestures { offset ->
                            viewModel.addMaskPoint(
                                (offset.x / canvasW).coerceIn(0f, 1f),
                                (offset.y / canvasH).coerceIn(0f, 1f)
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val displayBmp = when {
                uiState.showBeforeOriginal -> uiState.sourceBitmap
                uiState.resultBitmap != null -> uiState.resultBitmap
                else -> uiState.sourceBitmap
            }

            if (displayBmp != null) {
                Image(
                    bitmap = displayBmp.asImageBitmap(),
                    contentDescription = "Fotografía en AI Studio",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                if (uiState.selectedTool == AiStudioTool.OBJECT_REMOVER && uiState.maskBrushPoints.isNotEmpty() && uiState.resultBitmap == null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        uiState.maskBrushPoints.forEach { (nx, ny) ->
                            drawCircle(
                                color = Color(0x99FF2D55),
                                radius = 16.dp.toPx(),
                                center = Offset(nx * size.width, ny * size.height)
                            )
                        }
                    }
                }
                if (uiState.resultBitmap != null) {
                    Text(
                        text = if (uiState.showBeforeOriginal) "ORIGINAL" else "RESULTADO IA",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.showBeforeOriginal) AmberPro else SapphireBlue,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .background(PanelGlass, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Selecciona una fotografía real para analizar o restaurar", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Elegir Fotografía")
                    }
                }
            }

            // Loading & Cancel Overlay
            if (uiState.operationState is AiOperationState.Loading) {
                val load = uiState.operationState as AiOperationState.Loading
                Column(
                    modifier = Modifier
                        .background(PanelGlass, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = SapphireBlue)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(load.stageLabel, style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.cancelActiveOperation() },
                        modifier = Modifier.testTag("ai_cancel_button")
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancelar IA", color = Color.White)
                    }
                }
            }
        }

        // Tool Controls & Output Section
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Error or Success Banner
            when (val op = uiState.operationState) {
                is AiOperationState.Error -> {
                    Card(colors = CardDefaults.cardColors(containerColor = CrimsonAlert.copy(alpha = 0.16f))) {
                        Text(
                            text = op.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonAlert,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                is AiOperationState.Success -> {
                    Card(colors = CardDefaults.cardColors(containerColor = EmeraldFocus.copy(alpha = 0.14f))) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(op.message, style = MaterialTheme.typography.bodySmall, color = EmeraldFocus)
                            if (op.isEstimatedReconstruction) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Aviso técnico: parte de los detalles finos corresponden a una reconstrucción estimada por IA.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberPro
                                )
                            }
                            op.diagnostic?.let { d ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "Calidad: ${d.overallScore}/100 • Nitidez: ${d.sharpnessScore} • Luz: ${d.lightingScore} • Ruido: ${d.noiseLevel}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(d.summary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                is AiOperationState.Streaming -> {
                    Card {
                        Text(op.partialText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
                else -> Unit
            }

            when (uiState.selectedTool) {
                AiStudioTool.AUTO_ENHANCE -> {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiEnhancementPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = uiState.enhancementPreset == preset,
                                onClick = { viewModel.setEnhancementPreset(preset) },
                                label = { Text(preset.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Text("Intensidad: ${(uiState.enhanceIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = uiState.enhanceIntensity, onValueChange = viewModel::setEnhanceIntensity, valueRange = 0.2f..1.5f)
                    Button(
                        onClick = { viewModel.runAutoEnhanceWithAi(appSettings) },
                        enabled = uiState.sourceBitmap != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(listOf(ElectricViolet, SapphireBlue)),
                                RoundedCornerShape(12.dp)
                            )
                            .testTag("ai_enhance_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("MEJORAR CON IA")
                    }
                }

                AiStudioTool.DEBLUR_PRO -> {
                    uiState.localBlurSummary?.let {
                        Text("Diagnóstico local: $it", style = MaterialTheme.typography.labelSmall, color = SapphireBlue)
                    }
                    Text("Intensidad recuperación: ${(uiState.deblurRecovery * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = uiState.deblurRecovery, onValueChange = {
                        viewModel.updateDeblurParams(it, uiState.deblurSharpness, uiState.deblurDenoise, uiState.deblurTexturePreserve, uiState.deblurFaceProtect)
                    })
                    Text("Nitidez: ${(uiState.deblurSharpness * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = uiState.deblurSharpness, onValueChange = {
                        viewModel.updateDeblurParams(uiState.deblurRecovery, it, uiState.deblurDenoise, uiState.deblurTexturePreserve, uiState.deblurFaceProtect)
                    })
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Protección facial", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = uiState.deblurFaceProtect, onCheckedChange = {
                            viewModel.updateDeblurParams(uiState.deblurRecovery, uiState.deblurSharpness, uiState.deblurDenoise, uiState.deblurTexturePreserve, it)
                        })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.runDeblurPro(false, appSettings) },
                            enabled = uiState.sourceBitmap != null,
                            modifier = Modifier.weight(1f)
                        ) { Text("Deblur Local") }
                        Button(
                            onClick = { viewModel.runDeblurPro(true, appSettings) },
                            enabled = uiState.sourceBitmap != null,
                            modifier = Modifier.weight(1f)
                        ) { Text("Deblur Gemini") }
                    }
                }

                AiStudioTool.SUPER_RES -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 4).forEach { scale ->
                            FilterChip(
                                selected = uiState.superResScale == scale,
                                onClick = { viewModel.setSuperResParams(scale, uiState.superResFormat) },
                                label = { Text("${scale}x") }
                            )
                        }
                        listOf(OutputImageFormat.JPEG, OutputImageFormat.PNG, OutputImageFormat.WEBP).forEach { fmt ->
                            FilterChip(
                                selected = uiState.superResFormat == fmt,
                                onClick = { viewModel.setSuperResParams(uiState.superResScale, fmt) },
                                label = { Text(fmt.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.runSuperResolution(false, appSettings) }, enabled = uiState.sourceBitmap != null, modifier = Modifier.weight(1f)) {
                            Text("Escalar ${uiState.superResScale}x Local")
                        }
                        Button(onClick = { viewModel.runSuperResolution(true, appSettings) }, enabled = uiState.sourceBitmap != null, modifier = Modifier.weight(1f)) {
                            Text("Detalle Gemini")
                        }
                    }
                }

                AiStudioTool.DENOISE -> {
                    Text("Reducción de ruido: ${(uiState.denoiseStrength * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = uiState.denoiseStrength, onValueChange = { viewModel.setDenoiseParams(it, uiState.denoisePreserveGrain) })
                    Text("Conservar grano artístico: ${(uiState.denoisePreserveGrain * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = uiState.denoisePreserveGrain, onValueChange = { viewModel.setDenoiseParams(uiState.denoiseStrength, it) })
                    Button(onClick = { viewModel.runAiDenoise() }, enabled = uiState.sourceBitmap != null, modifier = Modifier.fillMaxWidth()) {
                        Text("Ejecutar AI Denoise")
                    }
                }

                AiStudioTool.PORTRAIT_AI -> {
                    Text("Mejora iluminación facial, balance de piel y ojos preservando la identidad.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.runPortraitEnhancement(false, appSettings) }, enabled = uiState.sourceBitmap != null, modifier = Modifier.weight(1f)) {
                            Text("Retrato Local")
                        }
                        Button(onClick = { viewModel.runPortraitEnhancement(true, appSettings) }, enabled = uiState.sourceBitmap != null, modifier = Modifier.weight(1f)) {
                            Text("Retrato Gemini")
                        }
                    }
                }

                AiStudioTool.OBJECT_REMOVER -> {
                    Text("Dibuja con el dedo sobre la imagen para marcar los objetos o personas que deseas eliminar (${uiState.maskBrushPoints.size} puntos).", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.clearMaskPoints() }) { Text("Limpiar") }
                        OutlinedButton(onClick = { viewModel.runObjectRemover(false, appSettings) }, enabled = uiState.sourceBitmap != null) { Text("Relleno Local") }
                        Button(onClick = { viewModel.runObjectRemover(true, appSettings) }, enabled = uiState.sourceBitmap != null) { Text("Inpainting Gemini") }
                    }
                }

                AiStudioTool.BACKGROUND_STUDIO -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        OutlinedButton(onClick = { viewModel.runBackgroundStudio("BLUR", appSettings) }, enabled = uiState.sourceBitmap != null) { Text("Desenfocar") }
                        OutlinedButton(onClick = { viewModel.runBackgroundStudio("STUDIO_LOCAL", appSettings) }, enabled = uiState.sourceBitmap != null) { Text("Estudio Oscuro") }
                        OutlinedButton(onClick = { viewModel.runBackgroundStudio("TRANSPARENT", appSettings) }, enabled = uiState.sourceBitmap != null) { Text("Transparente") }
                    }
                    OutlinedTextField(
                        value = uiState.backgroundPrompt,
                        onValueChange = viewModel::setBackgroundPrompt,
                        label = { Text("Descripción del nuevo fondo") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = { viewModel.runBackgroundStudio("PROMPT", appSettings) }, enabled = uiState.sourceBitmap != null, modifier = Modifier.fillMaxWidth()) {
                        Text("Sustituir fondo con Gemini")
                    }
                }

                AiStudioTool.PHOTO_RESTORE -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Colorear fotografía en blanco y negro", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = uiState.restoreColorizeBw, onCheckedChange = viewModel::setRestoreColorize)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.runPhotoRestore(false, appSettings) }, enabled = uiState.sourceBitmap != null, modifier = Modifier.weight(1f)) {
                            Text("Restaurar Local")
                        }
                        Button(onClick = { viewModel.runPhotoRestore(true, appSettings) }, enabled = uiState.sourceBitmap != null, modifier = Modifier.weight(1f)) {
                            Text("Restaurar Gemini")
                        }
                    }
                }

                AiStudioTool.GENERATIVE_EDIT -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(
                            "Mejora la iluminación sin modificar mi rostro",
                            "Haz que parezca una fotografía de estudio",
                            "Cambia el cielo por uno natural",
                            "Crea una iluminación cinematográfica"
                        ).forEach { suggestion ->
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.setGenerativePrompt(suggestion) },
                                label = { Text(suggestion, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = uiState.generativePrompt,
                        onValueChange = viewModel::setGenerativePrompt,
                        label = { Text("Instrucción para Gemini") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { viewModel.runGenerativeEdit(appSettings) },
                        enabled = uiState.sourceBitmap != null && uiState.generativePrompt.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Aplicar edición generativa")
                    }
                    if (uiState.generativeHistory.isNotEmpty()) {
                        Text("Historial secuencial: ${uiState.generativeHistory.joinToString(" → ")}", style = MaterialTheme.typography.labelSmall)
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
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.sendAssistantMessage(q, appSettings) },
                                label = { Text(q, fontSize = 11.sp) }
                            )
                        }
                    }
                    uiState.chatMessages.forEach { msg ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (msg.isUser) ElectricViolet.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(if (msg.isUser) "Tú" else "Asistente Lumina", style = MaterialTheme.typography.labelSmall, color = SapphireBlue)
                                Text(msg.text, style = MaterialTheme.typography.bodySmall)
                                if (msg.actionableAdjustment != null && msg.actionLabel != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(onClick = { viewModel.applyAssistantSuggestedAdjustment(msg.actionableAdjustment) }) {
                                        Text(msg.actionLabel, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = uiState.chatInput,
                            onValueChange = viewModel::setChatInput,
                            placeholder = { Text("Pregunta sobre esta foto...") },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = { viewModel.sendAssistantMessage(null, appSettings) },
                            enabled = uiState.sourceBitmap != null && uiState.chatInput.isNotBlank()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar pregunta")
                        }
                    }
                }
            }
        }
    }

    // Privacy Confirmation Dialog before Cloud Upload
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
