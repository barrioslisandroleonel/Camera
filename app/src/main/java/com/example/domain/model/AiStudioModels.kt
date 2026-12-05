package com.example.domain.model

import android.graphics.Bitmap

enum class AiEnhancementPreset(val label: String, val multiplier: Float) {
    SOFT("Suave", 0.6f),
    BALANCED("Equilibrado", 1.0f),
    INTENSE("Intenso", 1.35f),
    PRO_QUALITY("Calidad Pro", 1.2f),
    ADVANCED_RESTORE("Restauración Avanzada", 1.4f)
}

enum class AiStudioTool(val label: String, val subtitle: String) {
    AUTO_ENHANCE("Mejorar con IA", "Análisis integral y corrección automática"),
    DEBLUR_PRO("AI Deblur Pro", "Recuperación de nitidez y desenfoque"),
    SUPER_RES("Super Resolution", "Escalado inteligente 2x / 4x"),
    DENOISE("AI Denoise", "Limpieza nocturna y alto ISO"),
    PORTRAIT_AI("AI Portrait", "Luz facial natural y definición"),
    OBJECT_REMOVER("Quitar Objetos", "Selección manual con inpainting"),
    BACKGROUND_STUDIO("Fondo Studio", "Eliminar, desenfocar o sustituir fondo"),
    PHOTO_RESTORE("AI Restore", "Restaurar fotos antiguas o dañadas"),
    GENERATIVE_EDIT("Edición Generativa", "Instrucciones de texto paso a paso"),
    ASSISTANT_CHAT("Asistente Foto", "Diagnóstico y acciones aplicables")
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
        val isEstimatedReconstruction: Boolean = false
    ) : AiOperationState
    data class Error(val message: String, val requiresInternet: Boolean = false) : AiOperationState
}
