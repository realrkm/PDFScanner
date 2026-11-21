package com.phonescanner.app.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.phonescanner.app.model.A4Orientation
import com.phonescanner.app.model.ScannedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Result of importing an external or app-owned PDF into editable page images.
 */
data class ImportedPdfResult(
    val pages: List<ScannedPage>,
    val detectedOrientation: A4Orientation
)

/**
 * Imports pages from a PDF [Uri] into JPEG page images cached under `cacheDir/scans`.
 */
object PdfPageImporter {

    private const val DPI_300_SCALE = 300f / 72f
    private const val MAX_RENDER_DIMENSION = 3508
    private const val JPEG_QUALITY = 95

    /**
     * Renders every page of the PDF at [uri] onto white ARGB_8888 bitmaps at 300 DPI scale
     * (capped so the longest edge is at most [MAX_RENDER_DIMENSION] px to prevent OOM),
     * saves each as a JPEG in `cacheDir/scans`, and returns the resulting [ImportedPdfResult].
     */
    suspend fun importPdfPages(
        context: Context,
        uri: Uri
    ): ImportedPdfResult = withContext(Dispatchers.IO) {
        val scansDir = File(context.cacheDir, "scans").apply { mkdirs() }
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: error("Unable to open PDF file descriptor for $uri")

        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val pageCount = renderer.pageCount
                require(pageCount > 0) { "PDF contains no pages" }

                val importedPages = mutableListOf<ScannedPage>()
                var detectedOrientation = A4Orientation.PORTRAIT
                val batchTimestamp = System.currentTimeMillis()

                for (index in 0 until pageCount) {
                    renderer.openPage(index).use { pdfPage ->
                        val pageWidthPt = pdfPage.width.coerceAtLeast(1)
                        val pageHeightPt = pdfPage.height.coerceAtLeast(1)

                        if (index == 0) {
                            detectedOrientation = if (pageWidthPt > pageHeightPt) {
                                A4Orientation.LANDSCAPE
                            } else {
                                A4Orientation.PORTRAIT
                            }
                        }

                        val maxPt = max(pageWidthPt, pageHeightPt).toFloat()
                        val effectiveScale = if (maxPt * DPI_300_SCALE > MAX_RENDER_DIMENSION) {
                            MAX_RENDER_DIMENSION.toFloat() / maxPt
                        } else {
                            DPI_300_SCALE
                        }

                        val renderWidth = (pageWidthPt * effectiveScale).roundToInt().coerceAtLeast(1)
                        val renderHeight = (pageHeightPt * effectiveScale).roundToInt().coerceAtLeast(1)

                        val bitmap = Bitmap.createBitmap(
                            renderWidth,
                            renderHeight,
                            Bitmap.Config.ARGB_8888
                        )

                        try {
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(Color.WHITE)
                            pdfPage.render(
                                bitmap,
                                null,
                                null,
                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                            )

                            val pageId = UUID.randomUUID().toString()
                            val outFile = File(
                                scansDir,
                                "import_${batchTimestamp}_${index}_${pageId.take(8)}.jpg"
                            )
                            FileOutputStream(outFile).use { out ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                            }

                            importedPages.add(
                                ScannedPage(
                                    id = pageId,
                                    imageFile = outFile,
                                    rotationDegrees = 0
                                )
                            )
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }

                ImportedPdfResult(
                    pages = importedPages,
                    detectedOrientation = detectedOrientation
                )
            }
        }
    }

    /**
     * Resolves a human-readable display name for [uri] from [OpenableColumns.DISPLAY_NAME],
     * falling back to `"Imported.pdf"`.
     */
    fun resolveDisplayName(context: Context, uri: Uri): String {
        val queriedName = try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0) cursor.getString(nameIndex) else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }

        return queriedName?.takeIf { it.isNotBlank() } ?: "Imported.pdf"
    }
}
