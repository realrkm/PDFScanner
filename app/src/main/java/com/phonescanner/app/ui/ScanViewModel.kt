package com.phonescanner.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.phonescanner.app.data.UserPreferencesRepository
import com.phonescanner.app.model.A4Orientation
import com.phonescanner.app.model.PageSessionManager
import com.phonescanner.app.model.SavedPdfDocument
import com.phonescanner.app.model.ScannedPage
import com.phonescanner.app.pdf.A4PdfGenerator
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

    val orientation: StateFlow<A4Orientation> = prefsRepo.a4Orientation
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = A4Orientation.PORTRAIT
        )

    private val _pages = MutableStateFlow<List<ScannedPage>>(emptyList())
    val pages: StateFlow<List<ScannedPage>> = _pages.asStateFlow()

    private val _recentPdfs = MutableStateFlow<List<SavedPdfDocument>>(emptyList())
    val recentPdfs: StateFlow<List<SavedPdfDocument>> = _recentPdfs.asStateFlow()

    private val _isGeneratingPdf = MutableStateFlow(false)
    val isGeneratingPdf: StateFlow<Boolean> = _isGeneratingPdf.asStateFlow()

    private val _lastExportedPdf = MutableStateFlow<SavedPdfDocument?>(null)
    val lastExportedPdf: StateFlow<SavedPdfDocument?> = _lastExportedPdf.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        refreshRecentPdfs()
    }

    fun setOrientation(newOrientation: A4Orientation) {
        viewModelScope.launch {
            prefsRepo.setA4Orientation(newOrientation)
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
                    _pages.value = PageSessionManager.appendPages(_pages.value, copiedPages)
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to import scanned pages: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun removePage(pageId: String) {
        val removed = _pages.value.firstOrNull { it.id == pageId }
        _pages.value = PageSessionManager.removePage(_pages.value, pageId)
        removed?.let { page ->
            viewModelScope.launch(Dispatchers.IO) {
                page.imageFile.delete()
            }
        }
    }

    fun rotatePage90(pageId: String) {
        _pages.value = PageSessionManager.rotatePage90(_pages.value, pageId)
    }

    fun movePage(pageId: String, delta: Int) {
        _pages.value = PageSessionManager.movePage(_pages.value, pageId, delta)
    }

    fun clearSession() {
        val toDelete = _pages.value
        _pages.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) {
            toDelete.forEach { it.imageFile.delete() }
        }
    }

    fun generatePdf(fileName: String) {
        val currentPages = _pages.value
        if (currentPages.isEmpty() || _isGeneratingPdf.value) return
        val context = getApplication<Application>()
        val selectedOrientation = orientation.value

        viewModelScope.launch {
            _isGeneratingPdf.value = true
            try {
                val saved = A4PdfGenerator.generateAndSavePdf(
                    context = context,
                    pages = currentPages,
                    orientation = selectedOrientation,
                    rawFileName = fileName
                )
                _lastExportedPdf.value = saved
                refreshRecentPdfs()
            } catch (e: Exception) {
                _errorMessage.value = "Failed to create PDF: ${e.localizedMessage ?: "Unknown error"}"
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
}
