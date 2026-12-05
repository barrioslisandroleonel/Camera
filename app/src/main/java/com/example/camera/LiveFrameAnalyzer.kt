package com.example.camera

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.domain.model.LiveTelemetry
import kotlin.math.abs

class LiveFrameAnalyzer(
    private val onTelemetryUpdate: (LiveTelemetry) -> Unit
) : ImageAnalysis.Analyzer {

    private var lastAnalyzedTimestamp = 0L

    override fun analyze(image: ImageProxy) {
        val now = System.currentTimeMillis()
        // ~6 FPS telemetry rate keeps CPU cool on 2GB/4GB RAM & 32-bit devices
        if (now - lastAnalyzedTimestamp < 160L) {
            image.close()
            return
        }
        lastAnalyzedTimestamp = now

        try {
            val yPlane = image.planes.getOrNull(0)
            val uPlane = image.planes.getOrNull(1)
            val vPlane = image.planes.getOrNull(2)
            if (yPlane == null) {
                image.close()
                return
            }

            val yBuf = yPlane.buffer
            val yRowStride = yPlane.rowStride
            val width = image.width
            val height = image.height

            val lumaBins = IntArray(32)
            val rBins = IntArray(32)
            val gBins = IntArray(32)
            val bBins = IntArray(32)

            var sampleCount = 0
            var lumaSum = 0L
            var overCount = 0
            var underCount = 0
            var edgeEnergy = 0L
            val peakingCols = 8
            val peakingRows = 6
            val cellEdgeSums = LongArray(peakingCols * peakingRows)
            val cellCounts = IntArray(peakingCols * peakingRows)

            val step = 8
            val uBuf = uPlane?.buffer
            val vBuf = vPlane?.buffer
            val uRowStride = uPlane?.rowStride ?: 0
            val uPixStride = uPlane?.pixelStride ?: 1
            val vRowStride = vPlane?.rowStride ?: 0
            val vPixStride = vPlane?.pixelStride ?: 1

            for (y in step until height - step step step) {
                val rowOffset = y * yRowStride
                val uvRow = y / 2
                val cellY = ((y * peakingRows) / height.coerceAtLeast(1)).coerceIn(0, peakingRows - 1)
                for (x in step until width - step step step) {
                    val idx = rowOffset + x
                    if (idx >= yBuf.limit()) continue
                    val yVal = yBuf.get(idx).toInt() and 0xFF

                    lumaSum += yVal
                    if (yVal >= 246) overCount++
                    if (yVal <= 12) underCount++
                    lumaBins[(yVal * 31) / 255]++

                    // Focus sharpness Laplacian approximation
                    val rightIdx = rowOffset + (x + step)
                    val downIdx = (y + step) * yRowStride + x
                    if (rightIdx < yBuf.limit() && downIdx < yBuf.limit()) {
                        val yr = yBuf.get(rightIdx).toInt() and 0xFF
                        val yd = yBuf.get(downIdx).toInt() and 0xFF
                        val localEdge = abs(yVal - yr) + abs(yVal - yd)
                        edgeEnergy += localEdge
                        val cellX = ((x * peakingCols) / width.coerceAtLeast(1)).coerceIn(0, peakingCols - 1)
                        val cellIdx = cellY * peakingCols + cellX
                        cellEdgeSums[cellIdx] += localEdge
                        cellCounts[cellIdx]++
                    }

                    // Approximate RGB from YUV_420_888 for live RGB histogram
                    if (uBuf != null && vBuf != null) {
                        val uvCol = x / 2
                        val uIdx = uvRow * uRowStride + uvCol * uPixStride
                        val vIdx = uvRow * vRowStride + uvCol * vPixStride
                        if (uIdx < uBuf.limit() && vIdx < vBuf.limit()) {
                            val u = (uBuf.get(uIdx).toInt() and 0xFF) - 128
                            val v = (vBuf.get(vIdx).toInt() and 0xFF) - 128
                            val r = (yVal + (1.370705f * v)).toInt().coerceIn(0, 255)
                            val g = (yVal - (0.337633f * u) - (0.698001f * v)).toInt().coerceIn(0, 255)
                            val b = (yVal + (1.732446f * u)).toInt().coerceIn(0, 255)
                            rBins[(r * 31) / 255]++
                            gBins[(g * 31) / 255]++
                            bBins[(b * 31) / 255]++
                        }
                    }
                    sampleCount++
                }
            }

            if (sampleCount > 0) {
                val maxLumaBin = lumaBins.maxOrNull()?.coerceAtLeast(1) ?: 1
                val maxRgbBin = maxOf(
                    rBins.maxOrNull() ?: 1,
                    gBins.maxOrNull() ?: 1,
                    bBins.maxOrNull() ?: 1
                ).coerceAtLeast(1)

                val lumaNorm = FloatArray(32) { lumaBins[it].toFloat() / maxLumaBin }
                val rNorm = FloatArray(32) { rBins[it].toFloat() / maxRgbBin }
                val gNorm = FloatArray(32) { gBins[it].toFloat() / maxRgbBin }
                val bNorm = FloatArray(32) { bBins[it].toFloat() / maxRgbBin }
                val peakingNorm = FloatArray(peakingCols * peakingRows) { i ->
                    val cnt = cellCounts[i].coerceAtLeast(1)
                    ((cellEdgeSums[i].toFloat() / cnt) / 48f).coerceIn(0f, 1f)
                }

                val avgLuma = (lumaSum.toFloat() / sampleCount) / 255f
                val overPct = overCount.toFloat() / sampleCount
                val underPct = underCount.toFloat() / sampleCount
                val sharpness = ((edgeEnergy.toFloat() / sampleCount) / 48f).coerceIn(0f, 1f)
                val lowLight = avgLuma < 0.22f
                val recIso = when {
                    avgLuma < 0.12f -> 1600
                    avgLuma < 0.22f -> 800
                    avgLuma < 0.38f -> 400
                    avgLuma < 0.55f -> 200
                    else -> 100
                }

                onTelemetryUpdate(
                    LiveTelemetry(
                        lumaHistogram = lumaNorm,
                        redHistogram = rNorm,
                        greenHistogram = gNorm,
                        blueHistogram = bNorm,
                        averageLuma = avgLuma,
                        overexposedPercent = overPct,
                        underexposedPercent = underPct,
                        focusSharpnessScore = sharpness,
                        peakingGrid = peakingNorm,
                        isLowLightScene = lowLight,
                        recommendedIso = recIso
                    )
                )
            }
        } catch (_: Exception) {
            // Ignore transient frame read error
        } finally {
            image.close()
        }
    }
}
