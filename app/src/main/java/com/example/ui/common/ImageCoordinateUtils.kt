package com.example.ui.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.min

/**
 * Pure geometry helpers for mapping between Compose preview coordinates and normalized [0..1]
 * image coordinates when displaying a Bitmap with [ContentScale.Fit].
 */
object ImageCoordinateUtils {

    fun computeFittedImageRect(
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Int,
        imageHeight: Int
    ): Rect {
        if (containerWidth <= 0f || containerHeight <= 0f || imageWidth <= 0 || imageHeight <= 0) {
            return Rect(0f, 0f, containerWidth.coerceAtLeast(1f), containerHeight.coerceAtLeast(1f))
        }
        val scale = min(containerWidth / imageWidth.toFloat(), containerHeight / imageHeight.toFloat())
        val drawnW = imageWidth * scale
        val drawnH = imageHeight * scale
        val left = (containerWidth - drawnW) * 0.5f
        val top = (containerHeight - drawnH) * 0.5f
        return Rect(left, top, left + drawnW, top + drawnH)
    }

    /**
     * Converts a pointer [Offset] in container space to normalized [0..1] image coordinates,
     * returning null if the tap lies outside the letterboxed/pillarboxed image bounds.
     */
    fun containerOffsetToNormalizedImage(
        offset: Offset,
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Int,
        imageHeight: Int
    ): Pair<Float, Float>? {
        val rect = computeFittedImageRect(containerWidth, containerHeight, imageWidth, imageHeight)
        if (rect.width <= 0f || rect.height <= 0f) return null
        if (offset.x < rect.left || offset.x > rect.right || offset.y < rect.top || offset.y > rect.bottom) {
            return null
        }
        val nx = ((offset.x - rect.left) / rect.width).coerceIn(0f, 1f)
        val ny = ((offset.y - rect.top) / rect.height).coerceIn(0f, 1f)
        return nx to ny
    }

    fun normalizedImageToContainerOffset(
        nx: Float,
        ny: Float,
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Int,
        imageHeight: Int
    ): Offset {
        val rect = computeFittedImageRect(containerWidth, containerHeight, imageWidth, imageHeight)
        return Offset(
            x = rect.left + nx.coerceIn(0f, 1f) * rect.width,
            y = rect.top + ny.coerceIn(0f, 1f) * rect.height
        )
    }
}
