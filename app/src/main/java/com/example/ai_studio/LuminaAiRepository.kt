package com.example.ai_studio

import android.graphics.Bitmap
import android.util.Log
import com.example.core.MemoryOptimizer
import com.example.domain.model.AiImageDiagnostic
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "LuminaAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L
private const val IMAGE_GEN_FALLBACK_TIMEOUT_MS = 45_000L

class LuminaAiRepository {

    private val diagnosticSchema = Schema.obj(
        properties = mapOf(
            "sharpnessScore" to Schema.integer("Nitidez de 0 a 100"),
            "blurType" to Schema.string("Tipo de desenfoque detectado"),
            "noiseLevel" to Schema.string("Nivel de ruido: Bajo, Moderado o Alto"),
            "lightingScore" to Schema.integer("Iluminación de 0 a 100"),
            "contrastScore" to Schema.integer("Contraste de 0 a 100"),
            "colorScore" to Schema.integer("Calidad de color de 0 a 100"),
            "faceDetected" to Schema.boolean("Si hay rostros visibles"),
            "overallScore" to Schema.integer("Puntuación global de 0 a 100"),
            "summary" to Schema.string("Diagnóstico breve en español"),
            "recommendedFilterId" to Schema.string("ID de filtro sugerido como nat_natural, cin_teal_orange, por_soft, nig_clean, lan_pro"),
            "suggestedExposure" to Schema.double("Ajuste sugerido de exposición entre -1.0 y 1.0"),
            "suggestedContrast" to Schema.double("Contraste sugerido entre 0.8 y 1.4"),
            "suggestedSaturation" to Schema.double("Saturación sugerida entre 0.7 y 1.4"),
            "suggestedShadows" to Schema.double("Recuperación de sombras entre -0.5 y 0.8"),
            "suggestedHighlights" to Schema.double("Control de altas luces entre -0.8 y 0.4"),
            "suggestedSharpness" to Schema.double("Nitidez sugerida entre 0.0 y 0.8"),
            "suggestedDenoise" to Schema.double("Reducción de ruido entre 0.0 y 0.8"),
            "isEstimatedReconstructionNote" to Schema.string("Nota si la imagen requiere reconstrucción estimada por desenfoque severo")
        ),
        optionalProperties = listOf("isEstimatedReconstructionNote")
    )

