package com.phonescanner.app.pdf

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.phonescanner.app.model.A4Orientation
import com.phonescanner.app.model.SavedPdfDocument
import com.phonescanner.app.model.ScannedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.max

/**
 * Generates 300 DPI A4 PDF documents from scanned pages and manages saved PDF files.
 */
object A4PdfGenerator {

    private const val APP_FOLDER = "PhoneScanner"

    /**
     * Renders [pages] into an A4 PDF at 300 DPI resolution in the given [orientation]
     * and saves it to the device's Documents/PhoneScanner folder (MediaStore on API 29+,
     * app-private pdfs directory via FileProvider on API 26-28).
     */
    suspend fun generateAndSavePdf(
        context: Context,
        pages: List<ScannedPage>,
        orientation: A4Orientation,
        rawFileName: String
    ): SavedPdfDocument = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "Cannot generate PDF with no pages" }

        val sanitizedName = sanitizePdfFileName(rawFileName)
        val pdfDocument = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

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

                if (bitmap != null) {
                    try {
                        val canvasWidth = orientation.dpi300Width.toFloat()
                        val canvasHeight = orientation.dpi300Height.toFloat()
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

                        // Map 300 DPI coordinates into exact A4 PostScript point coordinates (595x842 or 842x595)
                        val pointScaleX = orientation.pdfPointWidth.toFloat() / canvasWidth
                        val pointScaleY = orientation.pdfPointHeight.toFloat() / canvasHeight

                        canvas.save()
                        canvas.scale(pointScaleX, pointScaleY)

                        val matrix = Matrix().apply {
                            postTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
                            postRotate(page.rotationDegrees.toFloat())
                            postScale(fitRect.width / effW.toFloat(), fitRect.height / effH.toFloat())
                            postTranslate(
                                fitRect.left + fitRect.width / 2f,
                                fitRect.top + fitRect.height / 2f
                            )
                        }
                        canvas.drawBitmap(bitmap, matrix, paint)
                        canvas.restore()
                    } finally {
                        bitmap.recycle()
                    }
                }

                pdfDocument.finishPage(pdfPage)
            }

            writePdfToStorage(context, pdfDocument, sanitizedName)
        } finally {
            pdfDocument.close()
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
