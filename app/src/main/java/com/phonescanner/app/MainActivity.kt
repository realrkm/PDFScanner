package com.phonescanner.app

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.phonescanner.app.ui.HomeScreen
import com.phonescanner.app.ui.PageEditorScreen
import com.phonescanner.app.ui.ScanSessionScreen
import com.phonescanner.app.ui.ScanViewModel
import com.phonescanner.app.ui.theme.PhoneScannerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ScanViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val scannerOptions = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()

        val scannerClient = GmsDocumentScanning.getClient(scannerOptions)

        setContent {
            PhoneScannerTheme {
                val orientation by viewModel.orientation.collectAsState()
                val pages by viewModel.pages.collectAsState()
                val editingSource by viewModel.editingSource.collectAsState()
                val recentPdfs by viewModel.recentPdfs.collectAsState()
                val savedSignatures by viewModel.savedSignatures.collectAsState()
                val detectedTextByPage by viewModel.detectedTextByPage.collectAsState()
                val isDetectingText by viewModel.isDetectingText.collectAsState()
                val isImportingPdf by viewModel.isImportingPdf.collectAsState()
                val isGeneratingPdf by viewModel.isGeneratingPdf.collectAsState()
                val lastExportedPdf by viewModel.lastExportedPdf.collectAsState()
                val errorMessage by viewModel.errorMessage.collectAsState()

                var inSessionScreen by remember { mutableStateOf(false) }
                var editingPageId by remember { mutableStateOf<String?>(null) }
                var localScannerError by remember { mutableStateOf<String?>(null) }

                val scannerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
                        val uris = scanResult?.pages?.mapNotNull { it.imageUri }.orEmpty()
                        if (uris.isNotEmpty()) {
                            viewModel.appendScannedUris(uris)
                            inSessionScreen = true
                        }
                    }
                }

                val pdfPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.openExistingPdf(
                            uri = uri,
                            displayName = null,
                            isAppOwned = false,
                            onLoaded = { inSessionScreen = true }
                        )
                    }
                }

                fun launchDocumentScanner() {
                    scannerClient.getStartScanIntent(this@MainActivity)
                        .addOnSuccessListener { intentSender ->
                            scannerLauncher.launch(
                                IntentSenderRequest.Builder(intentSender).build()
                            )
                        }
                        .addOnFailureListener { e ->
                            localScannerError = "Unable to start document scanner: ${e.localizedMessage ?: "Google Play Services required"}"
                        }
                }

                val editingPage = editingPageId?.let { id -> pages.firstOrNull { it.id == id } }
                val editingPageIndex = editingPage?.let { p -> pages.indexOfFirst { it.id == p.id } } ?: -1

                when {
                    editingPage != null -> {
                        PageEditorScreen(
                            page = editingPage,
                            pageNumber = editingPageIndex + 1,
                            orientation = orientation,
                            savedSignatures = savedSignatures,
                            detectedTextRegions = detectedTextByPage[editingPage.id].orEmpty(),
                            isDetectingText = isDetectingText,
                            onBack = { editingPageId = null },
                            onApplyAnnotations = { updated ->
                                viewModel.updatePageAnnotations(editingPage.id, updated)
                                editingPageId = null
                            },
                            onDetectText = { viewModel.detectTextForPage(editingPage.id) },
                            onCreateSignature = { bitmap, saveForReuse, onCreated ->
                                viewModel.createSignature(bitmap, saveForReuse, onCreated)
                            },
                            onDeleteSavedSignature = viewModel::deleteSavedSignature
                        )
                    }

                    inSessionScreen -> {
                        ScanSessionScreen(
                            pages = pages,
                            orientation = orientation,
                            editingSource = editingSource,
                            isGeneratingPdf = isGeneratingPdf,
                            lastExportedPdf = lastExportedPdf,
                            onBack = { inSessionScreen = false },
                            onOrientationChange = viewModel::setOrientation,
                            onScanMore = ::launchDocumentScanner,
                            onEditPage = { pageId -> editingPageId = pageId },
                            onRemovePage = viewModel::removePage,
                            onRotatePage = viewModel::rotatePage90,
                            onMovePage = viewModel::movePage,
                            onGeneratePdf = { fileName, overwriteOriginal ->
                                viewModel.generatePdf(fileName, overwriteOriginal)
                            },
                            onDismissExportedPdf = viewModel::dismissExportedPdf
                        )
                    }

                    else -> {
                        HomeScreen(
                            orientation = orientation,
                            activePageCount = pages.size,
                            recentPdfs = recentPdfs,
                            isImportingPdf = isImportingPdf,
                            onOrientationChange = viewModel::setOrientation,
                            onStartScan = ::launchDocumentScanner,
                            onImportPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                            onEditRecentPdf = { pdf ->
                                viewModel.openExistingPdf(
                                    uri = pdf.uri,
                                    displayName = pdf.displayName,
                                    isAppOwned = true,
                                    onLoaded = { inSessionScreen = true }
                                )
                            },
                            onResumeSession = { inSessionScreen = true }
                        )
                    }
                }

                val activeError = errorMessage ?: localScannerError
                if (activeError != null) {
                    AlertDialog(
                        onDismissRequest = {
                            viewModel.clearError()
                            localScannerError = null
                        },
                        title = { Text("Scanner Notice") },
                        text = { Text(activeError) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    viewModel.clearError()
                                    localScannerError = null
                                }
                            ) {
                                Text("OK")
                            }
                        }
                    )
                }
            }
        }
    }
}
