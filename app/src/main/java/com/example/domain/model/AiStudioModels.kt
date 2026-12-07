package com.example.domain.model

import android.graphics.Bitmap

enum class AiEnhancementPreset(val label: String, val multiplier: Float) {
    SOFT("Suave", 0.6f),
    BALANCED("Equilibrado", 1.0f),
    INTENSE("Intenso", 1.35f),
    PRO_QUALITY("Calidad Pro", 1.2f),
    ADVANCED_RESTORE("Restauración Avanzada", 1.4f)
}

enum class AiStudioTool(val label: String, val subtitle: String, val supportsLocalFallback: Boolean = true) {
    AUTO_ENHANCE("Mejorar con IA", "Análisis integral y corrección automática", true),
    DEBLUR_PRO("AI Deblur Pro", "Recuperación de nitidez y desenfoque", true),
    SUPER_RES("Super Resolution", "Escalado inteligente 2x / 4x", true),
    DENOISE("AI Denoise", "Limpieza nocturna y alto ISO", true),
    PORTRAIT_AI("AI Portrait", "Luz facial natural y definición", true),
    OBJECT_REMOVER("Quitar Objetos", "Selección manual con inpainting", true),
    BACKGROUND_STUDIO("Fondo Studio", "Eliminar, desenfocar o sustituir fondo", true),
    PHOTO_RESTORE("AI Restore", "Restaurar fotos antiguas o dañadas", true),
    COLORIZATION("AI Colorización", "Color natural realista en B&N o fotos deslavadas", true),
    LIGHT_CORRECTION("AI Luz y Rango", "Reiluminación direccional y control de luces altas", true),
    DETAIL_RECOVERY("AI Detalle Pro", "Recuperación multiescala de microtexturas sin halos", true),
    GENERATIVE_EDIT("Edición Generativa", "Instrucciones de texto paso a paso", false),
    ASSISTANT_CHAT("Asistente Foto", "Diagnóstico y acciones aplicables", false)
}

enum class AiReconstructionOrigin(val badgeText: String, val description: String) {
    OPTICAL_LOCAL_RECOVERY("DETALLE RECUPERADO (LOCAL)", "Procesamiento determinista sobre píxeles reales del sensor."),
    COMPUTATIONAL_HYBRID("FUSIÓN COMPUTACIONAL", "Mejora calibrada a partir de métricas reales de la escena."),
    GENERATIVE_RECONSTRUCTED("RECONSTRUIDO IA (ESTIMADO)", "Texturas finas reconstruidas sintéticamente por Gemini.")
}

data class AiImageDiagnostic(
    val sharpnessScore: Int,
    val blurType: String,
    val noiseLevel: String,
    val lightingScore: Int,
    val contrastScore: Int,
    val colorScore: Int,
    val faceDetected: Boolean,
    val overallScore: Int,
    val summary: String,
    val recommendedFilterId: String,
    val suggestedExposure: Float,
    val suggestedContrast: Float,
    val suggestedSaturation: Float,
    val suggestedShadows: Float,
    val suggestedHighlights: Float,
    val suggestedSharpness: Float,
    val suggestedDenoise: Float,
    val isEstimatedReconstructionNote: String = ""
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val actionableAdjustment: EditorAdjustments? = null,
    val actionLabel: String? = null
)

sealed interface AiOperationState {
    data object Idle : AiOperationState
    data class Loading(val stageLabel: String, val progress: Float = 0f) : AiOperationState
    data class Streaming(val partialText: String) : AiOperationState
    data class Success(
        val message: String,
        val resultBitmap: Bitmap? = null,
        val diagnostic: AiImageDiagnostic? = null,
        val isEstimatedReconstruction: Boolean = false,
        val reconstructionOrigin: AiReconstructionOrigin = AiReconstructionOrigin.OPTICAL_LOCAL_RECOVERY,
        val processingTimeMs: Long? = null,
        val outputWidth: Int? = null,
        val outputHeight: Int? = null
    ) : AiOperationState
    data class Error(
        val message: String,
        val requiresInternet: Boolean = false,
        val appCheckFailed: Boolean = false,
        val localFallbackAvailable: Boolean = false,
        val isRetryable: Boolean = true
    ) : AiOperationState
}
