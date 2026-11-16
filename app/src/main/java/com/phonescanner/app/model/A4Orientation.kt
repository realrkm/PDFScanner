package com.phonescanner.app.model

/**
 * Supported A4 paper orientations for displaying scanned pages and exporting PDFs.
 */
enum class A4Orientation(
    val label: String,
    val aspectRatio: Float,
    val pdfPointWidth: Int,
    val pdfPointHeight: Int,
    val dpi300Width: Int,
    val dpi300Height: Int
) {
    PORTRAIT(
        label = "Portrait",
        aspectRatio = 210f / 297f,
        pdfPointWidth = 595,
        pdfPointHeight = 842,
        dpi300Width = 2480,
        dpi300Height = 3508
    ),
    LANDSCAPE(
        label = "Landscape",
        aspectRatio = 297f / 210f,
        pdfPointWidth = 842,
        pdfPointHeight = 595,
        dpi300Width = 3508,
        dpi300Height = 2480
    )
}
