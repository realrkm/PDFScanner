package com.phonescanner.app.model

import android.net.Uri
import java.io.File

/**
 * Represents a single scanned or imported PDF page in the active document session.
 */
data class ScannedPage(
    val id: String,
    val imageFile: File,
    val rotationDegrees: Int = 0,
    val annotations: List<PageAnnotation> = emptyList()
)

/**
 * Represents a generated A4 PDF stored on the device.
 */
data class SavedPdfDocument(
    val id: String,
    val displayName: String,
    val uri: Uri,
    val sizeBytes: Long,
    val createdAtMillis: Long
)

/**
 * Tracks where the current editing session originated so Save can offer
 * "Overwrite Original" for app-owned PDFs vs "Save as New Copy".
 */
enum class PdfSourceType {
    NEW_SCAN,
    APP_PDF,
    IMPORTED_PDF
}

data class EditingSource(
    val type: PdfSourceType = PdfSourceType.NEW_SCAN,
    val displayName: String? = null,
    val originalUri: Uri? = null
)
