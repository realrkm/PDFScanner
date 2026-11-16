---
name: phonescanner-a4-pdf-pipeline
description: >-
  Architecture and conventions for PhoneScanner's document capture, multi-page
  session management, A4 Portrait/Landscape layout math, and 300 DPI PDF export.
  Use when adding scanner features, filters, page operations, or modifying PDF output.
---

# PhoneScanner A4 & PDF Pipeline

## Key Modules

1. **Document Capture (`MainActivity.kt`)**:
   - Uses `GmsDocumentScanning` (`play-services-mlkit-document-scanner`) in `SCANNER_MODE_FULL` with `RESULT_FORMAT_JPEG`.
   - **Important**: Keep `.setPageLimit(1)` so ML Kit does **not** display its internal `+` add-page button above **Next**. Multi-page appending is handled by our own **Scan More** flow in `ScanSessionScreen`.
2. **Page Session State (`PageSessionManager.kt`, `ScanViewModel.kt`)**:
   - `PageSessionManager` holds pure, JVM-testable list operations: `appendPages`, `removePage`, `rotatePage90`, and `movePage`.
   - `ScanViewModel.appendScannedUris` copies ML Kit result URIs into `cacheDir/scans/` so pages persist independently of temporary scanner URIs.
   - Keep pure list logic in `PageSessionManager` and add unit tests in `app/src/test/java/com/phonescanner/app/model/PageSessionManagerTest.kt`.
3. **A4 Orientation & Layout Math (`A4Orientation.kt`, `A4LayoutMath.kt`, `UserPreferencesRepository.kt`)**:
   - `A4Orientation` (`PORTRAIT` / `LANDSCAPE`) defines:
     - UI aspect ratio: `210f / 297f` (Portrait) and `297f / 210f` (Landscape)
     - PDF PostScript points: `595 × 842` / `842 × 595` (exact ISO 216 A4 physical size)
     - 300 DPI pixel target: `2480 × 3508` / `3508 × 2480`
   - User preference is persisted via Jetpack DataStore in `UserPreferencesRepository`.
   - Keep geometry calculations in `A4LayoutMath` and cover changes in `A4LayoutMathTest.kt`.
4. **300 DPI PDF Generation & Storage (`A4PdfGenerator.kt`)**:
   - Decodes JPEGs with `inSampleSize` targeting `dpi300Width` × `dpi300Height` to avoid OOM on multi-page documents, and recycles each bitmap immediately after drawing.
   - Scales the PDF canvas from 300 DPI coordinates into exact `595 × 842` / `842 × 595` point coordinates so PDF viewers see true A4 paper dimensions at 300 DPI sharpness.
   - Saves to `Documents/PhoneScanner` via `MediaStore` on API 29+ (`Build.VERSION_CODES.Q`), and falls back to `filesDir/pdfs` via `FileProvider` on API 26–28.
