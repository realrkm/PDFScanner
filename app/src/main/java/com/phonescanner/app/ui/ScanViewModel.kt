package com.phonescanner.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.phonescanner.app.data.SignatureRepository
import com.phonescanner.app.data.UserPreferencesRepository
import com.phonescanner.app.model.A4Orientation
import com.phonescanner.app.model.DetectedTextRegion
import com.phonescanner.app.model.EditingSource
import com.phonescanner.app.model.PageAnnotation
import com.phonescanner.app.model.PageSessionManager
import com.phonescanner.app.model.PdfSourceType
import com.phonescanner.app.model.SavedPdfDocument
import com.phonescanner.app.model.SavedSignature
import com.phonescanner.app.model.ScannedPage
import com.phonescanner.app.pdf.A4PdfGenerator
import com.phonescanner.app.pdf.PageTextRecognizer
import com.phonescanner.app.pdf.PdfPageImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ScanViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = UserPreferencesRepository(application.applicationContext)
    private val signatureRepo = SignatureRepository(application.applicationContext)

    val orientation: StateFlow<A4Orientation> = prefsRepo.a4Orientation
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = A4Orientation.PORTRAIT
        )

    private val _pages = MutableStateFlow<List<ScannedPage>>(emptyList())
    val pages: StateFlow<List<ScannedPage>> = _pages.asStateFlow()

    private val _editingSource = MutableStateFlow(EditingSource())
    val editingSource: StateFlow<EditingSource> = _editingSource.asStateFlow()

    private val _recentPdfs = MutableStateFlow<List<SavedPdfDocument>>(emptyList())
    val recentPdfs: StateFlow<List<SavedPdfDocument>> = _recentPdfs.asStateFlow()

    private val _savedSignatures = MutableStateFlow<List<SavedSignature>>(emptyList())
    val savedSignatures: StateFlow<List<SavedSignature>> = _savedSignatures.asStateFlow()

    private val _detectedTextByPage = MutableStateFlow<Map<String, List<DetectedTextRegion>>>(emptyMap())
    val detectedTextByPage: StateFlow<Map<String, List<DetectedTextRegion>>> = _detectedTextByPage.asStateFlow()

    private val _isDetectingText = MutableStateFlow(false)
    val isDetectingText: StateFlow<Boolean> = _isDetectingText.asStateFlow()

    private val _isImportingPdf = MutableStateFlow(false)
    val isImportingPdf: StateFlow<Boolean> = _isImportingPdf.asStateFlow()

    private val _isGeneratingPdf = MutableStateFlow(false)
    val isGeneratingPdf: StateFlow<Boolean> = _isGeneratingPdf.asStateFlow()

    private val _lastExportedPdf = MutableStateFlow<SavedPdfDocument?>(null)
    val lastExportedPdf: StateFlow<SavedPdfDocument?> = _lastExportedPdf.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        refreshRecentPdfs()
        refreshSavedSignatures()
    }

    fun setOrientation(newOrientation: A4Orientation) {
        viewModelScope.launch {
            prefsRepo.setA4Orientation(newOrientation)
            // Orientation changes shift normalized sheet coordinates for OCR boxes
            _detectedTextByPage.value = emptyMap()
        }
    }

    fun appendScannedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            try {
                val copiedPages = withContext(Dispatchers.IO) {
                    val scansDir = File(context.cacheDir, "scans").apply { mkdirs() }
                    uris.mapNotNull { uri ->
                        val id = UUID.randomUUID().toString()
                        val targetFile = File(scansDir, "page_$id.jpg")
                        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(targetFile).use { output ->
                                input.copyTo(output)
                            }
                            true
                        } ?: false
                        if (copied) ScannedPage(id = id, imageFile = targetFile) else null
                    }
                }
                if (copiedPages.isNotEmpty()) {
                    if (_pages.value.isEmpty()) {
                        _editingSource.value = EditingSource(type = PdfSourceType.NEW_SCAN)
                    }
                    _pages.value = PageSessionManager.appendPages(_pages.value, copiedPages)
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to import scanned pages: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun openExistingPdf(
        uri: Uri,
        displayName: String?,
        isAppOwned: Boolean,
        onLoaded: () -> Unit
    ) {
        if (_isImportingPdf.value) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isImportingPdf.value = true
            try {
                val resolvedName = displayName ?: withContext(Dispatchers.IO) {
                    PdfPageImporter.resolveDisplayName(context, uri)
                }
                val imported = PdfPageImporter.importPdfPages(context, uri)
                if (imported.pages.isEmpty()) {
                    _errorMessage.value = "The selected PDF has no readable pages."
                    return@launch
                }
                val oldPages = _pages.value
                _pages.value = imported.pages
                _detectedTextByPage.value = emptyMap()
                _editingSource.value = EditingSource(
                    type = if (isAppOwned) PdfSourceType.APP_PDF else PdfSourceType.IMPORTED_PDF,
                    displayName = resolvedName,
                    originalUri = uri
                )
                prefsRepo.setA4Orientation(imported.detectedOrientation)
                viewModelScope.launch(Dispatchers.IO) {
                    oldPages.forEach { it.imageFile.delete() }
                }
                onLoaded()
            } catch (e: Exception) {
                _errorMessage.value = "Failed to open PDF: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isImportingPdf.value = false
            }
        }
    }

    fun removePage(pageId: String) {
        val removed = _pages.value.firstOrNull { it.id == pageId }
        _pages.value = PageSessionManager.removePage(_pages.value, pageId)
        _detectedTextByPage.value = _detectedTextByPage.value - pageId
        removed?.let { page ->
            viewModelScope.launch(Dispatchers.IO) {
                page.imageFile.delete()
            }
        }
    }

    fun rotatePage90(pageId: String) {
        _pages.value = PageSessionManager.rotatePage90(_pages.value, pageId)
        _detectedTextByPage.value = _detectedTextByPage.value - pageId
    }

    fun movePage(pageId: String, delta: Int) {
        _pages.value = PageSessionManager.movePage(_pages.value, pageId, delta)
    }

    fun updatePageAnnotations(pageId: String, annotations: List<PageAnnotation>) {
        _pages.value = PageSessionManager.updatePageAnnotations(_pages.value, pageId, annotations)
    }

    fun detectTextForPage(pageId: String) {
        val page = _pages.value.firstOrNull { it.id == pageId } ?: return
        if (_isDetectingText.value) return
        val currentOrientation = orientation.value
        viewModelScope.launch {
            _isDetectingText.value = true
            try {
                val regions = PageTextRecognizer.detectTextRegions(page, currentOrientation)
                _detectedTextByPage.value = _detectedTextByPage.value + (pageId to regions)
                if (regions.isEmpty()) {
                    _errorMessage.value = "No selectable text was detected on this page. You can still use the manual Whiteout tool."
                }
            } catch (e: Exception) {
                _errorMessage.value = "Text recognition failed: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isDetectingText.value = false
            }
        }
    }

    fun createSignature(bitmap: Bitmap, saveForReuse: Boolean, onCreated: (File) -> Unit) {
        viewModelScope.launch {
            try {
                val file = signatureRepo.saveSignature(bitmap, persistForReuse = saveForReuse)
                if (saveForReuse) {
                    refreshSavedSignatures()
                }
                onCreated(file)
            } catch (e: Exception) {
                _errorMessage.value = "Failed to save signature: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun deleteSavedSignature(signatureId: String) {
        viewModelScope.launch {
            try {
                signatureRepo.deleteSavedSignature(signatureId)
                refreshSavedSignatures()
            } catch (e: Exception) {
                _errorMessage.value = "Failed to delete signature: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun clearSession() {
        val toDelete = _pages.value
        _pages.value = emptyList()
        _detectedTextByPage.value = emptyMap()
        _editingSource.value = EditingSource(type = PdfSourceType.NEW_SCAN)
        viewModelScope.launch(Dispatchers.IO) {
            toDelete.forEach { it.imageFile.delete() }
        }
    }

    fun generatePdf(fileName: String, overwriteOriginal: Boolean = false) {
        val currentPages = _pages.value
        if (currentPages.isEmpty() || _isGeneratingPdf.value) return
        val context = getApplication<Application>()
        val selectedOrientation = orientation.value
        val source = _editingSource.value

        viewModelScope.launch {
            _isGeneratingPdf.value = true
            try {
                val saved = if (
                    overwriteOriginal &&
                    source.type == PdfSourceType.APP_PDF &&
                    source.originalUri != null
                ) {
                    A4PdfGenerator.overwriteExistingPdf(
                        context = context,
                        pages = currentPages,
                        orientation = selectedOrientation,
                        existingUri = source.originalUri,
                        displayName = source.displayName ?: fileName
                    )
                } else {
                    A4PdfGenerator.generateAndSavePdf(
                        context = context,
                        pages = currentPages,
                        orientation = selectedOrientation,
                        rawFileName = fileName
                    )
                }
                _lastExportedPdf.value = saved
                refreshRecentPdfs()
            } catch (e: Exception) {
                _errorMessage.value = "Failed to save PDF: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isGeneratingPdf.value = false
            }
        }
    }

    fun dismissExportedPdf() {
        _lastExportedPdf.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun refreshRecentPdfs() {
        val context = getApplication<Application>()
        viewModelScope.launch {
            try {
                _recentPdfs.value = A4PdfGenerator.loadRecentPdfs(context)
            } catch (_: Exception) {
                // Ignore query errors on restricted devices
            }
        }
    }

    private fun refreshSavedSignatures() {
        viewModelScope.launch {
            try {
                _savedSignatures.value = signatureRepo.listSavedSignatures()
            } catch (_: Exception) {
                // Ignore storage errors
            }
        }
    }
}
