package com.phonescanner.app.model

import android.net.Uri
import java.io.File

/**
 * Represents a single scanned page in the active document session.
 */
data class ScannedPage(
    val id: String,
    val imageFile: File,
    val rotationDegrees: Int = 0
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
