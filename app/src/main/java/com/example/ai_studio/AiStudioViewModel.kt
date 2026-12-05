package com.example.ai_studio

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai_deblur.LocalAiImageEngines
import com.example.core.MemoryOptimizer
import com.example.core.OutputImageFormat
import com.example.core.StorageManager
import com.example.data.local.preferences.LuminaAppSettings
import com.example.data.repository.MediaRepository
import com.example.domain.model.AiChatMessage
import com.example.domain.model.AiEnhancementPreset
import com.example.domain.model.AiImageDiagnostic
import com.example.domain.model.AiOperationState
import com.example.domain.model.AiStudioTool
import com.example.domain.model.EditorAdjustments
import com.example.editor.PhotoEditorEngine
import com.example.filters.FilterLibrary
import com.example.image_processing.ComputationalProcessor
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class AiStudioUiState(
    val selectedTool: AiStudioTool = AiStudioTool.AUTO_ENHANCE,
    val sourceUri: Uri? = null,
    val sourceBitmap: Bitmap? = null,
    val resultBitmap: Bitmap? = null,
    val operationState: AiOperationState = AiOperationState.Idle,
    val enhancementPreset: AiEnhancementPreset = AiEnhancementPreset.BALANCED,
    val enhanceIntensity: Float = 1.0f,
    // Deblur Pro params
    val deblurRecovery: Float = 0.7f,
    val deblurSharpness: Float = 0.5f,
    val deblurDenoise: Float = 0.4f,
    val deblurTexturePreserve: Float = 0.6f,
    val deblurFaceProtect: Boolean = true,
    val localBlurSummary: String? = null,
    // Super-Res params
    val superResScale: Int = 2,
    val superResFormat: OutputImageFormat = OutputImageFormat.JPEG,
    // Denoise params
    val denoiseStrength: Float = 0.65f,
    val denoisePreserveGrain: Float = 0.25f,
    // Object remover mask points
    val maskBrushPoints: List<Pair<Float, Float>> = emptyList(),
    // Background studio
    val backgroundPrompt: String = "Fondo de estudio profesional minimalista con iluminación suave",
    // Photo restore
    val restoreColorizeBw: Boolean = false,
    // Generative edit
    val generativePrompt: String = "",
    val generativeHistory: List<String> = emptyList(),
    // Assistant chat
    val chatMessages: List<AiChatMessage> = emptyList(),
    val chatInput: String = "",
    // Privacy confirmation dialog
    val pendingRemoteActionLabel: String? = null,
    val showRemoteConsentDialog: Boolean = false,
    val showBeforeOriginal: Boolean = false,
    val lastSavedUri: Uri? = null
)

