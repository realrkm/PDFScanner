package com.phonescanner.app.model

import java.io.File
import java.util.UUID

/**
 * Non-destructive page annotations stored in normalized (0f..1f) A4 sheet coordinates
 * so edits render consistently on screen and at 300 DPI in exported PDFs.
 */
sealed interface PageAnnotation {
    val id: String
}

/**
 * Solid white cover-up rectangle used to hide/erase existing text on a page.
 */
data class WhiteoutAnnotation(
    override val id: String = UUID.randomUUID().toString(),
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) : PageAnnotation

/**
 * Styled text overlay placed on a page.
 */
data class TextAnnotation(
    override val id: String = UUID.randomUUID().toString(),
    val text: String,
    val x: Float,
    val y: Float,
    val fontSizeSp: Float = 16f,
    val colorArgb: Int = 0xFF0F172A.toInt(),
    val isBold: Boolean = false
) : PageAnnotation

/**
 * Transparent PNG signature placed on a page.
 */
data class SignatureAnnotation(
    override val id: String = UUID.randomUUID().toString(),
    val signatureFile: File,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) : PageAnnotation

/**
 * OCR-detected text line in normalized (0f..1f) A4 sheet coordinates.
 */
data class DetectedTextRegion(
    val text: String,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)

/**
 * A reusable signature PNG saved locally on the device.
 */
data class SavedSignature(
    val id: String,
    val file: File,
    val createdAtMillis: Long
)
