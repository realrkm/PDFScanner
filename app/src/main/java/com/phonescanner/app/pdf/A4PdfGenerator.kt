package com.phonescanner.app.pdf

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.phonescanner.app.model.A4Orientation
import com.phonescanner.app.model.PageAnnotation
import com.phonescanner.app.model.SavedPdfDocument
import com.phonescanner.app.model.ScannedPage
import com.phonescanner.app.model.SignatureAnnotation
import com.phonescanner.app.model.TextAnnotation
import com.phonescanner.app.model.WhiteoutAnnotation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Generates 300 DPI A4 PDF documents from scanned pages and manages saved PDF files.
 */
object A4PdfGenerator {

    private const val APP_FOLDER = "PDFScanner"

    /**
     * Renders [pages] (including non-destructive annotations) into an A4 PDF at 300 DPI resolution
     * in the given [orientation] and saves it to the device's Documents/PDFScanner folder
     * (MediaStore on API 29+, app-private pdfs directory via FileProvider on API 26-28).
     */
    suspend fun generateAndSavePdf(
        context: Context,
        pages: List<ScannedPage>,
        orientation: A4Orientation,
        rawFileName: String
    ): SavedPdfDocument = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "Cannot generate PDF with no pages" }

        val sanitizedName = sanitizePdfFileName(rawFileName)
        val pdfDocument = buildPdfDocument(pages, orientation)
        try {
            writePdfToStorage(context, pdfDocument, sanitizedName)
        } finally {
            pdfDocument.close()
        }
    }

    /**
     * Renders [pages] (including non-destructive annotations) into an A4 PDF at 300 DPI resolution
     * and overwrites an existing PDF at [existingUri].
     */
    suspend fun overwriteExistingPdf(
        context: Context,
        pages: List<ScannedPage>,
        orientation: A4Orientation,
        existingUri: Uri,
        displayName: String
    ): SavedPdfDocument = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "Cannot generate PDF with no pages" }

        val pdfDocument = buildPdfDocument(pages, orientation)
        try {
            val resolver = context.contentResolver
            val outputStream = try {
                resolver.openOutputStream(existingUri, "wt")
            } catch (_: Exception) {
                null
            } ?: resolver.openOutputStream(existingUri, "w")
                ?: error("Failed to open output stream for $existingUri")

            outputStream.use { out ->
                pdfDocument.writeTo(out)
            }

            val sizeBytes = try {
                resolver.openFileDescriptor(existingUri, "r")?.use { it.statSize } ?: 0L
            } catch (_: Exception) {
                0L
            }

            SavedPdfDocument(
                id = existingUri.toString(),
                displayName = displayName,
                uri = existingUri,
                sizeBytes = sizeBytes,
                createdAtMillis = System.currentTimeMillis()
            )
        } finally {
            pdfDocument.close()
        }
    }

    private fun buildPdfDocument(
        pages: List<ScannedPage>,
        orientation: A4Orientation
    ): PdfDocument {
        val pdfDocument = PdfDocument()
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val canvasWidth = orientation.dpi300Width.toFloat()
        val canvasHeight = orientation.dpi300Height.toFloat()
        val pointScaleX = orientation.pdfPointWidth.toFloat() / canvasWidth
        val pointScaleY = orientation.pdfPointHeight.toFloat() / canvasHeight

        try {
            pages.forEachIndexed { index, page ->
                val pageInfo = PdfDocument.PageInfo.Builder(
                    orientation.pdfPointWidth,
                    orientation.pdfPointHeight,
                    index + 1
                ).create()

                val pdfPage = pdfDocument.startPage(pageInfo)
                val canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)

                val bitmap = decodeSampledBitmap(
                    file = page.imageFile,
                    reqWidth = orientation.dpi300Width,
                    reqHeight = orientation.dpi300Height
                )

                // Map 300 DPI coordinates into exact A4 PostScript point coordinates (595x842 or 842x595)
                canvas.save()
                canvas.scale(pointScaleX, pointScaleY)
                try {
                    if (bitmap != null) {
                        try {
                            val fitRect = A4LayoutMath.calculateFitRect(
                                imageWidth = bitmap.width,
                                imageHeight = bitmap.height,
                                rotationDegrees = page.rotationDegrees,
                                canvasWidth = canvasWidth,
                                canvasHeight = canvasHeight
                            )
                            val (effW, effH) = A4LayoutMath.effectiveDimensions(
                                imageWidth = bitmap.width,
                                imageHeight = bitmap.height,
                                rotationDegrees = page.rotationDegrees
                            )

                            val matrix = Matrix().apply {
                                postTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
                                postRotate(page.rotationDegrees.toFloat())
                                postScale(fitRect.width / effW.toFloat(), fitRect.height / effH.toFloat())
                                postTranslate(
                                    fitRect.left + fitRect.width / 2f,
                                    fitRect.top + fitRect.height / 2f
                                )
                            }
                            canvas.drawBitmap(bitmap, matrix, bitmapPaint)
                        } finally {
                            bitmap.recycle()
                        }
                    }

                    renderAnnotations(
                        canvas = canvas,
                        annotations = page.annotations,
                        canvasWidth = canvasWidth,
                        canvasHeight = canvasHeight,
                        bitmapPaint = bitmapPaint
                    )
                } finally {
                    canvas.restore()
                }

                pdfDocument.finishPage(pdfPage)
            }
            return pdfDocument
        } catch (e: Exception) {
            pdfDocument.close()
            throw e
        }
    }

    private fun renderAnnotations(
        canvas: Canvas,
        annotations: List<PageAnnotation>,
        canvasWidth: Float,
        canvasHeight: Float,
        bitmapPaint: Paint
    ) {
        if (annotations.isEmpty()) return

        val whiteoutPaint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        for (annotation in annotations) {
            when (annotation) {
                is WhiteoutAnnotation -> {
                    val left = annotation.left * canvasWidth
                    val top = annotation.top * canvasHeight
                    val right = (annotation.left + annotation.width) * canvasWidth
                    val bottom = (annotation.top + annotation.height) * canvasHeight
                    canvas.drawRect(left, top, right, bottom, whiteoutPaint)
                }

                is TextAnnotation -> {
                    if (annotation.text.isEmpty()) continue
                    val textPaint = Paint().apply {
                        isAntiAlias = true
                        color = annotation.colorArgb
                        typeface = if (annotation.isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                        textSize = annotation.fontSizeSp * (canvasWidth / 360f)
                    }
                    val startX = annotation.x * canvasWidth
                    val startY = annotation.y * canvasHeight - textPaint.fontMetrics.top
                    val lines = annotation.text.split('\n')
                    lines.forEachIndexed { lineIndex, line ->
                        canvas.drawText(
                            line,
                            startX,
                            startY + lineIndex * textPaint.fontSpacing,
                            textPaint
                        )
                    }
                }

                is SignatureAnnotation -> {
                    if (!annotation.signatureFile.exists()) continue
                    val boxLeft = annotation.left * canvasWidth
                    val boxTop = annotation.top * canvasHeight
                    val boxWidth = annotation.width * canvasWidth
                    val boxHeight = annotation.height * canvasHeight
                    if (boxWidth <= 0f || boxHeight <= 0f) continue

                    val sigBitmap = decodeSampledBitmap(
                        file = annotation.signatureFile,
                        reqWidth = boxWidth.roundToInt().coerceAtLeast(1),
                        reqHeight = boxHeight.roundToInt().coerceAtLeast(1)
                    ) ?: continue

                    try {
                        val fit = A4LayoutMath.calculateFitRect(
                            imageWidth = sigBitmap.width,
                            imageHeight = sigBitmap.height,
                            rotationDegrees = 0,
                            canvasWidth = boxWidth,
                            canvasHeight = boxHeight
                        )
                        val dstRect = RectF(
                            boxLeft + fit.left,
                            boxTop + fit.top,
                            boxLeft + fit.left + fit.width,
                            boxTop + fit.top + fit.height
                        )
                        canvas.drawBitmap(sigBitmap, null, dstRect, bitmapPaint)
                    } finally {
                        sigBitmap.recycle()
                    }
                }
            }
        }
    }

    /**
     * Lists recently exported PDFs created by PhoneScanner.
     */
    suspend fun loadRecentPdfs(context: Context): List<SavedPdfDocument> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStorePdfs(context)
        } else {
            queryLegacyPdfs(context)
        }
    }

    private fun writePdfToStorage(
        context: Context,
        pdfDocument: PdfDocument,
        fileName: String
    ): SavedPdfDocument {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOCUMENTS}/$APP_FOLDER"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values)
                ?: error("Failed to create MediaStore entry for $fileName")

            try {
                resolver.openOutputStream(uri)?.use { out: OutputStream ->
                    pdfDocument.writeTo(out)
                } ?: error("Failed to open output stream for $uri")

                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)

                val sizeBytes = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
                SavedPdfDocument(
                    id = uri.toString(),
                    displayName = fileName,
                    uri = uri,
                    sizeBytes = sizeBytes,
                    createdAtMillis = System.currentTimeMillis()
                )
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val dir = File(context.filesDir, "pdfs").apply { mkdirs() }
            val outFile = uniqueFile(dir, fileName)
            FileOutputStream(outFile).use { out ->
                pdfDocument.writeTo(out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            SavedPdfDocument(
                id = outFile.absolutePath,
                displayName = outFile.name,
                uri = uri,
                sizeBytes = outFile.length(),
                createdAtMillis = outFile.lastModified()
            )
        }
    }

    private fun queryMediaStorePdfs(context: Context): List<SavedPdfDocument> {
        val result = mutableListOf<SavedPdfDocument>()
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED
        )
        val selection = "${MediaStore.MediaColumns.MIME_TYPE} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("application/pdf", "%$APP_FOLDER%")
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: "Document.pdf"
                val size = cursor.getLong(sizeCol)
                val dateSeconds = cursor.getLong(dateCol)
                val uri = ContentUris.withAppendedId(collection, id)
                result.add(
                    SavedPdfDocument(
                        id = uri.toString(),
                        displayName = name,
                        uri = uri,
                        sizeBytes = size,
                        createdAtMillis = dateSeconds * 1000L
                    )
                )
            }
        }
        return result
    }

    private fun queryLegacyPdfs(context: Context): List<SavedPdfDocument> {
        val dir = File(context.filesDir, "pdfs")
        if (!dir.exists()) return emptyList()
        return dir.listFiles { file -> file.isFile && file.extension.equals("pdf", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                SavedPdfDocument(
                    id = file.absolutePath,
                    displayName = file.name,
                    uri = uri,
                    sizeBytes = file.length(),
                    createdAtMillis = file.lastModified()
                )
            }
            ?: emptyList()
    }

    private fun decodeSampledBitmap(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val maxReq = max(reqWidth, reqHeight)
        var inSampleSize = 1
        while ((bounds.outWidth / inSampleSize) > maxReq * 2 ||
            (bounds.outHeight / inSampleSize) > maxReq * 2
        ) {
            inSampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
    }

    internal fun sanitizePdfFileName(rawName: String): String {
        val cleaned = rawName.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { "Scan_${System.currentTimeMillis()}" }
        return if (cleaned.endsWith(".pdf", ignoreCase = true)) cleaned else "$cleaned.pdf"
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        val base = fileName.removeSuffix(".pdf")
        var candidate = File(dir, fileName)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$counter.pdf")
            counter++
        }
        return candidate
    }
}
