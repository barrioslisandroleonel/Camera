package com.example.image_processing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.FaceDetector
import com.example.domain.model.CaptureMode
import com.example.domain.model.NightProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object ComputationalProcessor {

    private inline fun advanceStage(current: Bitmap, root: Bitmap, transform: (Bitmap) -> Bitmap): Bitmap {
        val next = transform(current)
        if (next !== current && current !== root && !current.isRecycled) {
            current.recycle()
        }
        return next
    }

    suspend fun processCapturedBitmap(
        source: Bitmap,
        mode: CaptureMode,
        sharpnessBoost: Float,
        denoiseEnabled: Boolean,
        bokehStrength: Float = 0.55f,
        faceLightStrength: Float = 0.25f,
        skinSmoothStrength: Float = 0.2f,
        watermarkText: String? = null,
        dateStamp: Boolean = false
    ): Bitmap = withContext(Dispatchers.Default) {
        var working = source.copy(Bitmap.Config.ARGB_8888, true)

        when (mode) {
            CaptureMode.HDR -> {
                working = advanceStage(working, source) {
                    applyLocalToneMapping(it, shadowLift = 0.28f, highlightCompress = 0.26f, localContrast = 0.16f)
                }
            }
            CaptureMode.LANDSCAPE -> {
                working = advanceStage(working, source) {
                    applyColorMatrix(it, saturation = 1.15f, contrast = 1.08f, warmth = 0.04f)
                }
                working = advanceStage(working, source) {
                    applyUnsharpMask(it, amount = 0.28f)
                }
            }
            CaptureMode.FOOD -> {
                working = advanceStage(working, source) {
                    applyColorMatrix(it, saturation = 1.22f, contrast = 1.06f, warmth = 0.14f)
                }
                working = advanceStage(working, source) {
                    applyUnsharpMask(it, amount = 0.22f)
                }
            }
            CaptureMode.DOCUMENT -> {
                working = advanceStage(working, source) {
                    applyColorMatrix(it, saturation = 0.15f, contrast = 1.38f, warmth = 0f)
                }
                working = advanceStage(working, source) {
                    applyUnsharpMask(it, amount = 0.45f)
                }
            }
            CaptureMode.PRODUCT -> {
                working = advanceStage(working, source) {
                    applyLocalToneMapping(it, shadowLift = 0.15f, highlightCompress = 0.12f, localContrast = 0.12f)
                }
                working = advanceStage(working, source) {
                    applyUnsharpMask(it, amount = 0.30f)
                }
            }
            CaptureMode.MONOCHROME -> {
                working = advanceStage(working, source) {
                    applyColorMatrix(it, saturation = 0f, contrast = 1.24f, warmth = 0f)
                }
            }
            CaptureMode.PORTRAIT, CaptureMode.PRO_SELFIE -> {
                working = advanceStage(working, source) {
                    applyPortraitComputational(
                        it,
                        bokehStrength = bokehStrength,
                        faceLight = faceLightStrength,
                        skinSmooth = skinSmoothStrength
                    )
                }
            }
            CaptureMode.NIGHT, CaptureMode.NIGHT_TRIPOD -> {
                working = advanceStage(working, source) {
                    applyNightComputational(it, NightProfile.AUTO_NIGHT)
                }
            }
            else -> {
                if (denoiseEnabled) {
                    working = advanceStage(working, source) {
                        applyFastChromaDenoise(it, strength = 0.25f)
                    }
                }
                if (sharpnessBoost > 0.05f) {
                    working = advanceStage(working, source) {
                        applyUnsharpMask(it, amount = sharpnessBoost)
                    }
                }
            }
        }

        if (!watermarkText.isNullOrBlank() || dateStamp) {
            working = advanceStage(working, source) {
                burnWatermarkAndDate(it, watermarkText, dateStamp)
            }
        }
        working
    }

    fun estimateFrameShiftXY(
        basePixels: IntArray,
        targetPixels: IntArray,
        width: Int,
        height: Int,
        maxShift: Int = 8
    ): Pair<Int, Int> {
        if (width < 40 || height < 40 || basePixels.size != targetPixels.size) return 0 to 0
        val xStart = (width * 0.25f).roundToInt().coerceAtLeast(maxShift)
        val xEnd = (width * 0.75f).roundToInt().coerceAtMost(width - maxShift - 1)
        val yStart = (height * 0.25f).roundToInt().coerceAtLeast(maxShift)
        val yEnd = (height * 0.75f).roundToInt().coerceAtMost(height - maxShift - 1)
        val stepX = ((xEnd - xStart) / 24).coerceAtLeast(2)
        val stepY = ((yEnd - yStart) / 24).coerceAtLeast(2)

        var bestDx = 0
        var bestDy = 0
        var bestSad = Long.MAX_VALUE
        var bestDistSq = Int.MAX_VALUE

        for (dy in -maxShift..maxShift step 2) {
            for (dx in -maxShift..maxShift step 2) {
                var sad = 0L
                var samples = 0
                var y = yStart
                while (y < yEnd) {
                    val baseRow = y * width
                    val targetRow = (y + dy) * width
                    var x = xStart
                    while (x < xEnd) {
                        val bp = basePixels[baseRow + x]
                        val tp = targetPixels[targetRow + (x + dx)]
                        val bL = ((bp shr 16) and 0xFF) * 3 + ((bp shr 8) and 0xFF) * 6 + (bp and 0xFF)
                        val tL = ((tp shr 16) and 0xFF) * 3 + ((tp shr 8) and 0xFF) * 6 + (tp and 0xFF)
                        sad += abs(bL - tL)
                        samples++
                        x += stepX
                    }
                    y += stepY
                }
                val distSq = dx * dx + dy * dy
                if (samples > 0 && (sad < bestSad || (sad == bestSad && distSq < bestDistSq))) {
                    bestSad = sad
                    bestDx = dx
                    bestDy = dy
                    bestDistSq = distSq
                }
            }
        }
        return bestDx to bestDy
    }

    suspend fun stackNightFrames(
        frames: List<Bitmap>,
        profile: NightProfile
    ): Bitmap = withContext(Dispatchers.Default) {
        if (frames.isEmpty()) throw IllegalArgumentException("No frames to stack")
        if (frames.size == 1) return@withContext applyNightComputational(frames.first(), profile)

        val base = frames.first()
        val w = base.width
        val h = base.height
        val count = frames.size

        val rAcc = IntArray(w * h)
        val gAcc = IntArray(w * h)
        val bAcc = IntArray(w * h)
        val basePixels = IntArray(w * h)
        base.getPixels(basePixels, 0, w, 0, 0, w, h)
        val rowPixels = IntArray(w * h)

        frames.forEachIndexed { frameIdx, frame ->
            val scaled = if (frame.width == w && frame.height == h) frame else Bitmap.createScaledBitmap(frame, w, h, true)
            scaled.getPixels(rowPixels, 0, w, 0, 0, w, h)
            val (dx, dy) = if (frameIdx == 0) 0 to 0 else estimateFrameShiftXY(basePixels, rowPixels, w, h, maxShift = 8)
            for (y in 0 until h) {
                val sy = (y + dy).coerceIn(0, h - 1)
                val outRow = y * w
                val srcRow = sy * w
                for (x in 0 until w) {
                    val sx = (x + dx).coerceIn(0, w - 1)
                    val p = rowPixels[srcRow + sx]
                    val idx = outRow + x
                    rAcc[idx] += (p shr 16) and 0xFF
                    gAcc[idx] += (p shr 8) and 0xFF
                    bAcc[idx] += p and 0xFF
                }
            }
            if (scaled !== frame && !scaled.isRecycled) scaled.recycle()
        }

        val outPixels = IntArray(w * h)
        val shadowBoost = 1f + profile.shadowLift
        for (i in outPixels.indices) {
            var r = (rAcc[i].toFloat() / count) / 255f
            var g = (gAcc[i].toFloat() / count) / 255f
            var b = (bAcc[i].toFloat() / count) / 255f

            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            val liftFactor = 1f + (shadowBoost - 1f) * (1f - luma).pow(2)
            r = (r * liftFactor).coerceIn(0f, 1f)
            g = (g * liftFactor).coerceIn(0f, 1f)
            b = (b * liftFactor).coerceIn(0f, 1f)

            if (luma > 0.78f) {
                val comp = 0.78f + (luma - 0.78f) * 0.45f
                val ratio = comp / max(luma, 0.001f)
                r = (r * ratio).coerceIn(0f, 1f)
                g = (g * ratio).coerceIn(0f, 1f)
                b = (b * ratio).coerceIn(0f, 1f)
            }

            outPixels[i] = Color.rgb((r * 255).roundToInt(), (g * 255).roundToInt(), (b * 255).roundToInt())
        }

        val stacked = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        stacked.setPixels(outPixels, 0, w, 0, 0, w, h)
        val sharpened = applyUnsharpMask(stacked, 0.22f)
        if (sharpened !== stacked && !stacked.isRecycled) stacked.recycle()
        sharpened
    }

    /**
     * Multi-frame exposure fusion HDR (Mertens well-exposedness weights + translational frame alignment).
     */
    suspend fun mergeMultiFrameHdr(frames: List<Bitmap>): Bitmap = withContext(Dispatchers.Default) {
        if (frames.isEmpty()) throw IllegalArgumentException("No frames for HDR merge")
        if (frames.size == 1) {
            return@withContext applyLocalToneMapping(frames.first(), shadowLift = 0.30f, highlightCompress = 0.28f, localContrast = 0.16f)
        }
        val ref = frames[frames.size / 2]
        val w = ref.width
        val h = ref.height
        val refPixels = IntArray(w * h)
        ref.getPixels(refPixels, 0, w, 0, 0, w, h)

        val rSum = FloatArray(w * h)
        val gSum = FloatArray(w * h)
        val bSum = FloatArray(w * h)
        val wSum = FloatArray(w * h)
        val rowPixels = IntArray(w * h)

        frames.forEachIndexed { idx, frame ->
            val scaled = if (frame.width == w && frame.height == h) frame else Bitmap.createScaledBitmap(frame, w, h, true)
            scaled.getPixels(rowPixels, 0, w, 0, 0, w, h)
            val (dx, dy) = if (idx == frames.size / 2) 0 to 0 else estimateFrameShiftXY(refPixels, rowPixels, w, h, maxShift = 8)

            for (y in 0 until h) {
                val sy = (y + dy).coerceIn(0, h - 1)
                val outRow = y * w
                val srcRow = sy * w
                for (x in 0 until w) {
                    val sx = (x + dx).coerceIn(0, w - 1)
                    val p = rowPixels[srcRow + sx]
                    val r = ((p shr 16) and 0xFF) / 255f
                    val g = ((p shr 8) and 0xFF) / 255f
                    val b = (p and 0xFF) / 255f
                    val luma = 0.299f * r + 0.587f * g + 0.114f * b
                    val diff = luma - 0.5f
                    // Mertens-style Gaussian well-exposedness weight + small floor to avoid zero division
                    val weight = kotlin.math.exp(-(diff * diff) / 0.125f) + 0.04f
                    val dst = outRow + x
                    rSum[dst] += r * weight
                    gSum[dst] += g * weight
                    bSum[dst] += b * weight
                    wSum[dst] += weight
                }
            }
            if (scaled !== frame && !scaled.isRecycled) scaled.recycle()
        }

        val outPixels = IntArray(w * h)
        for (i in outPixels.indices) {
            val invW = 1f / wSum[i].coerceAtLeast(0.0001f)
            val r = (rSum[i] * invW).coerceIn(0f, 1f)
            val g = (gSum[i] * invW).coerceIn(0f, 1f)
            val b = (bSum[i] * invW).coerceIn(0f, 1f)
            outPixels[i] = Color.rgb((r * 255f).roundToInt(), (g * 255f).roundToInt(), (b * 255f).roundToInt())
        }
        val fused = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        fused.setPixels(outPixels, 0, w, 0, 0, w, h)
        val refined = applyLocalToneMapping(fused, shadowLift = 0.16f, highlightCompress = 0.14f, localContrast = 0.12f)
        if (refined !== fused && !fused.isRecycled) fused.recycle()
        refined
    }

    suspend fun blendMultipleExposure(first: Bitmap, second: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val w = first.width
        val h = first.height
        val s2 = if (second.width == w && second.height == h) second else Bitmap.createScaledBitmap(second, w, h, true)
        val out = first.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = 140
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }
        canvas.drawBitmap(s2, 0f, 0f, paint)
        if (s2 !== second && !s2.isRecycled) s2.recycle()
        out
    }

    suspend fun stitchHorizontalPanorama(strips: List<Bitmap>): Bitmap = withContext(Dispatchers.Default) {
        if (strips.isEmpty()) throw IllegalArgumentException("No panorama frames")
        if (strips.size == 1) return@withContext strips.first().copy(Bitmap.Config.ARGB_8888, true)

        val targetH = strips.first().height
        val overlapFraction = 0.22f
        val totalW = strips.sumOf { (it.width * (1f - overlapFraction)).toInt() } +
            (strips.first().width * overlapFraction).toInt()
        val safeW = totalW.coerceAtMost(8192)
        val result = Bitmap.createBitmap(safeW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        var xOffset = 0f
        strips.forEachIndexed { idx, bmp ->
            val scaled = if (bmp.height == targetH) bmp else Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * (targetH.toFloat() / bmp.height)).toInt().coerceAtLeast(1),
                targetH,
                true
            )
            paint.alpha = if (idx == 0) 255 else 235
            if (xOffset < safeW) {
                canvas.drawBitmap(scaled, xOffset, 0f, paint)
            }
            xOffset += scaled.width * (1f - overlapFraction)
            if (scaled !== bmp && !scaled.isRecycled) scaled.recycle()
        }
        result
    }

    fun applyNightComputational(source: Bitmap, profile: NightProfile): Bitmap {
        val denoised = applyFastChromaDenoise(source, strength = 0.45f)
        val toneMapped = applyLocalToneMapping(
            denoised,
            shadowLift = profile.shadowLift,
            highlightCompress = 0.30f,
            localContrast = 0.14f
        )
        if (denoised !== source && denoised !== toneMapped && !denoised.isRecycled) denoised.recycle()
        val sharpened = applyUnsharpMask(toneMapped, 0.20f)
        if (toneMapped !== sharpened && toneMapped !== source && !toneMapped.isRecycled) toneMapped.recycle()
        return sharpened
    }

    fun applyPortraitComputational(
        source: Bitmap,
        bokehStrength: Float,
        faceLight: Float,
        skinSmooth: Float
    ): Bitmap {
        val w = source.width
        val h = source.height
        // Detect face center without deforming any facial geometry
        val rgb565 = source.copy(Bitmap.Config.RGB_565, false)
        val faces = arrayOfNulls<FaceDetector.Face>(3)
        val detectedCount = FaceDetector(w, h, 3).findFaces(rgb565, faces)
        if (!rgb565.isRecycled) rgb565.recycle()

        var focusX = w * 0.5f
        var focusY = h * 0.42f
        var focusRadius = min(w, h) * 0.32f

        if (detectedCount > 0 && faces[0] != null) {
            val mid = android.graphics.PointF()
            faces[0]!!.getMidPoint(mid)
            focusX = mid.x
            focusY = mid.y
            focusRadius = (faces[0]!!.eyesDistance() * 3.1f).coerceIn(min(w, h) * 0.18f, min(w, h) * 0.48f)
        }

        val out = if (bokehStrength > 0.05f) {
            fastDownsampleBlur(source, (bokehStrength * 22f).roundToInt().coerceIn(2, 24))
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val fg = if (skinSmooth > 0.05f || faceLight > 0.05f) {
            val brightened = applyColorMatrix(source, saturation = 1.04f, contrast = 1.03f, warmth = 0.03f, brightness = faceLight * 0.12f)
            if (skinSmooth > 0.1f) {
                val smoothed = applyFastChromaDenoise(brightened, skinSmooth * 0.45f)
                if (smoothed !== brightened && !brightened.isRecycled) brightened.recycle()
                smoothed
            } else {
                brightened
            }
        } else {
            source
        }

        val fgPixels = IntArray(w * h)
        val bgPixels = IntArray(w * h)
        fg.getPixels(fgPixels, 0, w, 0, 0, w, h)
        out.getPixels(bgPixels, 0, w, 0, 0, w, h)

        val invRx2 = 1f / (focusRadius * focusRadius).coerceAtLeast(1f)
        val invRy2 = 1f / ((focusRadius * 1.45f) * (focusRadius * 1.45f)).coerceAtLeast(1f)

        for (y in 0 until h) {
            val dy = y - focusY
            val dy2 = dy * dy * invRy2
            val row = y * w
            for (x in 0 until w) {
                val dx = x - focusX
                val dist2 = dx * dx * invRx2 + dy2
                val fgWeight = when {
                    dist2 <= 0.65f -> 1f
                    dist2 >= 1.85f -> 0f
                    else -> 1f - ((dist2 - 0.65f) / 1.2f)
                }
                if (fgWeight >= 0.99f) {
                    bgPixels[row + x] = fgPixels[row + x]
                } else if (fgWeight > 0.01f) {
                    val f = fgPixels[row + x]
                    val b = bgPixels[row + x]
                    val r = (((f shr 16) and 0xFF) * fgWeight + ((b shr 16) and 0xFF) * (1f - fgWeight)).roundToInt()
                    val g = (((f shr 8) and 0xFF) * fgWeight + ((b shr 8) and 0xFF) * (1f - fgWeight)).roundToInt()
                    val bl = ((f and 0xFF) * fgWeight + (b and 0xFF) * (1f - fgWeight)).roundToInt()
                    bgPixels[row + x] = Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), bl.coerceIn(0, 255))
                }
            }
        }
        out.setPixels(bgPixels, 0, w, 0, 0, w, h)
        if (fg !== source && !fg.isRecycled) fg.recycle()
        return out
    }

    fun applyLocalToneMapping(
        source: Bitmap,
        shadowLift: Float,
        highlightCompress: Float,
        localContrast: Float
    ): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        for (i in pixels.indices) {
            val p = pixels[i]
            var r = ((p shr 16) and 0xFF) / 255f
            var g = ((p shr 8) and 0xFF) / 255f
            var b = (p and 0xFF) / 255f
            val luma = 0.299f * r + 0.587f * g + 0.114f * b

            if (luma < 0.45f && shadowLift != 0f) {
                val boost = 1f + shadowLift * ((0.45f - luma) / 0.45f)
                r *= boost
                g *= boost
                b *= boost
            }
            if (luma > 0.65f && highlightCompress != 0f) {
                val comp = 1f - highlightCompress * ((luma - 0.65f) / 0.35f) * 0.45f
                r *= comp
                g *= comp
                b *= comp
            }
            if (localContrast != 0f) {
                r = (r + localContrast * (r - 0.5f) * (1f - abs(r - 0.5f) * 2f)).coerceIn(0f, 1f)
                g = (g + localContrast * (g - 0.5f) * (1f - abs(g - 0.5f) * 2f)).coerceIn(0f, 1f)
                b = (b + localContrast * (b - 0.5f) * (1f - abs(b - 0.5f) * 2f)).coerceIn(0f, 1f)
            }
            pixels[i] = Color.argb(
                Color.alpha(p),
                (r.coerceIn(0f, 1f) * 255).roundToInt(),
                (g.coerceIn(0f, 1f) * 255).roundToInt(),
                (b.coerceIn(0f, 1f) * 255).roundToInt()
            )
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    fun applyUnsharpMask(source: Bitmap, amount: Float): Bitmap {
        if (amount <= 0.01f) return source
        val w = source.width
        val h = source.height
        val blurred = fastDownsampleBlur(source, 2)
        val srcPx = IntArray(w * h)
        val blurPx = IntArray(w * h)
        source.getPixels(srcPx, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPx, 0, w, 0, 0, w, h)
        blurred.recycle()

        val gain = amount.coerceIn(0f, 1.5f) * 1.4f
        for (i in srcPx.indices) {
            val sp = srcPx[i]
            val bp = blurPx[i]
            val sr = (sp shr 16) and 0xFF
            val sg = (sp shr 8) and 0xFF
            val sb = sp and 0xFF
            val br = (bp shr 16) and 0xFF
            val bg = (bp shr 8) and 0xFF
            val bb = bp and 0xFF

            val r = (sr + (sr - br) * gain).roundToInt().coerceIn(0, 255)
            val g = (sg + (sg - bg) * gain).roundToInt().coerceIn(0, 255)
            val b = (sb + (sb - bb) * gain).roundToInt().coerceIn(0, 255)
            srcPx[i] = (sp and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(srcPx, 0, w, 0, 0, w, h)
        return out
    }

    fun applyFastChromaDenoise(source: Bitmap, strength: Float): Bitmap {
        if (strength <= 0.02f) return source
        val w = source.width
        val h = source.height
        val smooth = fastDownsampleBlur(source, 2)
        val srcPx = IntArray(w * h)
        val smPx = IntArray(w * h)
        source.getPixels(srcPx, 0, w, 0, 0, w, h)
        smooth.getPixels(smPx, 0, w, 0, 0, w, h)
        smooth.recycle()

        val alpha = strength.coerceIn(0f, 0.85f)
        for (i in srcPx.indices) {
            val sp = srcPx[i]
            val bp = smPx[i]
            val sr = (sp shr 16) and 0xFF
            val sg = (sp shr 8) and 0xFF
            val sb = sp and 0xFF
            val br = (bp shr 16) and 0xFF
            val bg = (bp shr 8) and 0xFF
            val bb = bp and 0xFF
            val diff = abs(sr - br) + abs(sg - bg) + abs(sb - bb)
            val weight = if (diff < 45) alpha else alpha * 0.2f
            val r = (sr * (1f - weight) + br * weight).roundToInt().coerceIn(0, 255)
            val g = (sg * (1f - weight) + bg * weight).roundToInt().coerceIn(0, 255)
            val b = (sb * (1f - weight) + bb * weight).roundToInt().coerceIn(0, 255)
            srcPx[i] = (sp and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(srcPx, 0, w, 0, 0, w, h)
        return out
    }

    fun fastDownsampleBlur(source: Bitmap, radius: Int): Bitmap {
        val factor = radius.coerceIn(2, 16)
        val smallW = (source.width / factor).coerceAtLeast(8)
        val smallH = (source.height / factor).coerceAtLeast(8)
        val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val blurred = Bitmap.createScaledBitmap(small, source.width, source.height, true)
        if (blurred !== small && !small.isRecycled) small.recycle()
        return blurred
    }

    fun applyColorMatrix(
        source: Bitmap,
        saturation: Float = 1f,
        contrast: Float = 1f,
        warmth: Float = 0f,
        brightness: Float = 0f
    ): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix()
        cm.setSaturation(saturation)

        val translate = (-0.5f * contrast + 0.5f + brightness) * 255f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate + warmth * 28f,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate - warmth * 28f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastMatrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    fun applyVignette(source: Bitmap, strength: Float): Bitmap {
        if (strength <= 0.01f) return source
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val cx = out.width / 2f
        val cy = out.height / 2f
        val radius = sqrt(cx * cx + cy * cy)
        val grad = RadialGradient(
            cx, cy, radius,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb((strength * 195).roundToInt(), 0, 0, 0)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad }
        canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), paint)
        return out
    }

    private fun burnWatermarkAndDate(source: Bitmap, watermarkText: String?, dateStamp: Boolean): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val textSize = (min(out.width, out.height) * 0.028f).coerceIn(20f, 64f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 247, 248, 252)
            this.textSize = textSize
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }
        val margin = textSize * 1.1f
        if (!watermarkText.isNullOrBlank()) {
            canvas.drawText(watermarkText, margin, out.height - margin, paint)
        }
        if (dateStamp) {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            val w = paint.measureText(stamp)
            canvas.drawText(stamp, out.width - w - margin, out.height - margin, paint)
        }
        return out
    }
}
