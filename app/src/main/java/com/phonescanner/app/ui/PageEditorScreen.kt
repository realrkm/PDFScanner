package com.phonescanner.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.phonescanner.app.model.A4Orientation
import com.phonescanner.app.model.DetectedTextRegion
import com.phonescanner.app.model.PageAnnotation
import com.phonescanner.app.model.SavedSignature
import com.phonescanner.app.model.ScannedPage
import com.phonescanner.app.model.SignatureAnnotation
import com.phonescanner.app.model.TextAnnotation
import com.phonescanner.app.model.WhiteoutAnnotation
import java.io.File
import kotlin.math.roundToInt

private data class TextDialogState(
    val editingId: String? = null,
    val initialText: String = "",
    val initialX: Float = 0.15f,
    val initialY: Float = 0.45f,
    val initialFontSizeSp: Float = 16f,
    val initialColorArgb: Int = 0xFF0F172A.toInt(),
    val initialIsBold: Boolean = false
)

private val TextColorPresets = listOf(
    Color(0xFF0F172A), // Black
    Color(0xFF1D4ED8), // Blue
    Color(0xFFDC2626), // Red
    Color(0xFF475569)  // Dark Gray
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageEditorScreen(
    page: ScannedPage,
    pageNumber: Int,
    orientation: A4Orientation,
    savedSignatures: List<SavedSignature>,
    detectedTextRegions: List<DetectedTextRegion>,
    isDetectingText: Boolean,
    onBack: () -> Unit,
    onApplyAnnotations: (List<PageAnnotation>) -> Unit,
    onDetectText: () -> Unit,
    onCreateSignature: (Bitmap, Boolean, (File) -> Unit) -> Unit,
    onDeleteSavedSignature: (String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var annotations by remember(page.id) { mutableStateOf(page.annotations) }
    var undoStack by remember(page.id) { mutableStateOf<List<List<PageAnnotation>>>(emptyList()) }
    var selectedAnnotationId by remember(page.id) { mutableStateOf<String?>(null) }
    var ocrModeActive by remember(page.id) { mutableStateOf(false) }

    var showSignaturePad by remember { mutableStateOf(false) }
    var textDialogState by remember { mutableStateOf<TextDialogState?>(null) }
    var selectedOcrRegion by remember { mutableStateOf<DetectedTextRegion?>(null) }
    var sheetSizePx by remember { mutableStateOf(IntSize.Zero) }

    fun pushUndoSnapshot() {
        undoStack = (undoStack + listOf(annotations)).takeLast(50)
    }

    fun commitAnnotations(updated: List<PageAnnotation>) {
        pushUndoSnapshot()
        annotations = updated
    }

    fun updateAnnotationLive(updated: PageAnnotation) {
        annotations = annotations.map { if (it.id == updated.id) updated else it }
    }

    fun handleUndo() {
        if (undoStack.isNotEmpty()) {
            annotations = undoStack.last()
            undoStack = undoStack.dropLast(1)
            if (selectedAnnotationId != null && annotations.none { it.id == selectedAnnotationId }) {
                selectedAnnotationId = null
            }
        }
    }

    fun placeSignatureFile(file: File) {
        val signature = SignatureAnnotation(
            signatureFile = file,
            left = 0.3f,
            top = 0.7f,
            width = 0.4f,
            height = 0.14f
        )
        commitAnnotations(annotations + signature)
        selectedAnnotationId = signature.id
        showSignaturePad = false
    }

    val selectedAnnotation = remember(annotations, selectedAnnotationId) {
        annotations.find { it.id == selectedAnnotationId }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Edit Page $pageNumber",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = ::handleUndo,
                        enabled = undoStack.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo"
                        )
                    }
                    Button(
                        onClick = { onApplyAnnotations(annotations) },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            text = "Save",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Contextual selection bar
                if (selectedAnnotation != null) {
                    SelectionActionBar(
                        annotation = selectedAnnotation,
                        onEditText = { textAnn ->
                            textDialogState = TextDialogState(
                                editingId = textAnn.id,
                                initialText = textAnn.text,
                                initialX = textAnn.x,
                                initialY = textAnn.y,
                                initialFontSizeSp = textAnn.fontSizeSp,
                                initialColorArgb = textAnn.colorArgb,
                                initialIsBold = textAnn.isBold
                            )
                        },
                        onDelete = {
                            val idToDelete = selectedAnnotation.id
                            commitAnnotations(annotations.filterNot { it.id == idToDelete })
                            selectedAnnotationId = null
                        }
                    )
                }

                // Bottom tool bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorToolButton(
                            icon = Icons.Default.TextFields,
                            label = "Add Text",
                            isActive = false,
                            onClick = {
                                textDialogState = TextDialogState()
                            }
                        )
                        EditorToolButton(
                            icon = Icons.Default.DocumentScanner,
                            label = "OCR Text",
                            isActive = ocrModeActive,
                            isLoading = isDetectingText,
                            onClick = {
                                val nextActive = !ocrModeActive
                                ocrModeActive = nextActive
                                if (nextActive && detectedTextRegions.isEmpty()) {
                                    onDetectText()
                                }
                            }
                        )
                        EditorToolButton(
                            icon = Icons.Default.CleaningServices,
                            label = "Whiteout",
                            isActive = false,
                            onClick = {
                                val whiteout = WhiteoutAnnotation(
                                    left = 0.25f,
                                    top = 0.45f,
                                    width = 0.5f,
                                    height = 0.08f
                                )
                                commitAnnotations(annotations + whiteout)
                                selectedAnnotationId = whiteout.id
                            }
                        )
                        EditorToolButton(
                            icon = Icons.Default.Draw,
                            label = "Sign",
                            isActive = false,
                            onClick = {
                                showSignaturePad = true
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { selectedAnnotationId = null })
                },
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val containerRatio = if (maxHeight > 0.dp) {
                    maxWidth / maxHeight
                } else {
                    orientation.aspectRatio
                }
                val sheetWidthDp = if (containerRatio > orientation.aspectRatio) {
                    maxHeight * orientation.aspectRatio
                } else {
                    maxWidth
                }
                val sheetHeightDp = sheetWidthDp / orientation.aspectRatio
                val sheetShape = RoundedCornerShape(6.dp)

                Surface(
                    modifier = Modifier.size(width = sheetWidthDp, height = sheetHeightDp),
                    shape = sheetShape,
                    color = Color.White,
                    shadowElevation = 6.dp,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White)
                            .onSizeChanged { sheetSizePx = it }
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { selectedAnnotationId = null })
                            }
                    ) {
                        // Base scanned page image
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(page.imageFile)
                                .transformations(RotateTransformation(page.rotationDegrees))
                                .crossfade(true)
                                .build(),
                            contentDescription = "Page $pageNumber preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        val sheetW = sheetSizePx.width.toFloat()
                        val sheetH = sheetSizePx.height.toFloat()

                        if (sheetW > 0f && sheetH > 0f) {
                            // Render annotations
                            annotations.forEach { annotation ->
                                key(annotation.id) {
                                    val isSelected = annotation.id == selectedAnnotationId
                                    when (annotation) {
                                        is WhiteoutAnnotation -> {
                                            WhiteoutAnnotationItem(
                                                annotation = annotation,
                                                sheetWidthPx = sheetW,
                                                sheetHeightPx = sheetH,
                                                isSelected = isSelected,
                                                onSelect = { selectedAnnotationId = annotation.id },
                                                onGestureStart = ::pushUndoSnapshot,
                                                onChange = ::updateAnnotationLive
                                            )
                                        }

                                        is TextAnnotation -> {
                                            TextAnnotationItem(
                                                annotation = annotation,
                                                sheetWidthPx = sheetW,
                                                sheetHeightPx = sheetH,
                                                sheetWidthDp = sheetWidthDp.value,
                                                isSelected = isSelected,
                                                onSelect = { selectedAnnotationId = annotation.id },
                                                onDoubleTap = {
                                                    selectedAnnotationId = annotation.id
                                                    textDialogState = TextDialogState(
                                                        editingId = annotation.id,
                                                        initialText = annotation.text,
                                                        initialX = annotation.x,
                                                        initialY = annotation.y,
                                                        initialFontSizeSp = annotation.fontSizeSp,
                                                        initialColorArgb = annotation.colorArgb,
                                                        initialIsBold = annotation.isBold
                                                    )
                                                },
                                                onGestureStart = ::pushUndoSnapshot,
                                                onChange = ::updateAnnotationLive
                                            )
                                        }

                                        is SignatureAnnotation -> {
                                            SignatureAnnotationItem(
                                                annotation = annotation,
                                                sheetWidthPx = sheetW,
                                                sheetHeightPx = sheetH,
                                                isSelected = isSelected,
                                                onSelect = { selectedAnnotationId = annotation.id },
                                                onGestureStart = ::pushUndoSnapshot,
                                                onChange = ::updateAnnotationLive
                                            )
                                        }
                                    }
                                }
                            }

                            // Render OCR detected text overlays
                            if (ocrModeActive) {
                                detectedTextRegions.forEach { region ->
                                    val boxWidthDp = with(density) { (region.width * sheetW).toDp() }
                                    val boxHeightDp = with(density) { (region.height * sheetH).toDp() }
                                    Box(
                                        modifier = Modifier
                                            .offset {
                                                IntOffset(
                                                    (region.left * sheetW).roundToInt(),
                                                    (region.top * sheetH).roundToInt()
                                                )
                                            }
                                            .size(width = boxWidthDp, height = boxHeightDp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(0xFF0EA5E9).copy(alpha = 0.22f))
                                            .border(
                                                width = 1.dp,
                                                color = Color(0xFF0284C7).copy(alpha = 0.8f),
                                                shape = RoundedCornerShape(3.dp)
                                            )
                                            .clickable { selectedOcrRegion = region }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // OCR Region Action Dialog
    selectedOcrRegion?.let { region ->
        AlertDialog(
            onDismissRequest = { selectedOcrRegion = null },
            title = { Text("Detected Text") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = region.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Text(
                        text = "Erase this text with a whiteout cover or replace it with new text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val whiteout = createPaddedWhiteout(region)
                            commitAnnotations(annotations + whiteout)
                            selectedAnnotationId = whiteout.id
                            selectedOcrRegion = null
                        }
                    ) {
                        Text("Erase Text")
                    }
                    Button(
                        onClick = {
                            val whiteout = createPaddedWhiteout(region)
                            commitAnnotations(annotations + whiteout)
                            selectedOcrRegion = null
                            textDialogState = TextDialogState(
                                initialText = region.text,
                                initialX = region.left.coerceIn(0f, 0.9f),
                                initialY = region.top.coerceIn(0f, 0.9f)
                            )
                        }
                    ) {
                        Text("Replace Text")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedOcrRegion = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Text Annotation Dialog
    textDialogState?.let { state ->
        TextAnnotationDialog(
            state = state,
            onDismiss = { textDialogState = null },
            onConfirm = { text, fontSizeSp, colorArgb, isBold ->
                if (state.editingId != null) {
                    val updated = annotations.map { ann ->
                        if (ann is TextAnnotation && ann.id == state.editingId) {
                            ann.copy(
                                text = text,
                                fontSizeSp = fontSizeSp,
                                colorArgb = colorArgb,
                                isBold = isBold
                            )
                        } else {
                            ann
                        }
                    }
                    commitAnnotations(updated)
                    selectedAnnotationId = state.editingId
                } else {
                    val created = TextAnnotation(
                        text = text,
                        x = state.initialX,
                        y = state.initialY,
                        fontSizeSp = fontSizeSp,
                        colorArgb = colorArgb,
                        isBold = isBold
                    )
                    commitAnnotations(annotations + created)
                    selectedAnnotationId = created.id
                }
                textDialogState = null
            }
        )
    }

    // Signature Pad Dialog
    if (showSignaturePad) {
        SignaturePadDialog(
            savedSignatures = savedSignatures,
            onDismiss = { showSignaturePad = false },
            onSelectSavedSignature = { file -> placeSignatureFile(file) },
            onDeleteSavedSignature = onDeleteSavedSignature,
            onConfirmNewSignature = { bitmap, saveForReuse ->
                onCreateSignature(bitmap, saveForReuse) { file ->
                    placeSignatureFile(file)
                }
            }
        )
    }
}

private fun createPaddedWhiteout(region: DetectedTextRegion): WhiteoutAnnotation {
    val padX = 0.008f
    val padY = 0.005f
    val left = (region.left - padX).coerceIn(0f, 0.96f)
    val top = (region.top - padY).coerceIn(0f, 0.96f)
    val width = (region.width + padX * 2f).coerceIn(0.04f, 1f - left)
    val height = (region.height + padY * 2f).coerceIn(0.025f, 1f - top)
    return WhiteoutAnnotation(
        left = left,
        top = top,
        width = width,
        height = height
    )
}

@Composable
private fun WhiteoutAnnotationItem(
    annotation: WhiteoutAnnotation,
    sheetWidthPx: Float,
    sheetHeightPx: Float,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onGestureStart: () -> Unit,
    onChange: (WhiteoutAnnotation) -> Unit
) {
    val density = LocalDensity.current
    val latestAnnotation by rememberUpdatedState(annotation)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnGestureStart by rememberUpdatedState(onGestureStart)
    val latestOnChange by rememberUpdatedState(onChange)

    val widthDp = with(density) { (annotation.width * sheetWidthPx).toDp() }
    val heightDp = with(density) { (annotation.height * sheetHeightPx).toDp() }

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (annotation.left * sheetWidthPx).roundToInt(),
                    (annotation.top * sheetHeightPx).roundToInt()
                )
            }
            .size(width = widthDp, height = heightDp)
            .background(Color.White)
            .border(
                width = if (isSelected) 2.dp else 0.75.dp,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color(0xFF94A3B8).copy(alpha = 0.5f)
                }
            )
            .pointerInput(annotation.id) {
                detectTapGestures(onTap = { latestOnSelect() })
            }
            .pointerInput(annotation.id, sheetWidthPx, sheetHeightPx) {
                detectDragGestures(
                    onDragStart = {
                        latestOnSelect()
                        latestOnGestureStart()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val curr = latestAnnotation
                        val newLeft = (curr.left + dragAmount.x / sheetWidthPx)
                            .coerceIn(0f, (1f - curr.width).coerceAtLeast(0f))
                        val newTop = (curr.top + dragAmount.y / sheetHeightPx)
                            .coerceIn(0f, (1f - curr.height).coerceAtLeast(0f))
                        latestOnChange(curr.copy(left = newLeft, top = newTop))
                    }
                )
            }
    ) {
        if (isSelected) {
            ResizeCornerHandle(
                modifier = Modifier.align(Alignment.BottomEnd),
                onGestureStart = { latestOnGestureStart() },
                onDragDelta = { dx, dy ->
                    val curr = latestAnnotation
                    val newWidth = (curr.width + dx / sheetWidthPx)
                        .coerceIn(0.04f, (1f - curr.left).coerceAtLeast(0.04f))
                    val newHeight = (curr.height + dy / sheetHeightPx)
                        .coerceIn(0.025f, (1f - curr.top).coerceAtLeast(0.025f))
                    latestOnChange(curr.copy(width = newWidth, height = newHeight))
                }
            )
        }
    }
}

@Composable
private fun TextAnnotationItem(
    annotation: TextAnnotation,
    sheetWidthPx: Float,
    sheetHeightPx: Float,
    sheetWidthDp: Float,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDoubleTap: () -> Unit,
    onGestureStart: () -> Unit,
    onChange: (TextAnnotation) -> Unit
) {
    val latestAnnotation by rememberUpdatedState(annotation)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestOnGestureStart by rememberUpdatedState(onGestureStart)
    val latestOnChange by rememberUpdatedState(onChange)

    val scaledFontSp = (annotation.fontSizeSp * (sheetWidthDp / 360f)).coerceAtLeast(6f)

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (annotation.x * sheetWidthPx).roundToInt(),
                    (annotation.y * sheetHeightPx).roundToInt()
                )
            }
            .then(
                if (isSelected) {
                    Modifier
                        .background(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .border(
                            width = 1.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(4.dp)
                        )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .pointerInput(annotation.id) {
                detectTapGestures(
                    onTap = { latestOnSelect() },
                    onDoubleTap = { latestOnDoubleTap() }
                )
            }
            .pointerInput(annotation.id, sheetWidthPx, sheetHeightPx) {
                detectDragGestures(
                    onDragStart = {
                        latestOnSelect()
                        latestOnGestureStart()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val curr = latestAnnotation
                        val newX = (curr.x + dragAmount.x / sheetWidthPx).coerceIn(0f, 0.95f)
                        val newY = (curr.y + dragAmount.y / sheetHeightPx).coerceIn(0f, 0.95f)
                        latestOnChange(curr.copy(x = newX, y = newY))
                    }
                )
            }
    ) {
        Text(
            text = annotation.text,
            color = Color(annotation.colorArgb),
            fontSize = scaledFontSp.sp,
            lineHeight = (scaledFontSp * 1.25f).sp,
            fontWeight = if (annotation.isBold) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun SignatureAnnotationItem(
    annotation: SignatureAnnotation,
    sheetWidthPx: Float,
    sheetHeightPx: Float,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onGestureStart: () -> Unit,
    onChange: (SignatureAnnotation) -> Unit
) {
    val density = LocalDensity.current
    val latestAnnotation by rememberUpdatedState(annotation)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnGestureStart by rememberUpdatedState(onGestureStart)
    val latestOnChange by rememberUpdatedState(onChange)

    val widthDp = with(density) { (annotation.width * sheetWidthPx).toDp() }
    val heightDp = with(density) { (annotation.height * sheetHeightPx).toDp() }

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (annotation.left * sheetWidthPx).roundToInt(),
                    (annotation.top * sheetHeightPx).roundToInt()
                )
            }
            .size(width = widthDp, height = heightDp)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(4.dp)
                    )
                } else {
                    Modifier
                }
            )
            .pointerInput(annotation.id) {
                detectTapGestures(onTap = { latestOnSelect() })
            }
            .pointerInput(annotation.id, sheetWidthPx, sheetHeightPx) {
                detectDragGestures(
                    onDragStart = {
                        latestOnSelect()
                        latestOnGestureStart()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val curr = latestAnnotation
                        val newLeft = (curr.left + dragAmount.x / sheetWidthPx)
                            .coerceIn(0f, (1f - curr.width).coerceAtLeast(0f))
                        val newTop = (curr.top + dragAmount.y / sheetHeightPx)
                            .coerceIn(0f, (1f - curr.height).coerceAtLeast(0f))
                        latestOnChange(curr.copy(left = newLeft, top = newTop))
                    }
                )
            }
    ) {
        AsyncImage(
            model = annotation.signatureFile,
            contentDescription = "Placed signature",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        if (isSelected) {
            ResizeCornerHandle(
                modifier = Modifier.align(Alignment.BottomEnd),
                onGestureStart = { latestOnGestureStart() },
                onDragDelta = { dx, dy ->
                    val curr = latestAnnotation
                    val newWidth = (curr.width + dx / sheetWidthPx)
                        .coerceIn(0.08f, (1f - curr.left).coerceAtLeast(0.08f))
                    val newHeight = (curr.height + dy / sheetHeightPx)
                        .coerceIn(0.04f, (1f - curr.top).coerceAtLeast(0.04f))
                    latestOnChange(curr.copy(width = newWidth, height = newHeight))
                }
            )
        }
    }
}

@Composable
private fun ResizeCornerHandle(
    modifier: Modifier = Modifier,
    onGestureStart: () -> Unit,
    onDragDelta: (dx: Float, dy: Float) -> Unit
) {
    val latestOnGestureStart by rememberUpdatedState(onGestureStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)

    Box(
        modifier = modifier
            .size(26.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { latestOnGestureStart() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        latestOnDragDelta(dragAmount.x, dragAmount.y)
                    }
                )
            },
        contentAlignment = Alignment.BottomEnd
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(2.dp, Color.White, CircleShape)
        )
    }
}

