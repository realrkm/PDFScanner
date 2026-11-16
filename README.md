# PDFScanner

A modern Android document scanner built with **Kotlin**, **Jetpack Compose**, and **Google ML Kit Document Scanner**. Capture documents with the camera, arrange and orient pages in **A4 Portrait or Landscape**, and export print-quality **300 DPI A4 PDFs**.

## Features

- **Camera Document Scanning**: Uses Google ML Kit Document Scanner (`SCANNER_MODE_FULL`) for automatic edge detection, perspective correction, and clean single-page capture.
- **Multi-Page Document Sessions**: Append additional scanned pages anytime with **Scan More**, reorder pages, rotate individual pages in 90° increments, remove unwanted pages, or tap any page for a full-screen A4 preview.
- **A4 Portrait & Landscape Preference**: Toggle between **A4 Portrait** (`210 × 297 mm`, `2480 × 3508 px` at 300 DPI) and **A4 Landscape** (`297 × 210 mm`, `3508 × 2480 px` at 300 DPI). Your preference is persisted with Jetpack DataStore.
- **300 DPI A4 PDF Export**: Generates ISO 216 A4 PDFs (`595 × 842` / `842 × 595` PostScript points) with 300 DPI embedded rendering, saved to `Documents/PDFScanner` via `MediaStore` (API 29+) or `FileProvider` (API 26–28).
- **Recent PDFs**: View previously created A4 PDFs on the home screen with one-tap **Open** and **Share** actions.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material 3
- **Scanning**: Google ML Kit Document Scanner (`play-services-mlkit-document-scanner`)
- **State & Persistence**: `ViewModel`, `StateFlow`, Jetpack DataStore Preferences
- **Image Loading**: Coil (`coil-compose`)
- **PDF Generation**: Android `android.graphics.pdf.PdfDocument`
- **Minimum / Target SDK**: `minSdk = 26` (Android 8.0), `compileSdk = 35`, `targetSdk = 35`

## Project Structure

```text
app/src/main/java/com/phonescanner/app/
├── MainActivity.kt                  # ML Kit Document Scanner launcher & navigation
├── data/
│   └── UserPreferencesRepository.kt # DataStore persistence for A4 orientation
├── model/
│   ├── A4Orientation.kt             # A4 dimensions (aspect ratio, PDF points, 300 DPI)
│   ├── PageSessionManager.kt        # Pure page append, remove, rotate, and reorder logic
│   └── ScannedPage.kt               # ScannedPage & SavedPdfDocument models
├── pdf/
│   ├── A4LayoutMath.kt              # Centered aspect-fit geometry for rotated images
│   └── A4PdfGenerator.kt            # 300 DPI A4 PdfDocument rendering & MediaStore storage
└── ui/
    ├── Components.kt                # A4OrientationSelector, A4SheetPreview, Open/Share intents
    ├── HomeScreen.kt                # Branded home screen, A4 format toggle, Recent A4 PDFs
    ├── ScanSessionScreen.kt         # Multi-page A4 grid, preview/save/export dialogs
    ├── ScanViewModel.kt             # Session & PDF state management
    └── theme/Theme.kt               # Material 3 cobalt/slate theme & typography
```

## Getting Started

### Prerequisites

- **JDK 17** (configured via `org.gradle.java.home` in `gradle.properties`)
- **Android SDK** with Platform 35 and Build Tools 35.0.0
- Create `local.properties` in the project root pointing to your Android SDK:

```properties
sdk.dir=C\:\\Users\\<USER>\\AppData\\Local\\Android\\Sdk
```

### Build & Unit Tests

Run unit tests and build the debug APK:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

### Release Build (Signed + R8 Minified)

To build a signed release APK, create `keystore.properties` (excluded from git) in the project root:

```properties
storeFile=release.keystore
storePassword=<your-store-password>
keyAlias=<your-key-alias>
keyPassword=<your-key-password>
```

Then run:

```powershell
.\gradlew.bat testReleaseUnitTest assembleRelease
```

### Install on an Attached Android Device

```powershell
adb install -r app\build\outputs\apk\release\app-release.apk
adb shell am start -n com.phonescanner.app/.MainActivity
```
