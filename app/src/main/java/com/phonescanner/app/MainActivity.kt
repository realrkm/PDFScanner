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
            .setPageLimit(20)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()

        val scannerClient = GmsDocumentScanning.getClient(scannerOptions)

        setContent {
            PhoneScannerTheme {
                val orientation by viewModel.orientation.collectAsState()
                val pages by viewModel.pages.collectAsState()
                val recentPdfs by viewModel.recentPdfs.collectAsState()
                val isGeneratingPdf by viewModel.isGeneratingPdf.collectAsState()
                val lastExportedPdf by viewModel.lastExportedPdf.collectAsState()
                val errorMessage by viewModel.errorMessage.collectAsState()

                var inSessionScreen by remember { mutableStateOf(false) }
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

                if (inSessionScreen) {
                    ScanSessionScreen(
                        pages = pages,
                        orientation = orientation,
                        isGeneratingPdf = isGeneratingPdf,
                        lastExportedPdf = lastExportedPdf,
                        onBack = { inSessionScreen = false },
                        onOrientationChange = viewModel::setOrientation,
                        onScanMore = ::launchDocumentScanner,
                        onRemovePage = viewModel::removePage,
                        onRotatePage = viewModel::rotatePage90,
                        onMovePage = viewModel::movePage,
                        onGeneratePdf = viewModel::generatePdf,
                        onDismissExportedPdf = viewModel::dismissExportedPdf
                    )
                } else {
                    HomeScreen(
                        orientation = orientation,
                        activePageCount = pages.size,
                        recentPdfs = recentPdfs,
                        onOrientationChange = viewModel::setOrientation,
                        onStartScan = ::launchDocumentScanner,
                        onResumeSession = { inSessionScreen = true }
                    )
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
