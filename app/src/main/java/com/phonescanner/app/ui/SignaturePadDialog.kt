package com.phonescanner.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.phonescanner.app.model.SavedSignature
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class DrawnStroke(
    val points: List<Offset>,
    val color: Color,
    val strokeWidthPx: Float
)

private enum class StrokeThickness(val label: String, val widthDp: Float) {
    THIN("Thin", 2.5f),
    MEDIUM("Medium", 4.5f),
    BOLD("Bold", 7.5f)
}

private data class InkColorOption(
    val label: String,
    val color: Color
)

private val SignatureInkColors = listOf(
    InkColorOption("Black", Color(0xFF0F172A)),
    InkColorOption("Blue", Color(0xFF1D4ED8))
)

@Composable
fun SignaturePadDialog(
    savedSignatures: List<SavedSignature>,
    onDismiss: () -> Unit,
    onSelectSavedSignature: (File) -> Unit,
    onDeleteSavedSignature: (String) -> Unit,
    onConfirmNewSignature: (bitmap: Bitmap, saveForReuse: Boolean) -> Unit
) {
    val density = LocalDensity.current

    var strokes by remember { mutableStateOf<List<DrawnStroke>>(emptyList()) }
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var selectedInkColor by remember { mutableStateOf(SignatureInkColors.first().color) }
    var selectedThickness by remember { mutableStateOf(StrokeThickness.MEDIUM) }
    var saveForReuse by remember { mutableStateOf(true) }

    val strokeWidthPx = with(density) { selectedThickness.widthDp.dp.toPx() }
    val latestInkColor by rememberUpdatedState(selectedInkColor)
    val latestStrokeWidthPx by rememberUpdatedState(strokeWidthPx)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Add Signature",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close signature pad"
                        )
                    }
                }

                // Saved signatures strip
                if (savedSignatures.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Saved Signatures (tap to insert)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(savedSignatures, key = { it.id }) { sig ->
                                Surface(
                                    modifier = Modifier
                                        .width(120.dp)
                                        .height(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectSavedSignature(sig.file) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White,
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        AsyncImage(
                                            model = sig.file,
                                            contentDescription = "Saved signature",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                        IconButton(
                                            onClick = { onDeleteSavedSignature(sig.id) },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(2.dp)
                                                .size(22.dp)
                                                .background(
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                                        alpha = 0.85f
                                                    ),
                                                    shape = CircleShape
                                                )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Delete saved signature",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }

                // Drawing Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(
                            width = 1.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp)
                        )
                ) {
                    if (strokes.isEmpty() && currentPoints.isEmpty()) {
                        Text(
                            text = "Draw your signature here",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        currentPoints = listOf(offset)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        currentPoints = currentPoints + change.position
                                    },
                                    onDragEnd = {
                                        if (currentPoints.isNotEmpty()) {
                                            strokes = strokes + DrawnStroke(
                                                points = currentPoints,
                                                color = latestInkColor,
                                                strokeWidthPx = latestStrokeWidthPx
                                            )
                                            currentPoints = emptyList()
                                        }
                                    },
                                    onDragCancel = {
                                        currentPoints = emptyList()
                                    }
                                )
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { offset ->
                                        strokes = strokes + DrawnStroke(
                                            points = listOf(offset),
                                            color = latestInkColor,
                                            strokeWidthPx = latestStrokeWidthPx
                                        )
                                    }
                                )
                            }
                    ) {
                        // Subtle signature baseline guide
                        val guideY = size.height * 0.78f
                        drawLine(
                            color = Color(0xFFE2E8F0),
                            start = Offset(24f, guideY),
                            end = Offset(size.width - 24f, guideY),
                            strokeWidth = 2f
                        )

                        strokes.forEach { stroke ->
                            drawSignatureStroke(stroke)
                        }
                        if (currentPoints.isNotEmpty()) {
                            drawSignatureStroke(
                                DrawnStroke(
                                    points = currentPoints,
                                    color = selectedInkColor,
                                    strokeWidthPx = strokeWidthPx
                                )
                            )
                        }
                    }
                }

                // Ink Color + Undo / Clear controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SignatureInkColors.forEach { option ->
                            val isSelected = selectedInkColor == option.color
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedInkColor = option.color },
                                label = { Text(option.label) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(option.color)
                                    )
                                }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (strokes.isNotEmpty()) {
                                    strokes = strokes.dropLast(1)
                                }
                            },
                            enabled = strokes.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Undo stroke"
                            )
                        }
                        IconButton(
                            onClick = {
                                strokes = emptyList()
                                currentPoints = emptyList()
                            },
                            enabled = strokes.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Clear signature"
                            )
                        }
                    }
                }

                // Stroke Thickness chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Stroke",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StrokeThickness.entries.forEach { thickness ->
                        FilterChip(
                            selected = selectedThickness == thickness,
                            onClick = { selectedThickness = thickness },
                            label = { Text(thickness.label) }
                        )
                    }
                }

                // Save for reuse checkbox
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { saveForReuse = !saveForReuse }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = saveForReuse,
                        onCheckedChange = { saveForReuse = it }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Save signature for reuse",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val bitmap = renderStrokesToBitmap(strokes)
                            if (bitmap != null) {
                                onConfirmNewSignature(bitmap, saveForReuse)
                            }
                        },
                        enabled = strokes.isNotEmpty()
                    ) {
                        Text(
                            text = "Add Signature",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSignatureStroke(stroke: DrawnStroke) {
    val points = stroke.points
    if (points.isEmpty()) return

    if (points.size == 1) {
        drawCircle(
            color = stroke.color,
            radius = stroke.strokeWidthPx / 2f,
            center = points.first()
        )
        return
    }

    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val midX = (prev.x + curr.x) / 2f
            val midY = (prev.y + curr.y) / 2f
            quadraticTo(prev.x, prev.y, midX, midY)
        }
        val last = points.last()
        lineTo(last.x, last.y)
    }

    drawPath(
        path = path,
        color = stroke.color,
        style = Stroke(
            width = stroke.strokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun renderStrokesToBitmap(strokes: List<DrawnStroke>): Bitmap? {
    if (strokes.isEmpty()) return null

    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY

    for (stroke in strokes) {
        val halfStroke = stroke.strokeWidthPx / 2f
        for (pt in stroke.points) {
            minX = min(minX, pt.x - halfStroke)
            minY = min(minY, pt.y - halfStroke)
            maxX = max(maxX, pt.x + halfStroke)
            maxY = max(maxY, pt.y + halfStroke)
        }
    }

    if (!minX.isFinite() || !minY.isFinite() || !maxX.isFinite() || !maxY.isFinite()) {
        return null
    }

    val paddingPx = 16f
    minX -= paddingPx
    minY -= paddingPx
    maxX += paddingPx
    maxY += paddingPx

    val contentWidth = (maxX - minX).coerceAtLeast(1f)
    val contentHeight = (maxY - minY).coerceAtLeast(1f)

    val maxDimension = 600f
    val scale = min(maxDimension / contentWidth, maxDimension / contentHeight)

    val bitmapWidth = (contentWidth * scale).roundToInt().coerceAtLeast(24)
    val bitmapHeight = (contentHeight * scale).roundToInt().coerceAtLeast(24)

    val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    for (stroke in strokes) {
        val pts = stroke.points
        if (pts.isEmpty()) continue

        paint.color = stroke.color.toArgb()
        paint.strokeWidth = (stroke.strokeWidthPx * scale).coerceAtLeast(2f)

        if (pts.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(
                (pts[0].x - minX) * scale,
                (pts[0].y - minY) * scale,
                paint.strokeWidth / 2f,
                paint
            )
        } else {
            paint.style = Paint.Style.STROKE
            val path = AndroidPath().apply {
                moveTo((pts[0].x - minX) * scale, (pts[0].y - minY) * scale)
                for (i in 1 until pts.size) {
                    val prevX = (pts[i - 1].x - minX) * scale
                    val prevY = (pts[i - 1].y - minY) * scale
                    val currX = (pts[i].x - minX) * scale
                    val currY = (pts[i].y - minY) * scale
                    quadTo(prevX, prevY, (prevX + currX) / 2f, (prevY + currY) / 2f)
                }
                val last = pts.last()
                lineTo((last.x - minX) * scale, (last.y - minY) * scale)
            }
            canvas.drawPath(path, paint)
        }
    }

    return bitmap
}
