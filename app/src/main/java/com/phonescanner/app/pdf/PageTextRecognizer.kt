package com.phonescanner.app.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.phonescanner.app.model.A4Orientation
import com.phonescanner.app.model.DetectedTextRegion
import com.phonescanner.app.model.ScannedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Runs on-device ML Kit text recognition on a [ScannedPage] and maps detected text lines
 * into normalized (0f..1f) A4 sheet coordinates.
 */
object PageTextRecognizer {

    private const val MAX_OCR_DIMENSION = 2000

    /**
     * Detects text lines on [page] and returns their bounding boxes in normalized (0f..1f)
     * A4 sheet coordinates for the given [orientation].
     */
    suspend fun detectTextRegions(
        page: ScannedPage,
        orientation: A4Orientation
    ): List<DetectedTextRegion> = withContext(Dispatchers.IO) {
        val decodedBitmap = decodeSampledBitmap(page.imageFile, MAX_OCR_DIMENSION)
            ?: return@withContext emptyList()

        val rotatedBitmap = rotateBitmapIfNeeded(decodedBitmap, page.rotationDegrees)
        val uprightWidth = rotatedBitmap.width
        val uprightHeight = rotatedBitmap.height

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val inputImage = InputImage.fromBitmap(rotatedBitmap, 0)
            val visionText = awaitTextRecognition(recognizer.process(inputImage))

            val regions = mutableListOf<DetectedTextRegion>()
            for (block in visionText.textBlocks) {
                for (line in block.lines) {
                    val box = line.boundingBox ?: continue
                    val lineText = line.text.trim()
                    if (lineText.isEmpty()) continue
                    regions.add(
                        mapImageBoxToNormalizedSheet(
                            text = lineText,
                            boxLeft = box.left,
                            boxTop = box.top,
                            boxRight = box.right,
                            boxBottom = box.bottom,
                            uprightImageWidth = uprightWidth,
                            uprightImageHeight = uprightHeight,
                            orientation = orientation
                        )
                    )
                }
            }
            regions
        } finally {
            recognizer.close()
            if (!rotatedBitmap.isRecycled) {
                rotatedBitmap.recycle()
            }
        }
    }

    /**
     * Pure coordinate transform mapping a bounding box in upright image pixel coordinates
     * into normalized (0f..1f) A4 sheet coordinates.
     */
    internal fun mapImageBoxToNormalizedSheet(
        text: String,
        boxLeft: Int,
        boxTop: Int,
        boxRight: Int,
        boxBottom: Int,
        uprightImageWidth: Int,
        uprightImageHeight: Int,
        orientation: A4Orientation
    ): DetectedTextRegion {
        require(uprightImageWidth > 0 && uprightImageHeight > 0) {
            "Upright image dimensions must be positive"
        }

        val canvasWidth = orientation.dpi300Width.toFloat()
        val canvasHeight = orientation.dpi300Height.toFloat()
        val fitRect = A4LayoutMath.calculateFitRect(
            imageWidth = uprightImageWidth,
            imageHeight = uprightImageHeight,
            rotationDegrees = 0,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight
        )

        val scaleX = fitRect.width / uprightImageWidth.toFloat()
        val scaleY = fitRect.height / uprightImageHeight.toFloat()

        val sheetLeft = fitRect.left + boxLeft.toFloat() * scaleX
        val sheetTop = fitRect.top + boxTop.toFloat() * scaleY
        val sheetRight = fitRect.left + boxRight.toFloat() * scaleX
        val sheetBottom = fitRect.top + boxBottom.toFloat() * scaleY

        val normLeft = (sheetLeft / canvasWidth).coerceIn(0f, 1f)
        val normTop = (sheetTop / canvasHeight).coerceIn(0f, 1f)
        val normRight = (sheetRight / canvasWidth).coerceIn(normLeft, 1f)
        val normBottom = (sheetBottom / canvasHeight).coerceIn(normTop, 1f)

        return DetectedTextRegion(
            text = text,
            left = normLeft,
            top = normTop,
            width = (normRight - normLeft).coerceAtLeast(0f),
            height = (normBottom - normTop).coerceAtLeast(0f)
        )
    }

    private suspend fun awaitTextRecognition(
        task: com.google.android.gms.tasks.Task<Text>
    ): Text = suspendCancellableCoroutine { continuation ->
        task.addOnSuccessListener { result ->
            if (continuation.isActive) {
                continuation.resume(result)
            }
        }.addOnFailureListener { exception ->
            if (continuation.isActive) {
                continuation.resumeWithException(exception)
            }
        }.addOnCanceledListener {
            if (continuation.isActive) {
                continuation.cancel()
            }
        }
    }

    private fun decodeSampledBitmap(file: File, maxDimension: Int): Bitmap? {
        if (!file.exists()) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var inSampleSize = 1
        while ((bounds.outWidth / inSampleSize) > maxDimension ||
            (bounds.outHeight / inSampleSize) > maxDimension
        ) {
            inSampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
    }

    private fun rotateBitmapIfNeeded(source: Bitmap, rotationDegrees: Int): Bitmap {
        val normalized = ((rotationDegrees % 360) + 360) % 360
        if (normalized == 0) return source

        val matrix = Matrix().apply {
            postRotate(normalized.toFloat())
        }
        val rotated = Bitmap.createBitmap(
            source,
            0,
            0,
            source.width,
            source.height,
            matrix,
            true
        )
        if (rotated !== source && !source.isRecycled) {
            source.recycle()
        }
        return rotated
    }
}