@Composable
private fun SelectionActionBar(
    annotation: PageAnnotation,
    onEditText: (TextAnnotation) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (annotation) {
                is TextAnnotation -> {
                    FilledTonalButton(
                        onClick = { onEditText(annotation) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit Text")
                    }
                }

                is WhiteoutAnnotation -> {
                    Text(
                        text = "Whiteout · Drag corner to resize",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }

                is SignatureAnnotation -> {
                    Text(
                        text = "Signature · Drag corner to resize",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            TextButton(
                onClick = onDelete,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Delete")
            }
        }
    }
}

@Composable
private fun EditorToolButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !isLoading, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TextAnnotationDialog(
    state: TextDialogState,
    onDismiss: () -> Unit,
    onConfirm: (text: String, fontSizeSp: Float, colorArgb: Int, isBold: Boolean) -> Unit
) {
    var text by remember(state) { mutableStateOf(state.initialText) }
    var fontSizeSp by remember(state) { mutableFloatStateOf(state.initialFontSizeSp) }
    var selectedColorArgb by remember(state) { mutableIntStateOf(state.initialColorArgb) }
    var isBold by remember(state) { mutableStateOf(state.initialIsBold) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (state.editingId != null) "Edit Text" else "Add Text")
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Text") },
                    placeholder = { Text("Type text to place on page") },
                    minLines = 1,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                // Font size slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Font Size",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${fontSizeSp.roundToInt()} sp",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = fontSizeSp,
                        onValueChange = { fontSizeSp = it },
                        valueRange = 10f..36f
                    )
                }

                // Color presets & Bold toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextColorPresets.forEach { preset ->
                            val presetArgb = preset.toArgb()
                            val isSelected = selectedColorArgb == presetArgb
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(preset)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColorArgb = presetArgb },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected color",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    FilterChip(
                        selected = isBold,
                        onClick = { isBold = !isBold },
                        label = { Text("Bold") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.FormatBold,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(trimmed, fontSizeSp, selectedColorArgb, isBold)
                    }
                },
                enabled = text.isNotBlank()
            ) {
                Text(if (state.editingId != null) "Update" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
