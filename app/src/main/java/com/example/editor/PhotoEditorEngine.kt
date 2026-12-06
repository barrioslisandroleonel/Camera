package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.media.FaceDetector
import android.net.Uri
import com.example.core.MemoryOptimizer
import com.example.domain.model.BackgroundStudioEffect
import com.example.domain.model.BlendLayerMode
import com.example.domain.model.EditorAdjustments
import com.example.domain.model.FilterDefinition
import com.example.domain.model.FrameStyle
import com.example.filters.CubeLut3D
import com.example.filters.FilterLibrary
import com.example.image_processing.ComputationalProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object PhotoEditorEngine {

    private inline fun advanceStage(current: Bitmap, root: Bitmap, transform: (Bitmap) -> Bitmap): Bitmap {
        val next = transform(current)
        if (next !== current && current !== root && !current.isRecycled) {
            current.recycle()
        }
        return next
    }

    suspend fun renderEditedBitmap(
        source: Bitmap,
        adjustments: EditorAdjustments,
        availableFilters: List<FilterDefinition>,
        loadedCubeLut: CubeLut3D? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        var working = applyGeometryAndCrop(source, adjustments)

        val primaryFilter = adjustments.activeFilterId?.let { id -> availableFilters.find { it.id == id } }
        val secondaryFilter = adjustments.secondaryFilterId?.let { id -> availableFilters.find { it.id == id } }

        val effectiveExposure = adjustments.exposure +
            (primaryFilter?.exposure ?: 0f) * adjustments.activeFilterIntensity +
            (secondaryFilter?.exposure ?: 0f) * adjustments.secondaryFilterIntensity
        val effectiveContrast = adjustments.contrast *
            (1f + ((primaryFilter?.contrast ?: 1f) - 1f) * adjustments.activeFilterIntensity) *
            (1f + ((secondaryFilter?.contrast ?: 1f) - 1f) * adjustments.secondaryFilterIntensity)
        val effectiveSat = if (primaryFilter?.isMonochrome == true && adjustments.activeFilterIntensity > 0.5f) {
            0f
        } else {
            adjustments.saturation *
                (1f + ((primaryFilter?.saturation ?: 1f) - 1f) * adjustments.activeFilterIntensity)
        }
        val effectiveTemp = adjustments.temperature +
            (primaryFilter?.temperature ?: 0f) * adjustments.activeFilterIntensity
        val effectiveTint = adjustments.tint +
            (primaryFilter?.tint ?: 0f) * adjustments.activeFilterIntensity
        val effectiveShadows = adjustments.shadows +
            (primaryFilter?.shadows ?: 0f) * adjustments.activeFilterIntensity
        val effectiveHighlights = adjustments.highlights +
            (primaryFilter?.highlights ?: 0f) * adjustments.activeFilterIntensity
        val effectiveVignette = (adjustments.vignette +
            (primaryFilter?.vignette ?: 0f) * adjustments.activeFilterIntensity).coerceIn(0f, 1f)
        val effectiveGrain = (adjustments.grain +
            (primaryFilter?.grain ?: 0f) * adjustments.activeFilterIntensity).coerceIn(0f, 1f)
        val effectiveFade = (primaryFilter?.fade ?: 0f) * adjustments.activeFilterIntensity

        // Background studio effect
        when (adjustments.backgroundEffect) {
            BackgroundStudioEffect.BOKEH_BLUR -> {
                working = advanceStage(working, source) {
                    ComputationalProcessor.applyPortraitComputational(
                        it,
                        bokehStrength = (adjustments.portraitBokeh.takeIf { b -> b > 0f } ?: 0.7f),
                        faceLight = adjustments.faceLighting,
                        skinSmooth = adjustments.skinSmoothing
                    )
                }
            }
            BackgroundStudioEffect.STUDIO_DARK -> {
                working = advanceStage(working, source) { applyStudioDarkBackground(it) }
            }
            BackgroundStudioEffect.TRANSPARENT_CUTOUT -> {
                working = advanceStage(working, source) { applyTransparentSubjectCutout(it) }
            }
            BackgroundStudioEffect.NONE -> {
                if (adjustments.portraitBokeh > 0.05f || adjustments.skinSmoothing > 0.05f || adjustments.faceLighting > 0.05f) {
                    working = advanceStage(working, source) {
                        ComputationalProcessor.applyPortraitComputational(
                            it,
                            bokehStrength = adjustments.portraitBokeh,
                            faceLight = adjustments.faceLighting,
                            skinSmooth = adjustments.skinSmoothing
                        )
                    }
                }
            }
        }

        // Pixel-level tone, curves, HSL, split tone, dehaze, whites/blacks, local masks
        working = advanceStage(working, source) {
            applyPixelAdjustments(
                source = it,
                exposure = effectiveExposure,
                brightness = adjustments.brightness,
                contrast = effectiveContrast,
                saturation = effectiveSat,
                vibrance = adjustments.vibrance,
                temperature = effectiveTemp,
                tint = effectiveTint,
                highlights = effectiveHighlights,
                shadows = effectiveShadows,
                whites = adjustments.whites,
                blacks = adjustments.blacks,
                dehaze = adjustments.dehaze,
                fade = effectiveFade,
                adjustments = adjustments,
                primaryFilter = primaryFilter
            )
        }

        // Apply 3D Cube LUT if loaded
        if (loadedCubeLut != null) {
            val lutApplied = FilterLibrary.applyCubeLut(working, loadedCubeLut, adjustments.activeFilterIntensity)
            if (lutApplied !== working && working !== source && !working.isRecycled) working.recycle()
            working = lutApplied
        }

        // Noise reduction / blur / clarity / sharpness / texture
        if (adjustments.noiseReduction > 0.05f) {
            working = advanceStage(working, source) {
                ComputationalProcessor.applyFastChromaDenoise(it, adjustments.noiseReduction)
            }
        }
        if (adjustments.blur > 0.05f) {
            working = advanceStage(working, source) {
                ComputationalProcessor.fastDownsampleBlur(it, (adjustments.blur * 18f).roundToInt().coerceIn(2, 18))
            }
        }
        if (adjustments.clarity > 0.04f || adjustments.sharpness > 0.04f || adjustments.texture > 0.04f) {
            val sharpAmount = (adjustments.sharpness * 0.7f + adjustments.clarity * 0.4f + adjustments.texture * 0.35f).coerceIn(0f, 1.2f)
            working = advanceStage(working, source) {
                ComputationalProcessor.applyUnsharpMask(it, sharpAmount)
            }
        }

        // Spot retouch (vectorized buffer operations)
        if (adjustments.spotRetouches.isNotEmpty()) {
            working = advanceStage(working, source) { applySpotRetouches(it, adjustments) }
        }

        // Vignette & film grain
        if (effectiveVignette > 0.02f) {
            working = advanceStage(working, source) {
                ComputationalProcessor.applyVignette(it, effectiveVignette)
            }
        }
        if (effectiveGrain > 0.02f) {
            working = advanceStage(working, source) { applyFilmGrain(it, effectiveGrain) }
        }

        // Text overlays, watermark, and frames
        if (adjustments.textOverlays.isNotEmpty() || adjustments.watermarkText.isNotBlank() || adjustments.frameStyle != FrameStyle.NONE) {
            working = advanceStage(working, source) { applyCompositionOverlays(it, adjustments) }
        }

        working
    }

    private fun applyGeometryAndCrop(source: Bitmap, adj: EditorAdjustments): Bitmap {
        var working = source
        val matrix = Matrix()
        val totalRotation = (adj.rotation90Steps * 90f) + adj.straightenDegrees
        if (totalRotation != 0f) {
            matrix.postRotate(totalRotation)
        }
        if (adj.flipHorizontal || adj.flipVertical) {
            matrix.postScale(if (adj.flipHorizontal) -1f else 1f, if (adj.flipVertical) -1f else 1f)
        }

        if (!matrix.isIdentity) {
            working = Bitmap.createBitmap(working, 0, 0, working.width, working.height, matrix, true)
        }

        if (abs(adj.perspectiveVertical) > 0.02f) {
            val w = working.width.toFloat()
            val h = working.height.toFloat()
            val inset = w * abs(adj.perspectiveVertical) * 0.45f
            val srcPts = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val dstPts = if (adj.perspectiveVertical > 0f) {
                floatArrayOf(inset, 0f, w - inset, 0f, w, h, 0f, h)
            } else {
                floatArrayOf(0f, 0f, w, 0f, w - inset, h, inset, h)
            }
            val perspMatrix = Matrix()
            perspMatrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
            val warped = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
            Canvas(warped).drawBitmap(working, perspMatrix, Paint(Paint.ANTI_ALIAS_FLAG))
            if (working !== source && !working.isRecycled) working.recycle()
            working = warped
        }

        if (abs(adj.lensDistortion) > 0.01f) {
            val undistorted = applyLensDistortionCorrection(working, adj.lensDistortion)
            if (undistorted !== working && working !== source && !working.isRecycled) working.recycle()
            working = undistorted
        }

        val l = (adj.cropLeft.coerceIn(0f, 0.9f) * working.width).roundToInt()
        val t = (adj.cropTop.coerceIn(0f, 0.9f) * working.height).roundToInt()
        val r = (adj.cropRight.coerceIn(adj.cropLeft + 0.1f, 1f) * working.width).roundToInt()
        val b = (adj.cropBottom.coerceIn(adj.cropTop + 0.1f, 1f) * working.height).roundToInt()

        var cw = (r - l).coerceAtLeast(16)
        var ch = (b - t).coerceAtLeast(16)

        adj.cropAspectRatio?.let { targetRatio ->
            val currentRatio = cw.toFloat() / ch.toFloat()
            if (currentRatio > targetRatio) {
                cw = (ch * targetRatio).roundToInt().coerceAtLeast(16)
            } else {
                ch = (cw / targetRatio).roundToInt().coerceAtLeast(16)
            }
        }

        if (l > 0 || t > 0 || cw < working.width || ch < working.height) {
            val isDefaultBounds = adj.cropLeft <= 0.001f && adj.cropTop <= 0.001f &&
                adj.cropRight >= 0.999f && adj.cropBottom >= 0.999f
            val centeredL = if (isDefaultBounds) ((working.width - cw) / 2).coerceAtLeast(0) else l
            val centeredT = if (isDefaultBounds) ((working.height - ch) / 2).coerceAtLeast(0) else t
            val safeL = centeredL.coerceIn(0, (working.width - cw).coerceAtLeast(0))
            val safeT = centeredT.coerceIn(0, (working.height - ch).coerceAtLeast(0))
            val safeW = cw.coerceAtMost(working.width - safeL)
            val safeH = ch.coerceAtMost(working.height - safeT)
            val cropped = Bitmap.createBitmap(working, safeL, safeT, safeW, safeH)
            if (working !== source && !working.isRecycled) working.recycle()
            working = cropped
        }
        return working
    }

    fun applyLensDistortionCorrection(source: Bitmap, k: Float): Bitmap {
        val w = source.width
        val h = source.height
        val srcPx = IntArray(w * h)
        val dstPx = IntArray(w * h)
        source.getPixels(srcPx, 0, w, 0, 0, w, h)

        val cx = w * 0.5f
        val cy = h * 0.5f
        val invHalfW = 1f / cx.coerceAtLeast(1f)
        val invHalfH = 1f / cy.coerceAtLeast(1f)
        val kClamped = k.coerceIn(-0.45f, 0.45f)

        for (y in 0 until h) {
            val ny = (y - cy) * invHalfH
            val ny2 = ny * ny
            val row = y * w
            for (x in 0 until w) {
                val nx = (x - cx) * invHalfW
                val r2 = (nx * nx + ny2).coerceAtMost(2f)
                val factor = 1f + kClamped * r2
                val sx = (cx + nx * factor * cx).roundToInt().coerceIn(0, w - 1)
                val sy = (cy + ny * factor * cy).roundToInt().coerceIn(0, h - 1)
                dstPx[row + x] = srcPx[sy * w + sx]
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(dstPx, 0, w, 0, 0, w, h)
        }
    }

    private fun applyPixelAdjustments(
        source: Bitmap,
        exposure: Float,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        vibrance: Float,
        temperature: Float,
        tint: Float,
        highlights: Float,
        shadows: Float,
        whites: Float,
        blacks: Float,
        dehaze: Float,
        fade: Float,
        adjustments: EditorAdjustments,
        primaryFilter: FilterDefinition?
    ): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)

        val expMul = 2.0.pow(exposure.toDouble()).toFloat()
        val splitShadowHue = primaryFilter?.splitShadowHue ?: adjustments.splitShadowHue
        val splitShadowSat = max(adjustments.splitShadowSat, (primaryFilter?.splitShadowSat ?: 0f) * adjustments.activeFilterIntensity)
        val splitHighlightHue = primaryFilter?.splitHighlightHue ?: adjustments.splitHighlightHue
        val splitHighlightSat = max(adjustments.splitHighlightSat, (primaryFilter?.splitHighlightSat ?: 0f) * adjustments.activeFilterIntensity)

        val hasHslChanges = adjustments.hslBands.any {
            abs(it.hueShift) > 0.01f || abs(it.saturation) > 0.01f || abs(it.luminance) > 0.01f
        }
        val hasCurves = abs(adjustments.rgbCurveMidY - 0.5f) > 0.01f ||
            abs(adjustments.redCurveMidY - 0.5f) > 0.01f ||
            abs(adjustments.greenCurveMidY - 0.5f) > 0.01f ||
            abs(adjustments.blueCurveMidY - 0.5f) > 0.01f

        val hsv = FloatArray(3)
        val masks = adjustments.localMasks

        for (y in 0 until h) {
            val ny = y.toFloat() / h
            val rowOffset = y * w
            for (x in 0 until w) {
                val idx = rowOffset + x
                val p = px[idx]
                val alpha = (p ushr 24) and 0xFF
                if (alpha == 0) continue

                var r = (((p shr 16) and 0xFF) / 255f) * expMul + brightness
                var g = (((p shr 8) and 0xFF) / 255f) * expMul + brightness
                var b = ((p and 0xFF) / 255f) * expMul + brightness

                r += temperature * 0.14f + tint * 0.05f + adjustments.colorBalanceCyanRed * 0.22f
                g -= tint * 0.10f - adjustments.colorBalanceMagentaGreen * 0.22f
                b -= temperature * 0.14f + tint * 0.05f - adjustments.colorBalanceYellowBlue * 0.22f

                val effContrast = contrast + dehaze * 0.25f
                r = (r - 0.5f) * effContrast + 0.5f - dehaze * 0.06f
                g = (g - 0.5f) * effContrast + 0.5f - dehaze * 0.06f
                b = (b - 0.5f) * effContrast + 0.5f - dehaze * 0.06f

                val luma = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)

                if (luma < 0.45f) {
                    val wShadow = (0.45f - luma) / 0.45f
                    val delta = shadows * 0.28f * wShadow + blacks * 0.18f * wShadow * wShadow
                    r += delta
                    g += delta
                    b += delta
                }
                if (luma > 0.55f) {
                    val wHigh = (luma - 0.55f) / 0.45f
                    val delta = highlights * 0.26f * wHigh + whites * 0.20f * wHigh * wHigh
                    r += delta
                    g += delta
                    b += delta
                }

                if (fade > 0.01f) {
                    r = r * (1f - fade * 0.18f) + fade * 0.12f
                    g = g * (1f - fade * 0.18f) + fade * 0.12f
                    b = b * (1f - fade * 0.18f) + fade * 0.12f
                }

                if (hasCurves) {
                    r = applyMidCurve(r.coerceIn(0f, 1f), adjustments.rgbCurveMidY, adjustments.redCurveMidY)
                    g = applyMidCurve(g.coerceIn(0f, 1f), adjustments.rgbCurveMidY, adjustments.greenCurveMidY)
                    b = applyMidCurve(b.coerceIn(0f, 1f), adjustments.rgbCurveMidY, adjustments.blueCurveMidY)
                }

                r = r.coerceIn(0f, 1f)
                g = g.coerceIn(0f, 1f)
                b = b.coerceIn(0f, 1f)

                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val curSat = if (maxC > 0f) (maxC - minC) / maxC else 0f
                val satFactor = (saturation + vibrance * (1f - curSat) * 0.65f).coerceIn(0f, 2.5f)
                r = (lum + (r - lum) * satFactor).coerceIn(0f, 1f)
                g = (lum + (g - lum) * satFactor).coerceIn(0f, 1f)
                b = (lum + (b - lum) * satFactor).coerceIn(0f, 1f)

                if (masks.isNotEmpty()) {
                    val nx = x.toFloat() / w
                    for (mask in masks) {
                        val influence = if (mask.isRadial) {
                            val d = sqrt((nx - mask.centerX) * (nx - mask.centerX) + (ny - mask.centerY) * (ny - mask.centerY))
                            (1f - (d / mask.radius.coerceAtLeast(0.05f))).coerceIn(0f, 1f)
                        } else {
                            (1f - abs(ny - mask.centerY) / mask.radius.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                        }
                        if (influence > 0.01f) {
                            val mExp = 1f + mask.exposure * influence * 0.6f
                            r = (r * mExp).coerceIn(0f, 1f)
                            g = (g * mExp).coerceIn(0f, 1f)
                            b = (b * mExp).coerceIn(0f, 1f)
                            if (abs(mask.clarity) > 0.01f) {
                                val clarityBoost = 1f + mask.clarity * influence * 0.45f
                                r = ((r - 0.5f) * clarityBoost + 0.5f).coerceIn(0f, 1f)
                                g = ((g - 0.5f) * clarityBoost + 0.5f).coerceIn(0f, 1f)
                                b = ((b - 0.5f) * clarityBoost + 0.5f).coerceIn(0f, 1f)
                            }
                            if (abs(mask.saturation) > 0.01f) {
                                val ml = 0.299f * r + 0.587f * g + 0.114f * b
                                val ms = (1f + mask.saturation * influence).coerceAtLeast(0f)
                                r = (ml + (r - ml) * ms).coerceIn(0f, 1f)
                                g = (ml + (g - ml) * ms).coerceIn(0f, 1f)
                                b = (ml + (b - ml) * ms).coerceIn(0f, 1f)
                            }
                        }
                    }
                }

                if (hasHslChanges) {
                    Color.RGBToHSV((r * 255).roundToInt(), (g * 255).roundToInt(), (b * 255).roundToInt(), hsv)
                    val hue = hsv[0]
                    for (band in adjustments.hslBands) {
                        val dist = min(abs(hue - band.centerHueDeg), 360f - abs(hue - band.centerHueDeg))
                        if (dist < 35f) {
                            val weight = 1f - (dist / 35f)
                            hsv[0] = (hsv[0] + band.hueShift * 30f * weight + 360f) % 360f
                            hsv[1] = (hsv[1] * (1f + band.saturation * weight)).coerceIn(0f, 1f)
                            hsv[2] = (hsv[2] * (1f + band.luminance * 0.45f * weight)).coerceIn(0f, 1f)
                        }
                    }
                    val converted = Color.HSVToColor(alpha, hsv)
                    r = ((converted shr 16) and 0xFF) / 255f
                    g = ((converted shr 8) and 0xFF) / 255f
                    b = (converted and 0xFF) / 255f
                }

                if (splitShadowSat > 0.02f || splitHighlightSat > 0.02f) {
                    val shadowTint = Color.HSVToColor(floatArrayOf(splitShadowHue, 0.8f, 1f))
                    val highTint = Color.HSVToColor(floatArrayOf(splitHighlightHue, 0.8f, 1f))
                    val sw = (1f - lum) * splitShadowSat * 0.24f
                    val hw = lum * splitHighlightSat * 0.24f
                    r = (r * (1f - sw - hw) + (((shadowTint shr 16) and 0xFF) / 255f) * sw + (((highTint shr 16) and 0xFF) / 255f) * hw).coerceIn(0f, 1f)
                    g = (g * (1f - sw - hw) + (((shadowTint shr 8) and 0xFF) / 255f) * sw + (((highTint shr 8) and 0xFF) / 255f) * hw).coerceIn(0f, 1f)
                    b = (b * (1f - sw - hw) + ((shadowTint and 0xFF) / 255f) * sw + ((highTint and 0xFF) / 255f) * hw).coerceIn(0f, 1f)
                }

                px[idx] = (alpha shl 24) or
                    (((r * 255f).roundToInt().coerceIn(0, 255)) shl 16) or
                    (((g * 255f).roundToInt().coerceIn(0, 255)) shl 8) or
                    ((b * 255f).roundToInt().coerceIn(0, 255))
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyMidCurve(x: Float, rgbMidY: Float, channelMidY: Float): Float {
        val mid = ((rgbMidY + channelMidY) - 0.5f).coerceIn(0.1f, 0.9f)
        val delta = (mid - 0.5f) * 4f * x * (1f - x)
        return (x + delta).coerceIn(0f, 1f)
    }

    private fun applySpotRetouches(bitmap: Bitmap, adjustments: EditorAdjustments): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val snapshot = px.clone()

        for (spot in adjustments.spotRetouches) {
            val cx = (spot.x * w).roundToInt().coerceIn(0, w - 1)
            val cy = (spot.y * h).roundToInt().coerceIn(0, h - 1)
            val rad = (spot.radiusNorm * min(w, h)).roundToInt().coerceIn(4, 64)
            val r2 = rad * rad
            for (y in (cy - rad).coerceAtLeast(0)..(cy + rad).coerceAtMost(h - 1)) {
                val dy = y - cy
                val dy2 = dy * dy
                val row = y * w
                for (x in (cx - rad).coerceAtLeast(0)..(cx + rad).coerceAtMost(w - 1)) {
                    val dx = x - cx
                    if (dx * dx + dy2 <= r2) {
                        val idx = row + x
                        val p = snapshot[idx]
                        val alpha = (p ushr 24) and 0xFF
                        val pr = (p shr 16) and 0xFF
                        val pg = (p shr 8) and 0xFF
                        val pb = p and 0xFF
                        if (spot.isRedEye) {
                            if (pr > (pg + pb) * 0.7f) {
                                val avg = ((pg + pb) / 2).coerceIn(0, 255)
                                px[idx] = (alpha shl 24) or (avg shl 16) or (pg shl 8) or pb
                            }
                        } else {
                            // Blemish heal: radial sample from perimeter outside radius
                            val sx = if (x >= cx) (cx + rad + 2).coerceAtMost(w - 1) else (cx - rad - 2).coerceAtLeast(0)
                            val sy = if (y >= cy) (cy + rad + 2).coerceAtMost(h - 1) else (cy - rad - 2).coerceAtLeast(0)
                            val sp = snapshot[sy * w + sx]
                            val distFactor = sqrt((dx * dx + dy2).toFloat()) / rad.toFloat()
                            val blend = (1f - distFactor) * 0.78f
                            val mixR = (pr * (1f - blend) + ((sp shr 16) and 0xFF) * blend).roundToInt().coerceIn(0, 255)
                            val mixG = (pg * (1f - blend) + ((sp shr 8) and 0xFF) * blend).roundToInt().coerceIn(0, 255)
                            val mixB = (pb * (1f - blend) + (sp and 0xFF) * blend).roundToInt().coerceIn(0, 255)
                            px[idx] = (alpha shl 24) or (mixR shl 16) or (mixG shl 8) or mixB
                        }
                    }
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyFilmGrain(bitmap: Bitmap, strength: Float): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val rng = Random(42L)
        val amp = (strength * 42f).roundToInt().coerceAtLeast(1)
        for (i in px.indices) {
            val p = px[i]
            val n = rng.nextInt(amp * 2 + 1) - amp
            val r = (((p shr 16) and 0xFF) + n).coerceIn(0, 255)
            val g = (((p shr 8) and 0xFF) + n).coerceIn(0, 255)
            val b = ((p and 0xFF) + n).coerceIn(0, 255)
            px[i] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private data class SubjectEllipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float)

    private fun detectPrimarySubjectEllipse(source: Bitmap): SubjectEllipse {
        val w = source.width
        val h = source.height
        var cx = w * 0.5f
        var cy = h * 0.48f
        var rx = w * 0.34f
        var ry = h * 0.42f

        runCatching {
            val rgb565 = source.copy(Bitmap.Config.RGB_565, false)
            val faces = arrayOfNulls<FaceDetector.Face>(2)
            val count = FaceDetector(w, h, 2).findFaces(rgb565, faces)
            if (!rgb565.isRecycled) rgb565.recycle()
            if (count > 0 && faces[0] != null) {
                val mid = android.graphics.PointF()
                faces[0]!!.getMidPoint(mid)
                val baseRadius = (faces[0]!!.eyesDistance() * 3.3f).coerceIn(min(w, h) * 0.20f, min(w, h) * 0.48f)
                cx = mid.x
                cy = (mid.y + baseRadius * 0.28f).coerceAtMost(h * 0.72f)
                rx = baseRadius
                ry = (baseRadius * 1.48f).coerceAtMost(h * 0.48f)
            }
        }
        return SubjectEllipse(cx, cy, rx.coerceAtLeast(8f), ry.coerceAtLeast(8f))
    }

    private fun applyStudioDarkBackground(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val darkBg = ComputationalProcessor.applyColorMatrix(source, saturation = 0.2f, contrast = 1.2f, brightness = -0.38f)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val subject = detectPrimarySubjectEllipse(source)
        val fgPx = IntArray(w * h)
        val bgPx = IntArray(w * h)
        source.getPixels(fgPx, 0, w, 0, 0, w, h)
        darkBg.getPixels(bgPx, 0, w, 0, 0, w, h)
        darkBg.recycle()
        for (y in 0 until h) {
            val dy = (y - subject.cy) / subject.ry
            for (x in 0 until w) {
                val dx = (x - subject.cx) / subject.rx
                val d2 = dx * dx + dy * dy
                val weight = (1f - ((d2 - 0.6f) / 0.8f)).coerceIn(0f, 1f)
                val idx = y * w + x
                val f = fgPx[idx]
                val b = bgPx[idx]
                bgPx[idx] = Color.rgb(
                    (((f shr 16) and 0xFF) * weight + ((b shr 16) and 0xFF) * (1f - weight)).roundToInt(),
                    (((f shr 8) and 0xFF) * weight + ((b shr 8) and 0xFF) * (1f - weight)).roundToInt(),
                    ((f and 0xFF) * weight + (b and 0xFF) * (1f - weight)).roundToInt()
                )
            }
        }
        out.setPixels(bgPx, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyTransparentSubjectCutout(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val subject = detectPrimarySubjectEllipse(source)
        for (y in 0 until h) {
            val dy = (y - subject.cy) / subject.ry
            for (x in 0 until w) {
                val dx = (x - subject.cx) / subject.rx
                val d2 = dx * dx + dy * dy
                val alpha = ((1f - ((d2 - 0.7f) / 0.4f)).coerceIn(0f, 1f) * 255f).roundToInt()
                val idx = y * w + x
                px[idx] = (alpha shl 24) or (px[idx] and 0x00FFFFFF)
            }
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyCompositionOverlays(source: Bitmap, adj: EditorAdjustments): Bitmap {
        val base = when (adj.frameStyle) {
            FrameStyle.NONE -> source.copy(Bitmap.Config.ARGB_8888, true)
            FrameStyle.GALLERY_WHITE -> addBorderFrame(source, Color.WHITE, 0.06f, 0.06f)
            FrameStyle.OBSIDIAN_PRO -> addBorderFrame(source, Color.parseColor("#0A0C12"), 0.05f, 0.05f)
            FrameStyle.POLAROID -> addBorderFrame(source, Color.parseColor("#F8F7F2"), 0.06f, 0.20f)
            FrameStyle.CINEMA_BARS -> {
                val framed = source.copy(Bitmap.Config.ARGB_8888, true)
                val c = Canvas(framed)
                val barH = framed.height * 0.11f
                val p = Paint().apply { color = Color.BLACK }
                c.drawRect(0f, 0f, framed.width.toFloat(), barH, p)
                c.drawRect(0f, framed.height - barH, framed.width.toFloat(), framed.height.toFloat(), p)
                framed
            }
        }

        val canvas = Canvas(base)
        for (item in adj.textOverlays) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.colorArgb.toInt()
                textSize = (min(base.width, base.height) * (item.sizeSp / 420f)).coerceIn(22f, 120f)
                textAlign = Paint.Align.CENTER
                setShadowLayer(6f, 2f, 2f, Color.BLACK)
            }
            canvas.drawText(item.text, item.xNorm * base.width, item.yNorm * base.height, paint)
        }

        if (adj.watermarkText.isNotBlank()) {
            val wPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 255, 255, 255)
                textSize = (min(base.width, base.height) * 0.028f).coerceIn(18f, 52f)
                setShadowLayer(4f, 1f, 1f, Color.BLACK)
            }
            val margin = wPaint.textSize
            canvas.drawText(adj.watermarkText, margin, base.height - margin, wPaint)
        }
        return base
    }

    private fun addBorderFrame(source: Bitmap, bgColor: Int, sidePct: Float, bottomPct: Float): Bitmap {
        val padX = (source.width * sidePct).roundToInt()
        val padTop = (source.height * sidePct).roundToInt()
        val padBottom = (source.height * bottomPct).roundToInt()
        val out = Bitmap.createBitmap(source.width + padX * 2, source.height + padTop + padBottom, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(bgColor)
        c.drawBitmap(source, padX.toFloat(), padTop.toFloat(), null)
        return out
    }

    /**
     * Builds a grid collage preserving aspect ratios with center-crop inside each cell.
     */
    suspend fun createCollage(
        context: Context,
        uris: List<Uri>,
        maxWidth: Int = 1800
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext null
        val bitmaps = uris.take(4).mapNotNull { MemoryOptimizer.decodeSampledBitmap(context, it, maxWidth / 2) }
        if (bitmaps.isEmpty()) return@withContext null

        val cellW = maxWidth / 2
        val cellH = cellW
        val cols = if (bitmaps.size == 1) 1 else 2
        val rows = if (bitmaps.size <= 2) 1 else 2
        val out = Bitmap.createBitmap(cols * cellW, rows * cellH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.parseColor("#0A0C12"))
        val gap = 12f
        val targetW = (cellW - gap * 2).roundToInt().coerceAtLeast(16)
        val targetH = (cellH - gap * 2).roundToInt().coerceAtLeast(16)

        bitmaps.forEachIndexed { idx, bmp ->
            val col = idx % cols
            val row = idx / cols
            val left = col * cellW + gap
            val top = row * cellH + gap
            val side = min(bmp.width, bmp.height).coerceAtLeast(1)
            val cropX = ((bmp.width - side) / 2).coerceAtLeast(0)
            val cropY = ((bmp.height - side) / 2).coerceAtLeast(0)
            val cropped = if (bmp.width == bmp.height) bmp else Bitmap.createBitmap(bmp, cropX, cropY, side, side)
            val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
            canvas.drawBitmap(scaled, left, top, null)
            if (scaled !== cropped && !scaled.isRecycled) scaled.recycle()
            if (cropped !== bmp && !cropped.isRecycled) cropped.recycle()
            if (!bmp.isRecycled) bmp.recycle()
        }
        out
    }

    suspend fun blendImages(
        context: Context,
        baseBitmap: Bitmap,
        overlayUri: Uri,
        alpha: Float = 0.5f,
        mode: BlendLayerMode = BlendLayerMode.LIGHTEN
    ): Bitmap? = withContext(Dispatchers.IO) {
        val overlay = MemoryOptimizer.decodeSampledBitmap(context, overlayUri, max(baseBitmap.width, baseBitmap.height))
            ?: return@withContext null
        val scaledOverlay = Bitmap.createScaledBitmap(overlay, baseBitmap.width, baseBitmap.height, true)
        if (scaledOverlay !== overlay && !overlay.isRecycled) overlay.recycle()
        val pdMode = when (mode) {
            BlendLayerMode.LIGHTEN -> PorterDuff.Mode.LIGHTEN
            BlendLayerMode.SCREEN -> PorterDuff.Mode.SCREEN
            BlendLayerMode.OVERLAY -> PorterDuff.Mode.OVERLAY
            BlendLayerMode.MULTIPLY -> PorterDuff.Mode.MULTIPLY
            BlendLayerMode.NORMAL -> PorterDuff.Mode.SRC_OVER
        }
        val out = baseBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.alpha = (alpha.coerceIn(0.05f, 1f) * 255).roundToInt()
            xfermode = PorterDuffXfermode(pdMode)
        }
        canvas.drawBitmap(scaledOverlay, 0f, 0f, paint)
        if (!scaledOverlay.isRecycled) scaledOverlay.recycle()
        out
    }
}
