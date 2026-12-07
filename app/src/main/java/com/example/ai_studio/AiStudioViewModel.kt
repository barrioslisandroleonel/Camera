package com.example.ai_studio

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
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
import com.example.domain.model.AiReconstructionOrigin
import com.example.domain.model.AiStudioTool
import com.example.domain.model.BackgroundStudioEffect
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
import kotlin.math.min

private const val TAG = "AiStudioViewModel"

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
    // Studio 2.0: Colorization, Light Correction & Detail Recovery
    val colorizeWarmth: Float = 0.35f,
    val colorizeVibrance: Float = 0.55f,
    val lightFillStrength: Float = 0.45f,
    val lightHighlightRecover: Float = 0.35f,
    val detailRecoveryStrength: Float = 0.6f,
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
    private var loadJob: Job? = null
    private var pendingRemoteBlock: (() -> Unit)? = null
    private val geminiChatHistory = mutableListOf<Content>()
    private var chatHistoryImage: Bitmap? = null

    fun selectTool(tool: AiStudioTool) {
        _uiState.update { it.copy(selectedTool = tool) }
    }

    fun loadSourceImage(uri: Uri) {
        activeAiJob?.cancel()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            clearChatHistoryInternal()
            _uiState.update {
                it.copy(
                    sourceUri = uri,
                    operationState = AiOperationState.Loading("Cargando fotografía...", 0.1f),
                    maskBrushPoints = emptyList(),
                    resultBitmap = null,
                    lastSavedUri = null,
                    showBeforeOriginal = false,
                    chatMessages = emptyList(),
                    chatInput = "",
                    generativeHistory = emptyList(),
                    generativePrompt = "",
                    localBlurSummary = null
                )
            }
            try {
                val profile = MemoryOptimizer.inspectDeviceProfile(appContext)
                val bmp = MemoryOptimizer.decodeSampledBitmap(appContext, uri, profile.recommendedPreviewMaxDim)
                if (bmp == null) {
                    _uiState.update { it.copy(operationState = AiOperationState.Error("No se pudo decodificar la fotografía.")) }
                    return@launch
                }
                val blurMetrics = LocalAiImageEngines.analyzeLocalBlur(bmp)
                _uiState.update {
                    it.copy(
                        sourceBitmap = bmp,
                        localBlurSummary = "${blurMetrics.blurTypeLabel} (severidad ${(blurMetrics.severityScore * 100).toInt()}%)" +
                            if (blurMetrics.isTooBlurredToRecoverFully) " — Desenfoque severo: la reconstrucción será estimada." else "",
                        operationState = AiOperationState.Idle
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error loading source image for AI Studio", e)
                _uiState.update {
                    it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error al cargar la fotografía."))
                }
            }
        }
    }

    fun isOperationBusy(): Boolean {
        val op = _uiState.value.operationState
        return op is AiOperationState.Loading || op is AiOperationState.Streaming
    }

    fun cancelActiveOperation() {
        activeAiJob?.cancel()
        activeAiJob = null
        pendingRemoteBlock = null
        _uiState.update {
            it.copy(
                operationState = AiOperationState.Idle,
                showRemoteConsentDialog = false,
                pendingRemoteActionLabel = null
            )
        }
    }

    fun clearResult() {
        _uiState.update { it.copy(resultBitmap = null, showBeforeOriginal = false, operationState = AiOperationState.Idle) }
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
        _uiState.update { it.copy(maskBrushPoints = it.maskBrushPoints + (xNorm.coerceIn(0f, 1f) to yNorm.coerceIn(0f, 1f))) }
    }

    fun undoLastMaskPoint() {
        _uiState.update {
            if (it.maskBrushPoints.isEmpty()) it
            else it.copy(maskBrushPoints = it.maskBrushPoints.dropLast(1))
        }
    }

    fun clearMaskPoints() = _uiState.update { it.copy(maskBrushPoints = emptyList()) }
    fun setBackgroundPrompt(p: String) = _uiState.update { it.copy(backgroundPrompt = p) }
    fun setRestoreColorize(colorize: Boolean) = _uiState.update { it.copy(restoreColorizeBw = colorize) }
    fun setColorizeParams(warmth: Float, vibrance: Float) = _uiState.update {
        it.copy(colorizeWarmth = warmth, colorizeVibrance = vibrance)
    }
    fun setLightCorrectionParams(fill: Float, highlightRecover: Float) = _uiState.update {
        it.copy(lightFillStrength = fill, lightHighlightRecover = highlightRecover)
    }
    fun setDetailRecoveryStrength(v: Float) = _uiState.update { it.copy(detailRecoveryStrength = v) }
    fun setGenerativePrompt(p: String) = _uiState.update { it.copy(generativePrompt = p) }
    fun setChatInput(t: String) = _uiState.update { it.copy(chatInput = t) }

    private fun emitGeminiFailure(error: Throwable, tool: AiStudioTool = _uiState.value.selectedTool) {
        val report = LuminaAiRepository.classifyAiFailure(error)
        _uiState.update {
            it.copy(
                operationState = AiOperationState.Error(
                    message = report.userMessage,
                    requiresInternet = report.requiresInternet,
                    appCheckFailed = report.isAppCheckError,
                    localFallbackAvailable = tool.supportsLocalFallback,
                    isRetryable = report.isRetryable
                )
            )
        }
    }

    fun runLocalFallbackForCurrentTool() {
        when (_uiState.value.selectedTool) {
            AiStudioTool.AUTO_ENHANCE -> runAutoEnhanceLocal()
            AiStudioTool.DEBLUR_PRO -> runDeblurPro(false, LuminaAppSettings())
            AiStudioTool.SUPER_RES -> runSuperResolution(false, LuminaAppSettings())
            AiStudioTool.DENOISE -> runAiDenoise()
            AiStudioTool.PORTRAIT_AI -> runPortraitEnhancement(false, LuminaAppSettings())
            AiStudioTool.OBJECT_REMOVER -> runObjectRemover(false, LuminaAppSettings())
            AiStudioTool.BACKGROUND_STUDIO -> runBackgroundStudio("BLUR", LuminaAppSettings())
            AiStudioTool.PHOTO_RESTORE -> runPhotoRestore(false, LuminaAppSettings())
            AiStudioTool.COLORIZATION -> runColorization(false, LuminaAppSettings())
            AiStudioTool.LIGHT_CORRECTION -> runLightCorrection(false, LuminaAppSettings())
            AiStudioTool.DETAIL_RECOVERY -> runDetailRecovery(false, LuminaAppSettings())
            AiStudioTool.GENERATIVE_EDIT, AiStudioTool.ASSISTANT_CHAT -> Unit
        }
    }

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
        if (isOperationBusy() || _uiState.value.showRemoteConsentDialog) return
        if (!MemoryOptimizer.isNetworkAvailable(appContext)) {
            _uiState.update {
                it.copy(
                    operationState = AiOperationState.Error(
                        "Sin conexión a Internet. Esta herramienta de Gemini requiere conexión; puedes usar las herramientas locales sin conexión.",
                        requiresInternet = true,
                        localFallbackAvailable = it.selectedTool.supportsLocalFallback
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
                        requiresInternet = true,
                        localFallbackAvailable = it.selectedTool.supportsLocalFallback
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

    // A. MEJORAR CON IA (Local instant auto-enhance + Gemini analysis)
    fun runAutoEnhanceLocal() {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        val preset = _uiState.value.enhancementPreset
        val intensity = _uiState.value.enhanceIntensity
        activeAiJob = viewModelScope.launch {
            _uiState.update { it.copy(operationState = AiOperationState.Loading("Analizando escena localmente...", 0.4f)) }
            try {
                val t0 = System.currentTimeMillis()
                val outBmp = LocalAiImageEngines.applyLocalAutoEnhance(src, preset.multiplier, intensity)
                val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                logAiToRoom("MEJORAR LOCAL", preset.label, "Balance tonal automático local", isRemote = false)
                _uiState.update {
                    it.copy(
                        resultBitmap = outBmp,
                        showBeforeOriginal = false,
                        operationState = AiOperationState.Success(
                            message = "Mejora local aplicada (${preset.label})",
                            resultBitmap = outBmp,
                            processingTimeMs = elapsed,
                            outputWidth = outBmp.width,
                            outputHeight = outBmp.height
                        )
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Error in local auto enhance", e)
                _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en mejora local")) }
            }
        }
    }

    fun runAutoEnhanceWithAi(settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        checkNetworkAndGate(settings, "Analizar y mejorar fotografía con Gemini") {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Analizando escena con Gemini...", 0.3f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val diag = aiRepo.analyzePhotoDiagnostic(src)
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Aplicando correcciones calibradas...", 0.75f)) }

                    val adj = buildAdjustmentsFromDiagnostic(
                        diag = diag,
                        preset = _uiState.value.enhancementPreset,
                        intensity = _uiState.value.enhanceIntensity
                    )
                    val outBmp = PhotoEditorEngine.renderEditedBitmap(src, adj, FilterLibrary.builtInFilters)
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("MEJORAR CON IA", _uiState.value.enhancementPreset.label, diag.summary, isRemote = true)
                    _uiState.update {
                        it.copy(
                            resultBitmap = outBmp,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "Mejora aplicada (${_uiState.value.enhancementPreset.label})",
                                resultBitmap = outBmp,
                                diagnostic = diag,
                                reconstructionOrigin = AiReconstructionOrigin.COMPUTATIONAL_HYBRID,
                                processingTimeMs = elapsed,
                                outputWidth = outBmp.width,
                                outputHeight = outBmp.height
                            )
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.w(TAG, "Gemini auto-enhance timed out", e)
                    emitGeminiFailure(e, AiStudioTool.AUTO_ENHANCE)
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Gemini auto-enhance failed", e)
                    emitGeminiFailure(e, AiStudioTool.AUTO_ENHANCE)
                }
            }
        }
    }

    // B. AI DEBLUR PRO (local + optional Gemini reconstruction)
    fun runDeblurPro(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        val state = _uiState.value
        val blurMetrics = LocalAiImageEngines.analyzeLocalBlur(src)

        if (!useRemoteGemini) {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Ejecutando Deblur Pro local...", 0.4f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val out = LocalAiImageEngines.applyLocalDeblurPro(
                        source = src,
                        recoveryStrength = state.deblurRecovery,
                        sharpness = state.deblurSharpness,
                        denoise = state.deblurDenoise,
                        texturePreserve = state.deblurTexturePreserve
                    )
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("AI Deblur Pro (Local)", blurMetrics.blurTypeLabel, "Recuperación local aplicada", isRemote = false)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "${blurMetrics.blurTypeLabel} — Procesado localmente.",
                                resultBitmap = out,
                                isEstimatedReconstruction = blurMetrics.isTooBlurredToRecoverFully,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local Deblur Pro failed", e)
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en Deblur local")) }
                }
            }
        } else {
            checkNetworkAndGate(settings, "Reconstrucción de enfoque con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Reconstruyendo nitidez con Gemini (30-60s)...", 0.4f)) }
                    try {
                        val t0 = System.currentTimeMillis()
                        val instruction = "Reduce motion blur and out-of-focus softness while preserving real textures, natural skin, and original identity. " +
                            if (state.deblurFaceProtect) "Strictly protect facial features without inventing new attributes." else ""
                        val out = aiRepo.editOrRestoreImageWithGemini(src, instruction)
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        logAiToRoom("AI Deblur Pro (Gemini)", instruction, "Reconstrucción estimada completada", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                showBeforeOriginal = false,
                                operationState = AiOperationState.Success(
                                    message = "Reconstrucción estimada completada (Gemini). Los detalles finos reconstruidos son estimados.",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true,
                                    reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                    processingTimeMs = elapsed,
                                    outputWidth = out.width,
                                    outputHeight = out.height
                                )
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        Log.w(TAG, "Gemini Deblur timed out", e)
                        emitGeminiFailure(e, AiStudioTool.DEBLUR_PRO)
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Gemini Deblur failed", e)
                        emitGeminiFailure(e, AiStudioTool.DEBLUR_PRO)
                    }
                }
            }
        }
    }

    // C. SUPER RESOLUTION (2x / 4x local + Gemini detail option)
    fun runSuperResolution(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        val scale = _uiState.value.superResScale
        if (!useRemoteGemini) {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Escalando ${scale}x en dispositivo...", 0.5f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val profile = MemoryOptimizer.inspectDeviceProfile(appContext)
                    val out = LocalAiImageEngines.applyLocalSuperResolution(
                        source = src,
                        scaleFactor = scale,
                        detailEnhance = 0.45f,
                        maxAllowedDim = profile.recommendedExportMaxDim
                    )
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("Super Resolution ${scale}x", "Local", "${out.width}x${out.height}", isRemote = false)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "Escalado ${scale}x completado (${out.width}×${out.height} px)",
                                resultBitmap = out,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local Super Resolution failed", e)
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en escalado local")) }
                }
            }
        } else {
            checkNetworkAndGate(settings, "Super Resolution ${scale}x con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Mejorando micro-detalles con Gemini...", 0.4f)) }
                    try {
                        val t0 = System.currentTimeMillis()
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            src,
                            "Enhance resolution clarity, recover crisp natural edges and fine textures, reduce pixelation and JPEG artifacts without changing composition."
                        )
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        logAiToRoom("Super Resolution Gemini", "${scale}x", "Detalle mejorado", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                showBeforeOriginal = false,
                                operationState = AiOperationState.Success(
                                    message = "Super Resolution Gemini completado (reconstrucción estimada)",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true,
                                    reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                    processingTimeMs = elapsed,
                                    outputWidth = out.width,
                                    outputHeight = out.height
                                )
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        Log.w(TAG, "Gemini Super Resolution timed out", e)
                        emitGeminiFailure(e, AiStudioTool.SUPER_RES)
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Gemini Super Resolution failed", e)
                        emitGeminiFailure(e, AiStudioTool.SUPER_RES)
                    }
                }
            }
        }
    }

    // D. AI DENOISE
    fun runAiDenoise() {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        activeAiJob = viewModelScope.launch {
            _uiState.update { it.copy(operationState = AiOperationState.Loading("Limpiando ruido cromático y luminancia...", 0.5f)) }
            try {
                val t0 = System.currentTimeMillis()
                val out = LocalAiImageEngines.applyLocalDenoise(src, _uiState.value.denoiseStrength, _uiState.value.denoisePreserveGrain)
                val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                logAiToRoom("AI Denoise", "Intensidad ${(_uiState.value.denoiseStrength * 100).toInt()}%", "Ruido reducido", isRemote = false)
                _uiState.update {
                    it.copy(
                        resultBitmap = out,
                        showBeforeOriginal = false,
                        operationState = AiOperationState.Success(
                            message = "Reducción de ruido aplicada",
                            resultBitmap = out,
                            processingTimeMs = elapsed,
                            outputWidth = out.width,
                            outputHeight = out.height
                        )
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Local AI Denoise failed", e)
                _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error al reducir ruido")) }
            }
        }
    }

    // E. AI PORTRAIT ENHANCEMENT
    fun runPortraitEnhancement(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        if (!useRemoteGemini) {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Optimizando iluminación facial...", 0.5f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val out = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        ComputationalProcessor.applyPortraitComputational(src, bokehStrength = 0.35f, faceLight = 0.45f, skinSmooth = 0.25f)
                    }
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("AI Portrait (Local)", "Luz facial natural", "Identidad preservada", isRemote = false)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "Retrato mejorado preservando rasgos reales",
                                resultBitmap = out,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local Portrait AI failed", e)
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en Retrato local")) }
                }
            }
        } else {
            checkNetworkAndGate(settings, "Mejorar retrato de estudio con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Refinando iluminación facial con Gemini...", 0.4f)) }
                    try {
                        val t0 = System.currentTimeMillis()
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            src,
                            "Improve portrait lighting, balance natural skin tones, lift facial shadows, enhance eye clarity naturally while strictly preserving the person's real face and identity."
                        )
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        logAiToRoom("AI Portrait (Gemini)", "Iluminación estudio", "Retrato mejorado", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                showBeforeOriginal = false,
                                operationState = AiOperationState.Success(
                                    message = "Retrato mejorado con Gemini",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true,
                                    reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                    processingTimeMs = elapsed,
                                    outputWidth = out.width,
                                    outputHeight = out.height
                                )
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        Log.w(TAG, "Gemini Portrait timed out", e)
                        emitGeminiFailure(e, AiStudioTool.PORTRAIT_AI)
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Gemini Portrait failed", e)
                        emitGeminiFailure(e, AiStudioTool.PORTRAIT_AI)
                    }
                }
            }
        }
    }

    // F. AI OBJECT REMOVER
    fun runObjectRemover(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        val points = _uiState.value.maskBrushPoints
        if (points.isEmpty()) {
            _uiState.update { it.copy(operationState = AiOperationState.Error("Pinta primero sobre la imagen la zona o elemento a eliminar.")) }
            return
        }
        if (!useRemoteGemini) {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Eliminando selección localmente...", 0.5f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val out = LocalAiImageEngines.applyLocalPatchInpaint(src, points)
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("AI Object Remover (Local)", "${points.size} puntos", "Relleno local", isRemote = false)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "Objeto eliminado (relleno local estimado)",
                                resultBitmap = out,
                                isEstimatedReconstruction = true,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local Object Remover failed", e)
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en relleno local")) }
                }
            }
        } else {
            checkNetworkAndGate(settings, "Eliminar objetos marcados con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Aplicando inpainting generativo con Gemini...", 0.4f)) }
                    var annotated: Bitmap? = null
                    try {
                        val t0 = System.currentTimeMillis()
                        annotated = src.copy(Bitmap.Config.ARGB_8888, true)
                        val canvas = android.graphics.Canvas(annotated)
                        val paint = android.graphics.Paint().apply {
                            color = android.graphics.Color.argb(180, 255, 45, 85)
                            style = android.graphics.Paint.Style.FILL
                        }
                        val rad = (min(annotated.width, annotated.height) * 0.045f)
                        points.forEach { (nx, ny) ->
                            canvas.drawCircle(nx * annotated.width, ny * annotated.height, rad, paint)
                        }
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            annotated,
                            "Remove the objects or distractions highlighted in red translucent brush strokes and cleanly inpaint the background seamlessly so nothing remains of the red marks."
                        )
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        logAiToRoom("AI Object Remover (Gemini)", "${points.size} zonas", "Inpainting completado", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                showBeforeOriginal = false,
                                operationState = AiOperationState.Success(
                                    message = "Elementos eliminados con Gemini (inpainting estimado)",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true,
                                    reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                    processingTimeMs = elapsed,
                                    outputWidth = out.width,
                                    outputHeight = out.height
                                )
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        Log.w(TAG, "Gemini Object Remover timed out", e)
                        emitGeminiFailure(e, AiStudioTool.OBJECT_REMOVER)
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Gemini Object Remover failed", e)
                        emitGeminiFailure(e, AiStudioTool.OBJECT_REMOVER)
                    } finally {
                        if (annotated != null && annotated !== src && !annotated.isRecycled) annotated.recycle()
                    }
                }
            }
        }
    }

    // G. AI BACKGROUND STUDIO
    fun runBackgroundStudio(mode: String, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        if (mode == "BLUR" || mode == "TRANSPARENT" || mode == "STUDIO_LOCAL") {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Segmentando sujeto...", 0.5f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val effect = when (mode) {
                        "TRANSPARENT" -> BackgroundStudioEffect.TRANSPARENT_CUTOUT
                        "STUDIO_LOCAL" -> BackgroundStudioEffect.STUDIO_DARK
                        else -> BackgroundStudioEffect.BOKEH_BLUR
                    }
                    val out = PhotoEditorEngine.renderEditedBitmap(
                        src,
                        EditorAdjustments(backgroundEffect = effect),
                        FilterLibrary.builtInFilters
                    )
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("AI Background Studio (Local)", mode, "Fondo procesado localmente", isRemote = false)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "Fondo procesado (${effect.label})",
                                resultBitmap = out,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local Background Studio failed", e)
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error al procesar fondo")) }
                }
            }
        } else {
            val prompt = _uiState.value.backgroundPrompt.ifBlank { "Studio backdrop" }
            checkNetworkAndGate(settings, "Cambiar fondo con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Sustituyendo fondo con Gemini...", 0.4f)) }
                    try {
                        val t0 = System.currentTimeMillis()
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            src,
                            "Keep the main foreground subject completely intact and replace only the background with: $prompt. Match lighting naturally."
                        )
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        logAiToRoom("AI Background Studio", prompt, "Fondo sustituido", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                showBeforeOriginal = false,
                                operationState = AiOperationState.Success(
                                    message = "Fondo sustituido con Gemini",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true,
                                    reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                    processingTimeMs = elapsed,
                                    outputWidth = out.width,
                                    outputHeight = out.height
                                )
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        Log.w(TAG, "Gemini Background Studio timed out", e)
                        emitGeminiFailure(e, AiStudioTool.BACKGROUND_STUDIO)
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Gemini Background Studio failed", e)
                        emitGeminiFailure(e, AiStudioTool.BACKGROUND_STUDIO)
                    }
                }
            }
        }
    }

    // H. AI PHOTO RESTORE
    fun runPhotoRestore(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        val colorize = _uiState.value.restoreColorizeBw
        if (!useRemoteGemini) {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Restaurando contraste y deterioro...", 0.5f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val out = LocalAiImageEngines.applyLocalPhotoRestore(src, colorize)
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("AI Photo Restore (Local)", if (colorize) "Con color cálido" else "Sin colorizar", "Restauración local", isRemote = false)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "Restauración local aplicada",
                                resultBitmap = out,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local Photo Restore failed", e)
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en restauración local")) }
                }
            }
        } else {
            checkNetworkAndGate(settings, "Restaurar fotografía antigua con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Restaurando fotografía con Gemini...", 0.4f)) }
                    try {
                        val t0 = System.currentTimeMillis()
                        val instruction = buildString {
                            append("Restore this vintage or damaged photograph: remove scratches, dust spots, creases, and fading, recover natural contrast and sharpness while preserving authentic details.")
                            if (colorize) append(" Apply realistic, natural colorization to the black-and-white scene.")
                        }
                        val out = aiRepo.editOrRestoreImageWithGemini(src, instruction)
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        logAiToRoom("AI Photo Restore", instruction, "Fotografía restaurada", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                showBeforeOriginal = false,
                                operationState = AiOperationState.Success(
                                    message = "Fotografía restaurada (reconstrucción estimada)",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true,
                                    reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                    processingTimeMs = elapsed,
                                    outputWidth = out.width,
                                    outputHeight = out.height
                                )
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        Log.w(TAG, "Gemini Photo Restore timed out", e)
                        emitGeminiFailure(e, AiStudioTool.PHOTO_RESTORE)
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Gemini Photo Restore failed", e)
                        emitGeminiFailure(e, AiStudioTool.PHOTO_RESTORE)
                    }
                }
            }
        }
    }

    // I. AI COLORIZATION (Local luminance-guided + Gemini authentic colorization)
    fun runColorization(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        val state = _uiState.value
        if (!useRemoteGemini) {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Reconstruyendo cromaticidad localmente...", 0.5f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val out = LocalAiImageEngines.applyLocalColorization(src, state.colorizeWarmth, state.colorizeVibrance)
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("AI Colorización (Local)", "Calidez ${(state.colorizeWarmth * 100).toInt()}%", "Colorización local", isRemote = false)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "Colorización tonal aplicada localmente",
                                resultBitmap = out,
                                reconstructionOrigin = AiReconstructionOrigin.COMPUTATIONAL_HYBRID,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local Colorization failed", e)
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en colorización local")) }
                }
            }
        } else {
            checkNetworkAndGate(settings, "Colorizar fotografía con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Colorizando escena con Gemini...", 0.4f)) }
                    try {
                        val t0 = System.currentTimeMillis()
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            src,
                            "Colorize this photograph naturally and realistically, preserving true shadows, textures, skin tones, foliage, and authentic lighting without artificial oversaturation."
                        )
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        logAiToRoom("AI Colorización (Gemini)", "Colorización realista", "Colorización completada", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                showBeforeOriginal = false,
                                operationState = AiOperationState.Success(
                                    message = "Colorización completada con Gemini",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true,
                                    reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                    processingTimeMs = elapsed,
                                    outputWidth = out.width,
                                    outputHeight = out.height
                                )
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        emitGeminiFailure(e, AiStudioTool.COLORIZATION)
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Gemini Colorization failed", e)
                        emitGeminiFailure(e, AiStudioTool.COLORIZATION)
                    }
                }
            }
        }
    }

    // J. AI LIGHT CORRECTION (Backlit shadow recovery + directional fill)
    fun runLightCorrection(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        val state = _uiState.value
        if (!useRemoteGemini) {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Equilibrando luz y rango dinámico...", 0.5f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val out = LocalAiImageEngines.applyLocalLightCorrection(src, state.lightFillStrength, state.lightHighlightRecover)
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("AI Luz y Rango (Local)", "Relleno ${(state.lightFillStrength * 100).toInt()}%", "Balance dinámico local", isRemote = false)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "Corrección de luz y rango dinámico aplicada",
                                resultBitmap = out,
                                reconstructionOrigin = AiReconstructionOrigin.OPTICAL_LOCAL_RECOVERY,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local Light Correction failed", e)
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en corrección de luz")) }
                }
            }
        } else {
            checkNetworkAndGate(settings, "Reiluminar escena con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Optimizando iluminación con Gemini...", 0.4f)) }
                    try {
                        val t0 = System.currentTimeMillis()
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            src,
                            "Correct harsh backlighting and uneven exposure: gently recover subject shadow detail, tame clipped highlights, and balance studio-quality natural fill lighting without altering scene objects."
                        )
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        logAiToRoom("AI Luz y Rango (Gemini)", "Reiluminación", "Completado", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                showBeforeOriginal = false,
                                operationState = AiOperationState.Success(
                                    message = "Iluminación balanceada con Gemini",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true,
                                    reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                    processingTimeMs = elapsed,
                                    outputWidth = out.width,
                                    outputHeight = out.height
                                )
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        emitGeminiFailure(e, AiStudioTool.LIGHT_CORRECTION)
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Gemini Light Correction failed", e)
                        emitGeminiFailure(e, AiStudioTool.LIGHT_CORRECTION)
                    }
                }
            }
        }
    }

    // K. AI DETAIL RECOVERY (Multi-scale microtexture restoration)
    fun runDetailRecovery(useRemoteGemini: Boolean, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        val strength = _uiState.value.detailRecoveryStrength
        if (!useRemoteGemini) {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Recuperando microtexturas sin halos...", 0.5f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val out = LocalAiImageEngines.applyLocalDetailRecovery(src, detailStrength = strength)
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("AI Detalle Pro (Local)", "Fuerza ${(strength * 100).toInt()}%", "Microtextura recuperada", isRemote = false)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            operationState = AiOperationState.Success(
                                message = "Microtexturas ópticas recuperadas sin halos",
                                resultBitmap = out,
                                reconstructionOrigin = AiReconstructionOrigin.OPTICAL_LOCAL_RECOVERY,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Local Detail Recovery failed", e)
                    _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "Error en recuperación de detalle")) }
                }
            }
        } else {
            checkNetworkAndGate(settings, "Recuperar micro-detalles con Gemini") {
                activeAiJob?.cancel()
                activeAiJob = viewModelScope.launch {
                    _uiState.update { it.copy(operationState = AiOperationState.Loading("Recuperando micro-detalles con Gemini...", 0.4f)) }
                    try {
                        val t0 = System.currentTimeMillis()
                        val out = aiRepo.editOrRestoreImageWithGemini(
                            src,
                            "Recover fine natural fabric, architecture, and surface textures without sharpening halos or synthetic plastic skin effects."
                        )
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        logAiToRoom("AI Detalle Pro (Gemini)", "Recuperación microtextura", "Completado", isRemote = true)
                        _uiState.update {
                            it.copy(
                                resultBitmap = out,
                                showBeforeOriginal = false,
                                operationState = AiOperationState.Success(
                                    message = "Micro-detalles reconstruidos con Gemini",
                                    resultBitmap = out,
                                    isEstimatedReconstruction = true,
                                    reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                    processingTimeMs = elapsed,
                                    outputWidth = out.width,
                                    outputHeight = out.height
                                )
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        emitGeminiFailure(e, AiStudioTool.DETAIL_RECOVERY)
                    } catch (e: CancellationException) {
                        _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Gemini Detail Recovery failed", e)
                        emitGeminiFailure(e, AiStudioTool.DETAIL_RECOVERY)
                    }
                }
            }
        }
    }

    // L. AI GENERATIVE EDITING (sequential prompts supported!)
    fun runGenerativeEdit(settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val prompt = _uiState.value.generativePrompt.trim()
        val base = _uiState.value.resultBitmap ?: _uiState.value.sourceBitmap ?: return
        if (prompt.isBlank()) return

        checkNetworkAndGate(settings, "Aplicar edición generativa: \"$prompt\"") {
            activeAiJob = viewModelScope.launch {
                _uiState.update { it.copy(operationState = AiOperationState.Loading("Ejecutando instrucción en Gemini...", 0.4f)) }
                try {
                    val t0 = System.currentTimeMillis()
                    val out = aiRepo.editOrRestoreImageWithGemini(base, prompt)
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    logAiToRoom("AI Generative Edit", prompt, "Edición generativa aplicada", isRemote = true)
                    _uiState.update {
                        it.copy(
                            resultBitmap = out,
                            showBeforeOriginal = false,
                            generativeHistory = it.generativeHistory + prompt,
                            generativePrompt = "",
                            operationState = AiOperationState.Success(
                                message = "Instrucción aplicada",
                                resultBitmap = out,
                                isEstimatedReconstruction = true,
                                reconstructionOrigin = AiReconstructionOrigin.GENERATIVE_RECONSTRUCTED,
                                processingTimeMs = elapsed,
                                outputWidth = out.width,
                                outputHeight = out.height
                            )
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.w(TAG, "Gemini Generative Edit timed out", e)
                    emitGeminiFailure(e, AiStudioTool.GENERATIVE_EDIT)
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Gemini Generative Edit failed", e)
                    emitGeminiFailure(e, AiStudioTool.GENERATIVE_EDIT)
                }
            }
        }
    }

    // J. AI PHOTO ASSISTANT (Streaming chat + actionable fix)
    fun sendAssistantMessage(questionOverride: String? = null, settings: LuminaAppSettings) {
        if (isOperationBusy()) return
        val src = _uiState.value.sourceBitmap ?: return
        val q = (questionOverride ?: _uiState.value.chatInput).trim()
        if (q.isBlank()) return

        checkNetworkAndGate(settings, "Consultar al asistente fotográfico Gemini") {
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
                        chatHistoryImage = payload
                        geminiChatHistory.add(content("user") { image(payload); text(q) })
                    } else {
                        geminiChatHistory.add(content("user") { text(q) })
                    }
                    geminiChatHistory.add(content("model") { text(replyText) })

                    // Cap history to 12 entries while preserving initial image turn [0,1]
                    while (geminiChatHistory.size > 12) {
                        geminiChatHistory.removeAt(2)
                        geminiChatHistory.removeAt(2)
                    }

                    val botMsg = AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = replyText,
                        actionableAdjustment = inferQuickActionFromReply(replyText),
                        actionLabel = "Aplicar mejora sugerida"
                    )
                    logAiToRoom("Asistente Fotográfico IA", q, replyText.take(160), isRemote = true)
                    _uiState.update {
                        it.copy(
                            chatMessages = it.chatMessages + botMsg,
                            operationState = AiOperationState.Idle
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.w(TAG, "Gemini chat timed out", e)
                    emitGeminiFailure(e, AiStudioTool.ASSISTANT_CHAT)
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(operationState = AiOperationState.Idle) }
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Gemini chat failed", e)
                    emitGeminiFailure(e, AiStudioTool.ASSISTANT_CHAT)
                }
            }
        }
    }

    fun applyAssistantSuggestedAdjustment(adj: EditorAdjustments) {
        val src = _uiState.value.sourceBitmap ?: return
        viewModelScope.launch {
            try {
                val t0 = System.currentTimeMillis()
                val out = PhotoEditorEngine.renderEditedBitmap(src, adj, FilterLibrary.builtInFilters)
                val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                _uiState.update {
                    it.copy(
                        resultBitmap = out,
                        showBeforeOriginal = false,
                        operationState = AiOperationState.Success(
                            message = "Recomendación del asistente aplicada",
                            resultBitmap = out,
                            processingTimeMs = elapsed,
                            outputWidth = out.width,
                            outputHeight = out.height
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to apply assistant suggestion", e)
                _uiState.update { it.copy(operationState = AiOperationState.Error(e.localizedMessage ?: "No se pudo aplicar recomendación")) }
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

    fun buildAdjustmentsFromDiagnostic(
        diag: AiImageDiagnostic,
        preset: AiEnhancementPreset = _uiState.value.enhancementPreset,
        intensity: Float = _uiState.value.enhanceIntensity
    ): EditorAdjustments {
        val mult = preset.multiplier * intensity
        return EditorAdjustments(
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
            activeFilterIntensity = (0.35f * intensity).coerceIn(0f, 1f)
        )
    }

    fun saveAiResultToGallery(
        settings: LuminaAppSettings,
        onSaved: ((savedUri: Uri, originalUri: Uri?) -> Unit)? = null
    ) {
        val bmp = _uiState.value.resultBitmap ?: return
        val origUri = _uiState.value.sourceUri
        val fmt = if (_uiState.value.selectedTool == AiStudioTool.SUPER_RES) {
            _uiState.value.superResFormat
        } else {
            settings.exportFormat
        }
        viewModelScope.launch {
            val res = StorageManager.saveBitmapWithMetadata(
                context = appContext,
                bitmap = bmp,
                format = fmt,
                quality = settings.exportQuality,
                folderName = settings.photoFolderName,
                filePrefix = "AI"
            )
            res.onSuccess { saved ->
                mediaRepo.recordCapturedMedia(
                    uri = saved.uri,
                    originalUri = origUri ?: saved.losslessMasterUri ?: saved.uri,
                    displayName = saved.uri.lastPathSegment ?: "AI_${System.currentTimeMillis()}",
                    mimeType = saved.effectiveFormat.mimeType,
                    isAiEnhanced = true,
                    albumName = settings.photoFolderName,
                    captureMode = _uiState.value.selectedTool.name,
                    sizeBytes = saved.sizeBytes,
                    width = bmp.width,
                    height = bmp.height
                )
                _uiState.update {
                    it.copy(
                        lastSavedUri = saved.uri,
                        operationState = AiOperationState.Success("Resultado guardado sin alterar el original", resultBitmap = bmp)
                    )
                }
                onSaved?.invoke(saved.uri, origUri)
            }.onFailure { e ->
                Log.e(TAG, "Error saving AI result", e)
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

    private fun clearChatHistoryInternal() {
        geminiChatHistory.clear()
        chatHistoryImage?.let { if (!it.isRecycled) it.recycle() }
        chatHistoryImage = null
    }

    override fun onCleared() {
        super.onCleared()
        clearChatHistoryInternal()
    }
}