    private fun diagnosticConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = diagnosticSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryDiagnosticModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = diagnosticConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackDiagnosticModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = diagnosticConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = chatConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "Eres el asistente fotográfico experto de Lumina AI Camera Pro. " +
                        "Analiza la fotografía real enviada por el usuario y responde en español claro, conciso y técnico. " +
                        "Nunca inventes detalles no presentes en la imagen. Sugiere parámetros concretos (exposición, contraste, sombras, filtro)."
                )
            }
        )
    }

    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = chatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "Eres el asistente fotográfico experto de Lumina AI Camera Pro. " +
                        "Analiza la fotografía real enviada por el usuario y responde en español claro, conciso y técnico. " +
                        "Nunca inventes detalles no presentes en la imagen. Sugiere parámetros concretos (exposición, contraste, sombras, filtro)."
                )
            }
        )
    }

    private val primaryImageEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val fallbackImageEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-lite-image",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || Regex("\\b(?:400|401|403)\\b").containsMatchIn(msg)) return false
            return Regex("\\b(?:429|503|504)\\b").containsMatchIn(msg) ||
                listOf("unavailable", "overloaded", "high demand", "resource exhausted", "quota", "rate limit").any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                Log.e(TAG, "Primary model non-transient failure", e)
                throw e
            }
            Log.w(TAG, "Primary model transient error; failing over to fallback", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    suspend fun analyzePhotoDiagnostic(bitmap: Bitmap): AiImageDiagnostic {
        val payload = MemoryOptimizer.prepareForAiPayload(bitmap, maxDim = 1280)
        val jsonString = try {
            val prompt = content {
                image(payload)
                text(
                    "Analiza técnicamente esta fotografía: nitidez, tipo de desenfoque, ruido, iluminación, contraste, colores, rostros y calidad general. " +
                        "Devuelve puntuaciones reales y parámetros de corrección equilibrados sin distorsionar la escena original."
                )
            }
            runWithFallback(primaryDiagnosticModel, fallbackDiagnosticModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { buffer.append(it) }
                }
                buffer.toString()
            }
        } finally {
            if (payload !== bitmap && !payload.isRecycled) payload.recycle()
        }

        if (jsonString.isBlank()) throw IllegalStateException("El modelo devolvió una respuesta vacía.")

        val json = try {
            JSONObject(jsonString)
        } catch (e: Exception) {
            Log.e(TAG, "Invalid JSON diagnostic response: $jsonString", e)
            throw IllegalStateException("La respuesta de diagnóstico de Gemini no tiene formato JSON válido.", e)
        }

        return AiImageDiagnostic(
            sharpnessScore = json.optInt("sharpnessScore", 70).coerceIn(0, 100),
            blurType = json.optString("blurType", "Sin desenfoque crítico"),
            noiseLevel = json.optString("noiseLevel", "Moderado"),
            lightingScore = json.optInt("lightingScore", 70).coerceIn(0, 100),
            contrastScore = json.optInt("contrastScore", 70).coerceIn(0, 100),
            colorScore = json.optInt("colorScore", 75).coerceIn(0, 100),
            faceDetected = json.optBoolean("faceDetected", false),
            overallScore = json.optInt("overallScore", 72).coerceIn(0, 100),
            summary = json.optString("summary", "Análisis completado."),
            recommendedFilterId = json.optString("recommendedFilterId", "nat_natural"),
            suggestedExposure = json.optDouble("suggestedExposure", 0.0).toFloat().coerceIn(-1.2f, 1.2f),
            suggestedContrast = json.optDouble("suggestedContrast", 1.05).toFloat().coerceIn(0.75f, 1.5f),
            suggestedSaturation = json.optDouble("suggestedSaturation", 1.05).toFloat().coerceIn(0.6f, 1.5f),
            suggestedShadows = json.optDouble("suggestedShadows", 0.1).toFloat().coerceIn(-0.6f, 0.8f),
            suggestedHighlights = json.optDouble("suggestedHighlights", -0.1).toFloat().coerceIn(-0.8f, 0.5f),
            suggestedSharpness = json.optDouble("suggestedSharpness", 0.25).toFloat().coerceIn(0f, 0.9f),
            suggestedDenoise = json.optDouble("suggestedDenoise", 0.15).toFloat().coerceIn(0f, 0.85f),
            isEstimatedReconstructionNote = json.optString("isEstimatedReconstructionNote", "")
        )
    }

    suspend fun askAssistantStreaming(
        bitmap: Bitmap,
        history: List<Content>,
        userQuestion: String,
        onPartialText: (String) -> Unit
    ): String {
        val payload = if (history.isEmpty()) MemoryOptimizer.prepareForAiPayload(bitmap, maxDim = 1024) else null
        return try {
            val userContent = content("user") {
                if (payload != null) {
                    image(payload)
                }
                text(userQuestion)
            }

            runWithFallback(primaryChatModel, fallbackChatModel) { model ->
                val chat = model.startChat(history = history)
                val buffer = StringBuilder()
                chat.sendMessageStream(userContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onPartialText(buffer.toString())
                    }
                }
                buffer.toString()
            }
        } finally {
            if (payload != null && payload !== bitmap && !payload.isRecycled) payload.recycle()
        }
    }

    suspend fun editOrRestoreImageWithGemini(
        sourceBitmap: Bitmap,
        instruction: String
    ): Bitmap {
        val payload = MemoryOptimizer.prepareForAiPayload(sourceBitmap, maxDim = 1280)
        val response = try {
            val prompt = content {
                image(payload)
                text(instruction)
            }
            runWithFallback(
                primary = primaryImageEditModel,
                fallback = fallbackImageEditModel,
                primaryTimeoutMs = IMAGE_GEN_TIMEOUT_MS,
                fallbackTimeoutMs = IMAGE_GEN_FALLBACK_TIMEOUT_MS
            ) { model ->
                model.generateContent(prompt)
            }
        } finally {
            if (payload !== sourceBitmap && !payload.isRecycled) payload.recycle()
        }

        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        return imagePart?.image
            ?: throw IllegalStateException("Gemini no devolvió una imagen procesada para esta instrucción.")
    }

    suspend fun verifyRemoteGeminiConnectivity(): Result<String> {
        return try {
            val responseText = withTimeout(12_000L) {
                val res = fallbackChatModel.generateContent("Responde únicamente: OK")
                res.text.orEmpty().trim()
            }
            if (responseText.isNotBlank()) {
                Result.success("Conexión Gemini y validación de App Check en servidor verificadas.")
            } else {
                Result.failure(IllegalStateException("El servidor Gemini respondió vacío."))
            }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                Result.failure(e)
            } else {
                throw e
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    companion object {
        data class AiFailureReport(
            val userMessage: String,
            val isAppCheckError: Boolean,
            val requiresInternet: Boolean,
            val httpCode: Int? = null,
            val isRetryable: Boolean = false
        )

        fun classifyAiFailure(error: Throwable): AiFailureReport {
            val raw = buildString {
                append(error.message.orEmpty())
                error.cause?.message?.let { append(" | ").append(it) }
            }
            val lower = raw.lowercase()
            val codeMatch = Regex("\\b(400|401|403|429|500|502|503|504)\\b").find(lower)
            val parsedCode = codeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()

            val isAppCheck = "app check" in lower ||
                "token is invalid" in lower ||
                "attestation" in lower ||
                parsedCode == 403

            val isQuota = error is QuotaExceededException ||
                parsedCode == 429 ||
                listOf("quota", "rate limit", "resource exhausted").any { it in lower }

            val isTimeout = error is TimeoutCancellationException ||
                error is RequestTimeoutException ||
                error is java.net.SocketTimeoutException ||
                "timed out" in lower ||
                "timeout" in lower

            val isNetwork = error is java.net.UnknownHostException ||
                error is java.net.ConnectException ||
                "unable to resolve host" in lower ||
                "network" in lower ||
                "offline" in lower ||
                "failed to connect" in lower

            val isBadRequest = parsedCode == 400
            val isUnauthorized = parsedCode == 401
            val isServerError = parsedCode in listOf(500, 502, 503, 504) ||
                listOf("overloaded", "unavailable", "high demand").any { it in lower }

            val msg = when {
                isAppCheck ->
                    "Token de Firebase App Check no válido o no autorizado (HTTP 403). " +
                        "En APK Debug sin registrar el token en Firebase Console o en Release sin reCAPTCHA Enterprise válido, el servidor rechaza la petición. " +
                        "Todas las herramientas locales siguen operativas."
                isUnauthorized ->
                    "Autenticación o configuración Firebase rechazada (HTTP 401). Verifica el proyecto Firebase vinculado."
                isBadRequest ->
                    "Petición rechazada por parámetros incompatibles (HTTP 400). Reduce el tamaño o ajusta la instrucción."
                isQuota ->
                    "Cuota o límite de peticiones de Gemini alcanzado (HTTP 429). Espera unos segundos o usa las herramientas locales."
                isServerError ->
                    "Servicio remoto de Gemini temporalmente no disponible (${parsedCode ?: "5xx"}). Reintenta en unos instantes o usa procesamiento local."
                isTimeout ->
                    "Tiempo de espera agotado al conectar con Gemini. Verifica tu conexión o usa el motor local."
                isNetwork ->
                    "Sin conexión con los servidores de Gemini. Las funciones locales siguen 100% disponibles."
                else -> error.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Error al ejecutar la operación en Gemini."
            }

            return AiFailureReport(
                userMessage = msg,
                isAppCheckError = isAppCheck,
                requiresInternet = isNetwork || isTimeout,
                httpCode = parsedCode ?: when {
                    isAppCheck -> 403
                    isQuota -> 429
                    else -> null
                },
                isRetryable = isQuota || isServerError || isTimeout || isNetwork
            )
        }
    }
}