class AiStudioViewModel(
    application: Application,
    private val mediaRepo: MediaRepository
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val aiRepo = LuminaAiRepository()

    private val _uiState = MutableStateFlow(AiStudioUiState())
    val uiState: StateFlow<AiStudioUiState> = _uiState.asStateFlow()

    private var activeAiJob: Job? = null
    private var pendingRemoteBlock: (() -> Unit)? = null
    private val geminiChatHistory = mutableListOf<Content>()

    fun selectTool(tool: AiStudioTool) {
        _uiState.update { it.copy(selectedTool = tool) }
    }

    fun loadSourceImage(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    sourceUri = uri,
                    operationState = AiOperationState.Loading("Cargando fotografía...", 0.1f),
                    maskBrushPoints = emptyList(),
                    resultBitmap = null
                )
            }
            val profile = MemoryOptimizer.inspectDeviceProfile(appContext)
            val bmp = MemoryOptimizer.decodeSampledBitmap(appContext, uri, profile.recommendedPreviewMaxDim)
            if (bmp == null) {
                _uiState.update { it.copy(operationState = AiOperationState.Error("No se pudo decodificar la fotografía.")) }
                return@launch
            }
            val blurMetrics = LocalAiImageEngines.analyzeLocalBlur(bmp)
            geminiChatHistory.clear()
            _uiState.update {
                it.copy(
                    sourceBitmap = bmp,
                    localBlurSummary = "${blurMetrics.blurTypeLabel} (severidad ${(blurMetrics.severityScore * 100).toInt()}%)" +
                        if (blurMetrics.isTooBlurredToRecoverFully) " — Desenfoque severo: la reconstrucción será estimada." else "",
                    operationState = AiOperationState.Idle
                )
            }
        }
    }

    fun cancelActiveOperation() {
        activeAiJob?.cancel()
        activeAiJob = null
        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
    }

    fun toggleCompareOriginal(show: Boolean) = _uiState.update { it.copy(showBeforeOriginal = show) }

    fun setEnhancementPreset(preset: AiEnhancementPreset) = _uiState.update { it.copy(enhancementPreset = preset) }
    fun setEnhanceIntensity(v: Float) = _uiState.update { it.copy(enhanceIntensity = v) }

    fun updateDeblurParams(recovery: Float, sharp: Float, denoise: Float, texture: Float, faceProtect: Boolean) {
        _uiState.update {
            it.copy(
                deblurRecovery = recovery,
                deblurSharpness = sharp,
                deblurDenoise = denoise,
                deblurTexturePreserve = texture,
                deblurFaceProtect = faceProtect
            )
        }
    }

    fun setSuperResParams(scale: Int, format: OutputImageFormat) {
        _uiState.update { it.copy(superResScale = scale, superResFormat = format) }
    }

    fun setDenoiseParams(strength: Float, preserveGrain: Float) {
        _uiState.update { it.copy(denoiseStrength = strength, denoisePreserveGrain = preserveGrain) }
    }

    fun addMaskPoint(xNorm: Float, yNorm: Float) {
        _uiState.update { it.copy(maskBrushPoints = it.maskBrushPoints + (xNorm to yNorm)) }
    }

    fun clearMaskPoints() = _uiState.update { it.copy(maskBrushPoints = emptyList()) }
    fun setBackgroundPrompt(p: String) = _uiState.update { it.copy(backgroundPrompt = p) }
    fun setRestoreColorize(colorize: Boolean) = _uiState.update { it.copy(restoreColorizeBw = colorize) }
    fun setGenerativePrompt(p: String) = _uiState.update { it.copy(generativePrompt = p) }
    fun setChatInput(t: String) = _uiState.update { it.copy(chatInput = t) }

    fun confirmRemoteConsentAndRun() {
        _uiState.update { it.copy(showRemoteConsentDialog = false, pendingRemoteActionLabel = null) }
        pendingRemoteBlock?.invoke()
        pendingRemoteBlock = null
    }

    fun dismissRemoteConsent() {
        _uiState.update { it.copy(showRemoteConsentDialog = false, pendingRemoteActionLabel = null) }
        pendingRemoteBlock = null
    }

    private fun checkNetworkAndGate(
        settings: LuminaAppSettings,
        actionLabel: String,
        action: () -> Unit
    ) {
        if (!MemoryOptimizer.isNetworkAvailable(appContext)) {
            _uiState.update {
                it.copy(
                    operationState = AiOperationState.Error(
                        "Sin conexión a Internet. Esta herramienta de Gemini requiere conexión; puedes usar las herramientas locales sin conexión.",
                        requiresInternet = true
                    )
                )
            }
            return
        }
        if (settings.aiWifiOnly && !MemoryOptimizer.isWifiConnected(appContext)) {
            _uiState.update {
                it.copy(
                    operationState = AiOperationState.Error(
                        "Ajustes configurado para IA remota solo por Wi-Fi. Conéctate a Wi-Fi o cambia el ajuste.",
                        requiresInternet = true
                    )
                )
            }
            return
        }
        if (settings.aiConfirmBeforeCloudUpload) {
            pendingRemoteBlock = action
            _uiState.update { it.copy(showRemoteConsentDialog = true, pendingRemoteActionLabel = actionLabel) }
        } else {
            action()
        }
    }

    // A. MEJORAR CON IA (Gemini analysis -> real corrections)
    fun runAutoEnhanceWithAi(settings: LuminaAppSettings) {
        val src = _uiState.value.sourceBitmap ?: return
        checkNetworkAndGate(settings, "Analizar y mejorar fotografía con Gemini") {
            activeAiJob?.cancel()
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Analizando escena con Gemini...", 0.3f)) }
                try {
                    val diag = aiRepo.analyzePhotoDiagnostic(src)
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Aplicando correcciones calibradas...", 0.75f)) }

                    val mult = _uiState.value.enhancementPreset.multiplier * _uiState.value.enhanceIntensity
                    val adj = EditorAdjustments(
                        exposure = (diag.suggestedExposure * mult).coerceIn(-1.5f, 1.5f),
                        contrast = (1f + (diag.suggestedContrast - 1f) * mult).coerceIn(0.75f, 1.5f),
                        saturation = (1f + (diag.suggestedSaturation - 1f) * mult).coerceIn(0.6f, 1.5f),
                        shadows = (diag.suggestedShadows * mult).coerceIn(-0.6f, 0.8f),
                        highlights = (diag.suggestedHighlights * mult).coerceIn(-0.8f, 0.5f),
                        sharpness = (diag.suggestedSharpness * mult).coerceIn(0f, 1f),
                        noiseReduction = (diag.suggestedDenoise * mult).coerceIn(0f, 0.9f),
                        activeFilterId = diag.recommendedFilterId.takeIf { id ->
                            FilterLibrary.builtInFilters.any { it.id == id }
                        },
                        activeFilterIntensity = 0.35f * _uiState.value.enhanceIntensity
                    )
                    val outBmp = PhotoEditorEngine.renderEditedBitmap(src, adj, FilterLibrary.builtInFilters)
                    logAiToRoom("MEJORAR CON IA", _uiState.value.enhancementPreset.label, diag.summary, isRemote = true)
                    _uiState.update {
                        it.copy(
                            resultBitmap = outBmp,
                            operationState = AiOperationState.Success(
                                message = "Mejora aplicada (${_uiState.value.enhancementPreset.label})",
                                resultBitmap = outBmp,
                                diagnostic = diag
                            )
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Error("Tiempo de espera agotado al analizar con Gemini.")) }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en análisis IA")) }
                }
            }
        }
    }

    // B. AI DEBLUR PRO (local + optional Gemini reconstruction)
    fun runDeblurPro(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        val src = _uiState.value.sourceBitmap ?: return
        val state = _uiState.value
        val blurMetrics = LocalAiImageEngines.analyzeLocalBlur(src)

        if (!useRemoteGemini) {
            activeAiJob?.cancel()
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Ejecutando Deblur Pro local...", 0.4f)) }
                val out = LocalAiImageEngines.applyLocalDeblurPro(
                    source = src,
                    recoveryStrength = state.deblurRecovery,
                    sharpness = state.deblurSharpness,
                    denoise = state.deblurDenoise,
                    texturePreserve = state.deblurTexturePreserve
                )
                logAiToRoom("AI Deblur Pro (Local)", blurMetrics.blurTypeLabel, "Recuperación local aplicada", isRemote = false)
                _uiState.update {
                    it.copy(
                        resultBitmap = out,
                        operationState = AiOperationState.Success(
                            message = "${blurMetrics.blurTypeLabel} — Procesado localmente.",
                            resultBitmap = out,
                            isEstimatedReconstruction = blurMetrics.isTooBlurredToRecoverFully
                        )
                    )
                }
            }
        } else {
            checkNetworkAndGate(settings, "Reconstrucción de enfoque con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Reconstruyendo nitidez con Gemini (30-60s)...", 0.4f)) }
                    try {
                        val instruction = "Reduce motion blur and out-of-focus softness while preserving real textures, natural skin, and original identity. " +
                            if (state.deblurFaceProtect) "Strictly protect facial features without inventing new attributes." else ""
                        val out = aiRepo.editOrRestoreImageWithGemini(src, instruction)
                        logAiToRoom("AI Deblur Pro (Gemini)", instruction, "Reconstrucción estimada completada", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                operationState = AiOperationState.Success(
                                    message = "Reconstrucción estimada completada (Gemini). Los detalles finos reconstruidos son estimados.",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true
                                )
                            )
                        }
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en Deblur Gemini")) }
                    }
                }
            }
        }
    }

    // C. SUPER RESOLUTION (2x / 4x local + Gemini detail option)
    fun runSuperResolution(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        val src = _uiState.value.sourceBitmap ?: return
        val scale = _uiState.value.superResScale
        if (!useRemoteGemini) {
            activeAiJob?.cancel()
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Escalando ${scale}x en dispositivo...", 0.5f)) }
                val profile = MemoryOptimizer.inspectDeviceProfile(appContext)
                val out = LocalAiImageEngines.applyLocalSuperResolution(
                    source = src,
                    scaleFactor = scale,
                    detailEnhance = 0.45f,
                    maxAllowedDim = profile.recommendedExportMaxDim
                )
                logAiToRoom("Super Resolution ${scale}x", "Local", "${out.width}x${out.height}", isRemote = false)
                _uiState.update {
                    it.copy(
                        resultBitmap = out,
                        operationState = AiOperationState.Success(
                            message = "Escalado ${scale}x completado (${out.width}×${out.height} px)",
                            resultBitmap = out
                        )
                    )
                }
            }
        } else {
            checkNetworkAndGate(settings, "Super Resolution ${scale}x con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Mejorando micro-detalles con Gemini...", 0.4f)) }
                    try {
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            src,
                            "Enhance resolution clarity, recover crisp natural edges and fine textures, reduce pixelation and JPEG artifacts without changing composition."
                        )
                        logAiToRoom("Super Resolution Gemini", "${scale}x", "Detalle mejorado", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                operationState = AiOperationState.Success(
                                    message = "Super Resolution Gemini completado (reconstrucción estimada)",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true
                                )
                            )
                        }
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en Super Resolution")) }
                    }
                }
            }
        }
    }

    // D. AI DENOISE
    fun runAiDenoise() {
        val src = _uiState.value.sourceBitmap ?: return
        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            _uiState.update { it.copy(operationState = AiOperationState.Loading("Limpiando ruido cromático y luminancia...", 0.5f)) }
            val out = LocalAiImageEngines.applyLocalDenoise(src, _uiState.value.denoiseStrength, _uiState.value.denoisePreserveGrain)
            logAiToRoom("AI Denoise", "Intensidad ${(_uiState.value.denoiseStrength * 100).toInt()}%", "Ruido reducido", isRemote = false)
            _uiState.update {
                it.copy(
                    resultBitmap = out,
                    operationState = AiOperationState.Success("Reducción de ruido aplicada", resultBitmap = out)
                )
            }
        }
    }

    // E. AI PORTRAIT ENHANCEMENT
    fun runPortraitEnhancement(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        val src = _uiState.value.sourceBitmap ?: return
        if (!useRemoteGemini) {
            activeAiJob?.cancel()
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Optimizando iluminación facial...", 0.5f)) }
                val out = ComputationalProcessor.applyPortraitComputational(src, bokehStrength = 0.35f, faceLight = 0.45f, skinSmooth = 0.25f)
                logAiToRoom("AI Portrait (Local)", "Luz facial natural", "Identidad preservada", isRemote = false)
                _uiState.update {
                    it.copy(
                        resultBitmap = out,
                        operationState = AiOperationState.Success("Retrato mejorado preservando rasgos reales", resultBitmap = out)
                    )
                }
            }
        } else {
            checkNetworkAndGate(settings, "Mejorar retrato de estudio con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Refinando iluminación facial con Gemini...", 0.4f)) }
                    try {
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            src,
                            "Improve portrait lighting, balance natural skin tones, lift facial shadows, enhance eye clarity naturally while strictly preserving the person's real face and identity."
                        )
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                operationState = AiOperationState.Success("Retrato mejorado con Gemini", resultBitmap = out)
                            )
                        }
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en AI Portrait")) }
                    }
                }
            }
        }
    }

    // F. AI OBJECT REMOVER
    fun runObjectRemover(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        val src = _uiState.value.sourceBitmap ?: return
        val points = _uiState.value.maskBrushPoints
        if (points.isEmpty()) {
            _uiState.update { it.copy(operationState = AiOperationState.Error("Pinta primero sobre la imagen la zona o elemento a eliminar.")) }
            return
        }
        if (!useRemoteGemini) {
            activeAiJob?.cancel()
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Eliminando selección localmente...", 0.5f)) }
                val out = LocalAiImageEngines.applyLocalPatchInpaint(src, points)
                logAiToRoom("AI Object Remover (Local)", "${points.size} puntos", "Relleno local", isRemote = false)
                _uiState.update {
                    it.copy(
                        resultBitmap = out,
                        operationState = AiOperationState.Success("Objeto eliminado (relleno local estimado)", resultBitmap = out, isEstimatedReconstruction = true)
                    )
                }
            }
        } else {
            checkNetworkAndGate(settings, "Eliminar objetos marcados con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Aplicando inpainting generativo con Gemini...", 0.4f)) }
                    try {
                        // Draw subtle red marker overlay on copy so Gemini sees exact region to remove
                        val annotated = src.copy(Bitmap.Config.ARGB_8888, true)
                        val canvas = android.graphics.Canvas(annotated)
                        val paint = android.graphics.Paint().apply {
                            color = android.graphics.Color.argb(180, 255, 45, 85)
                            style = android.graphics.Paint.Style.FILL
                        }
                        val rad = (kotlin.math.min(annotated.width, annotated.height) * 0.045f)
                        points.forEach { (nx, ny) ->
                            canvas.drawCircle(nx * annotated.width, ny * annotated.height, rad, paint)
                        }
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            annotated,
                            "Remove the objects or distractions highlighted in red translucent brush strokes and cleanly inpaint the background seamlessly so nothing remains of the red marks."
                        )
                        annotated.recycle()
                        logAiToRoom("AI Object Remover (Gemini)", "${points.size} zonas", "Inpainting completado", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                operationState = AiOperationState.Success("Elementos eliminados con Gemini (inpainting estimado)", resultBitmap = out, isEstimatedReconstruction = true)
                            )
                        }
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en Object Remover")) }
                    }
                }
            }
        }
    }

    // G. AI BACKGROUND STUDIO
    fun runBackgroundStudio(mode: String, settings: LuminaAppSettings) {
        val src = _uiState.value.sourceBitmap ?: return
        if (mode == "BLUR" || mode == "TRANSPARENT" || mode == "STUDIO_LOCAL") {
            activeAiJob?.cancel()
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Segmentando sujeto...", 0.5f)) }
                val effect = when (mode) {
                    "TRANSPARENT" -> com.example.domain.model.BackgroundStudioEffect.TRANSPARENT_CUTOUT
                    "STUDIO_LOCAL" -> com.example.domain.model.BackgroundStudioEffect.STUDIO_DARK
                    else -> com.example.domain.model.BackgroundStudioEffect.BOKEH_BLUR
                }
                val out = PhotoEditorEngine.renderEditedBitmap(
                    src,
                    EditorAdjustments(backgroundEffect = effect),
                    FilterLibrary.builtInFilters
                )
                _uiState.update {
                    it.copy(
                        resultBitmap = out,
                        operationState = AiOperationState.Success("Fondo procesado ($mode)", resultBitmap = out)
                    )
                }
            }
        } else {
            val prompt = _uiState.value.backgroundPrompt.ifBlank { "Studio backdrop" }
            checkNetworkAndGate(settings, "Cambiar fondo con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Sustituyendo fondo con Gemini...", 0.4f)) }
                    try {
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            src,
                            "Keep the main foreground subject completely intact and replace only the background with: $prompt. Match lighting naturally."
                        )
                        logAiToRoom("AI Background Studio", prompt, "Fondo sustituido", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                operationState = AiOperationState.Success("Fondo sustituido con Gemini", resultBitmap = out, isEstimatedReconstruction = true)
                            )
                        }
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en Background Studio")) }
                    }
                }
            }
        }
    }

    // H. AI PHOTO RESTORE
    fun runPhotoRestore(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        val src = _uiState.value.sourceBitmap ?: return
        val colorize = _uiState.value.restoreColorizeBw
        if (!useRemoteGemini) {
            activeAiJob?.cancel()
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Restaurando contraste y deterioro...", 0.5f)) }
                val out = LocalAiImageEngines.applyLocalPhotoRestore(src, colorize)
                _uiState.update {
                    it.copy(
                        resultBitmap = out,
                        operationState = AiOperationState.Success("Restauración local aplicada", resultBitmap = out)
                    )
                }
            }
        } else {
            checkNetworkAndGate(settings, "Restaurar fotografía antigua con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Restaurando fotografía con Gemini...", 0.4f)) }
                    try {
                        val instruction = buildString {
                            append("Restore this vintage or damaged photograph: remove scratches, dust spots, creases, and fading, recover natural contrast and sharpness while preserving authentic details.")
                            if (colorize) append(" Apply realistic, natural colorization to the black-and-white scene.")
                        }
                        val out = aiRepo.editOrRestoreImageWithGemini(src, instruction)
                        logAiToRoom("AI Photo Restore", instruction, "Fotografía restaurada", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                operationState = AiOperationState.Success("Fotografía restaurada (reconstrucción estimada)", resultBitmap = out, isEstimatedReconstruction = true)
                            )
                        }
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en restauración")) }
                    }
                }
            }
        }
    }

    // I. AI GENERATIVE EDITING (sequential prompts supported!)
    fun runGenerativeEdit(settings: LuminaAppSettings) {
        val prompt = _uiState.value.generativePrompt.trim()
        val base = _uiState.value.resultBitmap ?: _uiState.value.sourceBitmap ?: return
        if (prompt.isBlank()) return

        checkNetworkAndGate(settings, "Aplicar edición generativa: \"$prompt\"") {
            activeAiJob?.cancel()
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Ejecutando instrucción en Gemini...", 0.4f)) }
                try {
                    val out = aiRepo.editOrRestoreImageWithGemini(base, prompt)
                    logAiToRoom("AI Generative Edit", prompt, "Edición generativa aplicada", isRemote = true)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            generativeHistory = it.generativeHistory + prompt,
                            generativePrompt = "",
                            operationState = AiOperationState.Success("Instrucción aplicada", resultBitmap = out, isEstimatedReconstruction = true)
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en edición generativa")) }
                }
            }
        }
    }

    // J. AI PHOTO ASSISTANT (Streaming chat + actionable fix)
    fun sendAssistantMessage(questionOverride: String? = null, settings: LuminaAppSettings) {
        val src = _uiState.value.sourceBitmap ?: return
        val q = (questionOverride ?: _uiState.value.chatInput).trim()
        if (q.isBlank()) return

        checkNetworkAndGate(settings, "Consultar al asistente fotográfico Gemini") {
            activeAiJob?.cancel()
            val userMsg = AiChatMessage(UUID.randomUUID().toString(), isUser = true, text = q)
            _uiState.update {
                it.copy(
                    chatMessages = it.chatMessages + userMsg,
                    chatInput = if (questionOverride == null) "" else it.chatInput,
                    operationState = AiOperationState.Loading("Analizando fotografía...", 0.2f)
                )
            }

            activeAiJob = viewModelScope.launch {
                try {
                    val replyText = aiRepo.askAssistantStreaming(
                        bitmap = src,
                        history = geminiChatHistory.toList(),
                        userQuestion = q,
                        onPartialText = { partial ->
                            _uiState.update { it.copy(operationState = AiOperationState.Streaming(partial)) }
                        }
                    )
                    if (geminiChatHistory.isEmpty()) {
                        val payload = MemoryOptimizer.prepareForAiPayload(src, 1024)
                        geminiChatHistory.add(content("user") { image(payload); text(q) })
                    } else {
                        geminiChatHistory.add(content("user") { text(q) })
                    }
                    geminiChatHistory.add(content("model") { text(replyText) })

                    val botMsg = AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = replyText,
                        actionableAdjustment = inferQuickActionFromReply(replyText),
                        actionLabel = "Aplicar mejora sugerida"
                    )
                    _uiState.update {
                        it.copy(
                            chatMessages = it.chatMessages + botMsg,
                            operationState = AiOperationState.Idle
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Error("Tiempo agotado en asistente Gemini.")) }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en asistente Gemini")) }
                }
            }
        }
    }

    fun applyAssistantSuggestedAdjustment(adj: EditorAdjustments) {
        val src = _uiState.value.sourceBitmap ?: return
        viewModelScope.launch {
            val out = PhotoEditorEngine.renderEditedBitmap(src, adj, FilterLibrary.builtInFilters)
            _uiState.update {
                it.copy(
                    resultBitmap = out,
                    operationState = AiOperationState.Success("Recomendación del asistente aplicada", resultBitmap = out)
                )
            }
        }
    }

    private fun inferQuickActionFromReply(reply: String): EditorAdjustments {
        val low = reply.lowercase()
        return EditorAdjustments(
            exposure = if ("subexpuest" in low || "oscur" in low) 0.35f else if ("sobreexpuest" in low) -0.35f else 0.1f,
            contrast = if ("contraste" in low) 1.15f else 1.05f,
            shadows = if ("sombras" in low) 0.25f else 0.1f,
            sharpness = if ("nitidez" in low || "enfoque" in low) 0.35f else 0.15f,
            noiseReduction = if ("ruido" in low) 0.45f else 0.1f,
            activeFilterId = when {
                "cinematogr" in low -> "cin_teal_orange"
                "blanco y negro" in low -> "bw_classic"
                "retrato" in low -> "por_soft"
                else -> "nat_realistic"
            },
            activeFilterIntensity = 0.45f
        )
    }

    fun saveAiResultToGallery(settings: LuminaAppSettings) {
        val bmp = _uiState.value.resultBitmap ?: return
        val origUri = _uiState.value.sourceUri
        val fmt = if (_uiState.value.selectedTool == AiStudioTool.SUPER_RES) {
            _uiState.value.superResFormat
        } else {
            settings.exportFormat
        }
        viewModelScope.launch {
            val res = StorageManager.saveBitmapToGalleryAndLocal(
                context = appContext,
                bitmap = bmp,
                format = fmt,
                quality = settings.exportQuality,
                folderName = settings.photoFolderName,
                filePrefix = "AI"
            )
            res.onSuccess { (uri, bytes) ->
                mediaRepo.recordCapturedMedia(
                    uri = uri,
                    originalUri = origUri ?: uri,
                    displayName = uri.lastPathSegment ?: "AI_${System.currentTimeMillis()}",
                    mimeType = fmt.mimeType,
                    isAiEnhanced = true,
                    albumName = settings.photoFolderName,
                    captureMode = _uiState.value.selectedTool.name,
                    sizeBytes = bytes,
                    width = bmp.width,
                    height = bmp.height
                )
                _uiState.update {
                    it.copy(
                        lastSavedUri = uri,
                        operationState = AiOperationState.Success("Resultado guardado sin alterar el original", resultBitmap = bmp)
                    )
                }
            }.onFailure { e ->
                _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error al guardar")) }
            }
        }
    }

    private suspend fun logAiToRoom(tool: String, prompt: String, summary: String, isRemote: Boolean) {
        mediaRepo.logAiOperation(
            toolName = tool,
            promptText = prompt,
            sourceUri = _uiState.value.sourceUri?.toString().orEmpty(),
            outputUri = null,
            summary = summary,
            isRemoteGemini = isRemote
        )
    }
}
