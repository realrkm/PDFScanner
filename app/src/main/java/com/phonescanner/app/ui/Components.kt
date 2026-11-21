package com.phonescanner.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CropLandscape
import androidx.compose.material.icons.filled.CropPortrait
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import coil.transform.Transformation
import com.phonescanner.app.model.A4Orientation
import com.phonescanner.app.model.ScannedPage
import com.phonescanner.app.model.SignatureAnnotation
import com.phonescanner.app.model.TextAnnotation
import com.phonescanner.app.model.WhiteoutAnnotation

/**
 * Coil transformation that rotates a bitmap clockwise by [degrees] (0, 90, 180, 270)
 * before ContentScale.Fit lays it out inside the A4 frame.
 */
class RotateTransformation(private val degrees: Int) : Transformation {
    override val cacheKey: String = "rotate_$degrees"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return input
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(input, 0, 0, input.width, input.height, matrix, true)
    }
}

@Composable
fun A4OrientationSelector(
    selected: A4Orientation,
    onSelect: (A4Orientation) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            A4Orientation.entries.forEach { orientation ->
                val isSelected = orientation == selected
                val icon = if (orientation == A4Orientation.PORTRAIT) {
                    Icons.Default.CropPortrait
                } else {
                    Icons.Default.CropLandscape
                }
                val containerColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 180),
                    label = "orientationPillContainer"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(durationMillis = 180),
                    label = "orientationPillContent"
                )

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(orientation) },
                    shape = RoundedCornerShape(10.dp),
                    color = containerColor,
                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                    border = if (isSelected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    } else {
                        null
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "A4 ${orientation.label}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun A4SheetPreview(
    page: ScannedPage,
    orientation: A4Orientation,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sheetShape = RoundedCornerShape(8.dp)
    Surface(
        modifier = modifier
            .aspectRatio(orientation.aspectRatio)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
                shape = sheetShape
            ),
        shape = sheetShape,
        color = Color.White,
        shadowElevation = 5.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
        ) {
            val sheetW = maxWidth
            val sheetH = maxHeight

            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(page.imageFile)
                    .transformations(RotateTransformation(page.rotationDegrees))
                    .crossfade(true)
                    .build(),
                contentDescription = "Scanned document page",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            page.annotations.forEach { annotation ->
                when (annotation) {
                    is WhiteoutAnnotation -> {
                        Box(
                            modifier = Modifier
                                .offset(x = sheetW * annotation.left, y = sheetH * annotation.top)
                                .size(width = sheetW * annotation.width, height = sheetH * annotation.height)
                                .background(Color.White)
                        )
                    }

                    is TextAnnotation -> {
                        val scaledSp = (annotation.fontSizeSp * (sheetW.value / 360f)).coerceAtLeast(4f)
                        Text(
                            text = annotation.text,
                            color = Color(annotation.colorArgb),
                            fontSize = scaledSp.sp,
                            lineHeight = (scaledSp * 1.2f).sp,
                            fontWeight = if (annotation.isBold) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.offset(
                                x = sheetW * annotation.x,
                                y = sheetH * annotation.y
                            )
                        )
                    }

                    is SignatureAnnotation -> {
                        AsyncImage(
                            model = annotation.signatureFile,
                            contentDescription = "Signature",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .offset(x = sheetW * annotation.left, y = sheetH * annotation.top)
                                .size(width = sheetW * annotation.width, height = sheetH * annotation.height)
                        )
                    }
                }
            }
        }
    }
}

fun openPdfDocument(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Open A4 PDF"))
    } catch (_: Exception) {
        Toast.makeText(context, "No PDF viewer app found on this device.", Toast.LENGTH_SHORT).show()
    }
}

fun sharePdfDocument(context: Context, uri: Uri, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Share $title"))
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to share PDF.", Toast.LENGTH_SHORT).show()
    }
}
