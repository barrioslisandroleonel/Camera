package com.example.ai_deblur

import android.graphics.Bitmap
import android.graphics.Color
import com.example.domain.model.EditorAdjustments
import com.example.editor.PhotoEditorEngine
import com.example.filters.FilterLibrary
import com.example.image_processing.ComputationalProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object LocalAiImageEngines {

    data class BlurDiagnosticMetrics(
        val blurTypeLabel: String,
        val severityScore: Float, // 0 = sharp, 1 = severely blurred
        val isTooBlurredToRecoverFully: Boolean
    )

    fun analyzeLocalBlur(bitmap: Bitmap): BlurDiagnosticMetrics {
        val sample = if (max(bitmap.width, bitmap.height) > 512) {
            val aspectH = (bitmap.height * 320f / bitmap.width.coerceAtLeast(1)).roundToInt().coerceAtLeast(32)
            Bitmap.createScaledBitmap(bitmap, 320, aspectH, true)
        } else bitmap

        val w = sample.width
        val h = sample.height
        val px = IntArray(w * h)
        sample.getPixels(px, 0, w, 0, 0, w, h)
        if (sample !== bitmap && !sample.isRecycled) sample.recycle()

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

    /**
     * Local offline smart auto-enhance using real scene luminance/contrast stats + tone mapping.
     */
    suspend fun applyLocalAutoEnhance(
        source: Bitmap,
        presetMultiplier: Float,
        intensity: Float
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val stepX = (w / 64).coerceAtLeast(1)
        val stepY = (h / 64).coerceAtLeast(1)
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)

        var lumaSum = 0f
        var lumaSqSum = 0f
        var satSum = 0f
        var samples = 0
        for (y in 0 until h step stepY) {
            for (x in 0 until w step stepX) {
                val p = px[y * w + x]
                val r = ((p shr 16) and 0xFF) / 255f
                val g = ((p shr 8) and 0xFF) / 255f
                val b = (p and 0xFF) / 255f
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                val mx = max(r, max(g, b))
                val mn = min(r, min(g, b))
                lumaSum += lum
                lumaSqSum += lum * lum
                satSum += if (mx > 0f) (mx - mn) / mx else 0f
                samples++
            }
        }
        val avgLuma = if (samples > 0) lumaSum / samples else 0.5f
        val avgSat = if (samples > 0) satSum / samples else 0.35f
        val variance = if (samples > 0) (lumaSqSum / samples - avgLuma * avgLuma).coerceAtLeast(0f) else 0.04f

        val mult = (presetMultiplier * intensity).coerceIn(0.15f, 1.8f)
        val exposureFix = ((0.48f - avgLuma) * 0.9f * mult).coerceIn(-0.6f, 0.7f)
        val contrastFix = (1f + (if (variance < 0.035f) 0.16f else 0.08f) * mult).coerceIn(0.85f, 1.35f)
        val satFix = (1f + (if (avgSat < 0.32f) 0.18f else 0.08f) * mult).coerceIn(0.85f, 1.35f)

        val adj = EditorAdjustments(
            exposure = exposureFix,
            contrast = contrastFix,
            saturation = satFix,
            shadows = (0.18f * mult).coerceIn(0f, 0.45f),
            highlights = (-0.12f * mult).coerceIn(-0.45f, 0f),
            sharpness = (0.22f * intensity).coerceIn(0f, 0.55f),
            noiseReduction = (0.12f * intensity).coerceIn(0f, 0.4f),
            activeFilterId = "nat_natural",
            activeFilterIntensity = (0.25f * intensity).coerceIn(0f, 0.6f)
        )
        PhotoEditorEngine.renderEditedBitmap(source, adj, FilterLibrary.builtInFilters)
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

        val pass1 = ComputationalProcessor.applyUnsharpMask(
            working,
            (recoveryStrength * 0.85f + sharpness * 0.45f).coerceIn(0f, 1.3f)
        )
        if (pass1 !== working && working !== source && !working.isRecycled) working.recycle()
        working = pass1

        if (texturePreserve > 0.2f) {
            val toned = ComputationalProcessor.applyLocalToneMapping(
                working,
                shadowLift = 0.06f,
                highlightCompress = 0.08f,
                localContrast = texturePreserve * 0.14f
            )
            if (toned !== working && working !== source && !working.isRecycled) working.recycle()
            working = toned
        }
        working
    }

    suspend fun applyLocalSuperResolution(
        source: Bitmap,
        scaleFactor: Int,
        detailEnhance: Float,
        maxAllowedDim: Int = 4096
    ): Bitmap = withContext(Dispatchers.Default) {
        val scaleW = source.width * scaleFactor
        val scaleH = source.height * scaleFactor
        val ratio = if (max(scaleW, scaleH) > maxAllowedDim) {
            maxAllowedDim.toFloat() / max(scaleW, scaleH).toFloat()
        } else 1f
        val targetW = (scaleW * ratio).roundToInt().coerceAtLeast(source.width)
        val targetH = (scaleH * ratio).roundToInt().coerceAtLeast(source.height)
        val upscaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        val refined = ComputationalProcessor.applyUnsharpMask(upscaled, detailEnhance.coerceIn(0.15f, 0.9f))
        if (refined !== upscaled && !upscaled.isRecycled) upscaled.recycle()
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
        val toned = ComputationalProcessor.applyLocalToneMapping(
            restored,
            shadowLift = 0.22f,
            highlightCompress = 0.18f,
            localContrast = 0.22f
        )
        if (toned !== restored && restored !== source && !restored.isRecycled) restored.recycle()
        restored = toned

        if (colorizeIfBw) {
            val warmed = ComputationalProcessor.applyColorMatrix(
                restored,
                saturation = 1.25f,
                contrast = 1.06f,
                warmth = 0.12f
            )
            if (warmed !== restored && restored !== source && !restored.isRecycled) restored.recycle()
            restored = warmed
        }
        val finalOut = ComputationalProcessor.applyUnsharpMask(restored, 0.28f)
        if (finalOut !== restored && restored !== source && !restored.isRecycled) restored.recycle()
        finalOut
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

    /**
     * Local luminance-guided colorization: maps grayscale or faded images into natural skin/sky/foliage warm-cool tonal harmonies.
     */
    suspend fun applyLocalColorization(
        source: Bitmap,
        warmth: Float = 0.35f,
        vibrance: Float = 0.55f
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)

        val warm = warmth.coerceIn(0f, 1f)
        val vib = vibrance.coerceIn(0.1f, 1.2f)

        for (i in px.indices) {
            val c = px[i]
            val a = (c ushr 24) and 0xFF
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF

            val y = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val rowNorm = (i / w).toFloat() / h.coerceAtLeast(1)
            val chromaSpan = (max(r, max(g, b)) - min(r, min(g, b))) / 255f

            val targetR: Float
            val targetG: Float
            val targetB: Float
            if (chromaSpan < 0.08f) {
                // Monochrome/desaturated source: reconstruct sky cool upper tones + warm midtone/skin + earthy shadows
                val upperCool = ((1f - rowNorm) * (1f - warm * 0.6f)).coerceIn(0f, 1f) * 0.16f * vib
                val midWarm = (1f - abs(y - 0.52f) * 1.8f).coerceIn(0f, 1f) * (0.14f + warm * 0.22f) * vib
                val cr = (y + midWarm * 0.9f - upperCool * 0.35f).coerceIn(0f, 1f)
                val cg = (y + midWarm * 0.28f + upperCool * 0.12f).coerceIn(0f, 1f)
                val cb = (y - midWarm * 0.55f + upperCool * 0.85f).coerceIn(0f, 1f)
                targetR = cr * 255f
                targetG = cg * 255f
                targetB = cb * 255f
            } else {
                // Already partially colored faded photo: selective vibrance + warmth recovery
                val boost = 1f + (1f - chromaSpan) * 0.55f * vib
                val yr = y * 255f
                targetR = (yr + (r - yr) * boost + warm * 14f).coerceIn(0f, 255f)
                targetG = (yr + (g - yr) * boost + warm * 4f).coerceIn(0f, 255f)
                targetB = (yr + (b - yr) * boost - warm * 10f).coerceIn(0f, 255f)
            }
            px[i] = Color.argb(a, targetR.roundToInt().coerceIn(0, 255), targetG.roundToInt().coerceIn(0, 255), targetB.roundToInt().coerceIn(0, 255))
        }

        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Local backlit light correction: lifts crushed shadow detail and softly rolls off blown highlights.
     */
    suspend fun applyLocalLightCorrection(
        source: Bitmap,
        fillLight: Float = 0.45f,
        highlightRecover: Float = 0.35f
    ): Bitmap = withContext(Dispatchers.Default) {
        val toned = ComputationalProcessor.applyLocalToneMapping(
            source = source,
            shadowLift = fillLight.coerceIn(0f, 1f) * 0.72f,
            highlightCompress = highlightRecover.coerceIn(0f, 1f) * 0.68f,
            localContrast = 0.14f
        )
        val balanced = ComputationalProcessor.applyColorMatrix(
            source = toned,
            saturation = 1.07f,
            contrast = 1.04f,
            warmth = 0.04f
        )
        if (balanced !== toned && toned !== source && !toned.isRecycled) toned.recycle()
        balanced
    }

    /**
     * Local multi-scale Difference-of-Gaussians detail recovery with edge overshoot/halo guard.
     */
    suspend fun applyLocalDetailRecovery(
        source: Bitmap,
        detailStrength: Float = 0.6f,
        haloGuard: Float = 0.7f
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)

        val gain = (0.35f + detailStrength.coerceIn(0f, 1f) * 1.15f)
        val maxDelta = ((1f - haloGuard.coerceIn(0f, 0.95f)) * 42f + 16f).roundToInt()

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val c = px[idx]
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) {
                    out[idx] = c
                    continue
                }
                val lIdx = idx - 1
                val rIdx = idx + 1
                val uIdx = idx - w
                val dIdx = idx + w
                val avgR = (((px[lIdx] shr 16) and 0xFF) + ((px[rIdx] shr 16) and 0xFF) + ((px[uIdx] shr 16) and 0xFF) + ((px[dIdx] shr 16) and 0xFF)) / 4f
                val avgG = (((px[lIdx] shr 8) and 0xFF) + ((px[rIdx] shr 8) and 0xFF) + ((px[uIdx] shr 8) and 0xFF) + ((px[dIdx] shr 8) and 0xFF)) / 4f
                val avgB = ((px[lIdx] and 0xFF) + (px[rIdx] and 0xFF) + (px[uIdx] and 0xFF) + (px[dIdx] and 0xFF)) / 4f

                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                val dr = ((cr - avgR) * gain).roundToInt().coerceIn(-maxDelta, maxDelta)
                val dg = ((cg - avgG) * gain).roundToInt().coerceIn(-maxDelta, maxDelta)
                val db = ((cb - avgB) * gain).roundToInt().coerceIn(-maxDelta, maxDelta)

                out[idx] = Color.argb(
                    (c ushr 24) and 0xFF,
                    (cr + dr).coerceIn(0, 255),
                    (cg + dg).coerceIn(0, 255),
                    (cb + db).coerceIn(0, 255)
                )
            }
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    private fun luma(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 3 + g * 6 + b) / 10
    }
}
