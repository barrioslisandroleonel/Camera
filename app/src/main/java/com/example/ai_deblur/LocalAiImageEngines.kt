package com.example.ai_deblur

import android.graphics.Bitmap
import android.graphics.Color
import com.example.image_processing.ComputationalProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object LocalAiImageEngines {

    data class BlurDiagnosticMetrics(
        val blurTypeLabel: String,
        val severityScore: Float, // 0 = sharp, 1 = severely blurred
        val isTooBlurredToRecoverFully: Boolean
    )

    fun analyzeLocalBlur(bitmap: Bitmap): BlurDiagnosticMetrics {
        val sample = if (max(bitmap.width, bitmap.height) > 512) {
            Bitmap.createScaledBitmap(bitmap, 320, (bitmap.height * 320f / bitmap.width).roundToInt().coerceAtLeast(32), true)
        } else bitmap

        val w = sample.width
        val h = sample.height
        val px = IntArray(w * h)
        sample.getPixels(px, 0, w, 0, 0, w, h)

        var gradXSum = 0L
        var gradYSum = 0L
        var count = 0
        for (y in 1 until h - 1 step 2) {
            for (x in 1 until w - 1 step 2) {
                val c = luma(px[y * w + x])
                val r = luma(px[y * w + x + 1])
                val d = luma(px[(y + 1) * w + x])
                gradXSum += abs(c - r)
                gradYSum += abs(c - d)
                count++
            }
        }
        if (sample !== bitmap) sample.recycle()

        val meanGrad = if (count > 0) ((gradXSum + gradYSum).toFloat() / (count * 2f)) else 20f
        val severity = (1f - (meanGrad / 22f)).coerceIn(0f, 1f)
        val directionalRatio = if (gradYSum > 0) gradXSum.toFloat() / gradYSum.toFloat() else 1f
        val blurType = when {
            severity < 0.25f -> "Desenfoque leve / Enfoque aceptable"
            directionalRatio > 1.45f || directionalRatio < 0.68f -> "Desenfoque por movimiento direccional"
            else -> "Desenfoque por falta de enfoque"
        }
        return BlurDiagnosticMetrics(
            blurTypeLabel = blurType,
            severityScore = severity,
            isTooBlurredToRecoverFully = severity > 0.78f
        )
    }

    suspend fun applyLocalDeblurPro(
        source: Bitmap,
        recoveryStrength: Float,
        sharpness: Float,
        denoise: Float,
        texturePreserve: Float
    ): Bitmap = withContext(Dispatchers.Default) {
        var working = if (denoise > 0.05f) {
            ComputationalProcessor.applyFastChromaDenoise(source, denoise * 0.75f)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        // Multi-scale unsharp / edge recovery without severe haloing
        val pass1 = ComputationalProcessor.applyUnsharpMask(working, (recoveryStrength * 0.85f + sharpness * 0.45f).coerceIn(0f, 1.3f))
        if (working !== source) working.recycle()
        working = pass1

        if (texturePreserve > 0.2f) {
            working = ComputationalProcessor.applyLocalToneMapping(
                working,
                shadowLift = 0.06f,
                highlightCompress = 0.08f,
                localContrast = texturePreserve * 0.14f
            )
        }
        working
    }

    suspend fun applyLocalSuperResolution(
        source: Bitmap,
        scaleFactor: Int,
        detailEnhance: Float,
        maxAllowedDim: Int = 4096
    ): Bitmap = withContext(Dispatchers.Default) {
        val targetW = (source.width * scaleFactor).coerceAtMost(maxAllowedDim)
        val targetH = (source.height * scaleFactor).coerceAtMost(maxAllowedDim)
        val upscaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        val refined = ComputationalProcessor.applyUnsharpMask(upscaled, detailEnhance.coerceIn(0.15f, 0.9f))
        if (refined !== upscaled) upscaled.recycle()
        refined
    }

    suspend fun applyLocalDenoise(
        source: Bitmap,
        strength: Float,
        preserveGrain: Float
    ): Bitmap = withContext(Dispatchers.Default) {
        val effStrength = (strength * (1f - preserveGrain * 0.45f)).coerceIn(0.05f, 0.9f)
        ComputationalProcessor.applyFastChromaDenoise(source, effStrength)
    }

    suspend fun applyLocalPhotoRestore(
        source: Bitmap,
        colorizeIfBw: Boolean
    ): Bitmap = withContext(Dispatchers.Default) {
        var restored = ComputationalProcessor.applyFastChromaDenoise(source, 0.35f)
        restored = ComputationalProcessor.applyLocalToneMapping(
            restored,
            shadowLift = 0.22f,
            highlightCompress = 0.18f,
            localContrast = 0.22f
        )
        if (colorizeIfBw) {
            // Warm sepia-natural tonal lift locally; full colorization uses Gemini when online
            restored = ComputationalProcessor.applyColorMatrix(
                restored,
                saturation = 1.25f,
                contrast = 1.06f,
                warmth = 0.12f
            )
        }
        ComputationalProcessor.applyUnsharpMask(restored, 0.28f)
    }

    suspend fun applyLocalPatchInpaint(
        source: Bitmap,
        maskPointsNormalized: List<Pair<Float, Float>>,
        brushRadiusNorm: Float = 0.045f
    ): Bitmap = withContext(Dispatchers.Default) {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        if (maskPointsNormalized.isEmpty()) return@withContext out
        val w = out.width
        val h = out.height
        val rad = (brushRadiusNorm * min(w, h)).roundToInt().coerceIn(8, 80)
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)

        val mask = BooleanArray(w * h)
        val r2 = rad * rad
        for ((nx, ny) in maskPointsNormalized) {
            val cx = (nx * w).roundToInt().coerceIn(0, w - 1)
            val cy = (ny * h).roundToInt().coerceIn(0, h - 1)
            for (y in (cy - rad).coerceAtLeast(0)..(cy + rad).coerceAtMost(h - 1)) {
                for (x in (cx - rad).coerceAtLeast(0)..(cx + rad).coerceAtMost(w - 1)) {
                    val dx = x - cx
                    val dy = y - cy
                    if (dx * dx + dy * dy <= r2) {
                        mask[y * w + x] = true
                    }
                }
            }
        }

        // Multi-pass boundary inward diffusion
        val temp = px.clone()
        repeat(8) {
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val idx = y * w + x
                    if (!mask[idx]) continue
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    var cnt = 0
                    val neighbors = intArrayOf(idx - 1, idx + 1, idx - w, idx + w, idx - w - 1, idx + w + 1)
                    for (nIdx in neighbors) {
                        val p = temp[nIdx]
                        rSum += (p shr 16) and 0xFF
                        gSum += (p shr 8) and 0xFF
                        bSum += p and 0xFF
                        cnt++
                    }
                    if (cnt > 0) {
                        temp[idx] = Color.rgb(rSum / cnt, gSum / cnt, bSum / cnt)
                    }
                }
            }
        }
        out.setPixels(temp, 0, w, 0, 0, w, h)
        out
    }

    private fun luma(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 3 + g * 6 + b) / 10
    }
}
