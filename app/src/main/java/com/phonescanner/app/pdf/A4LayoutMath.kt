package com.phonescanner.app.pdf

import kotlin.math.min

/**
 * Rectangle describing where a rotated image should be drawn inside an A4 page canvas.
 */
data class FitRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)

/**
 * Pure layout math for fitting scanned images cleanly inside A4 page bounds.
 */
object A4LayoutMath {

    /**
     * Returns effective (width, height) after applying a clockwise rotation in 90-degree steps.
     */
    fun effectiveDimensions(
        imageWidth: Int,
        imageHeight: Int,
        rotationDegrees: Int
    ): Pair<Int, Int> {
        val normalized = ((rotationDegrees % 360) + 360) % 360
        return if (normalized == 90 || normalized == 270) {
            imageHeight to imageWidth
        } else {
            imageWidth to imageHeight
        }
    }

    /**
     * Computes a centered aspect-fit rectangle for an image inside a target A4 canvas.
     */
    fun calculateFitRect(
        imageWidth: Int,
        imageHeight: Int,
        rotationDegrees: Int,
        canvasWidth: Float,
        canvasHeight: Float
    ): FitRect {
        require(imageWidth > 0 && imageHeight > 0) { "Image dimensions must be positive" }
        require(canvasWidth > 0f && canvasHeight > 0f) { "Canvas dimensions must be positive" }

        val (effW, effH) = effectiveDimensions(imageWidth, imageHeight, rotationDegrees)
        val scale = min(canvasWidth / effW.toFloat(), canvasHeight / effH.toFloat())
        val drawnWidth = effW * scale
        val drawnHeight = effH * scale
        val left = (canvasWidth - drawnWidth) / 2f
        val top = (canvasHeight - drawnHeight) / 2f
        return FitRect(left = left, top = top, width = drawnWidth, height = drawnHeight)
    }
}
