---
name: phonescanner-ui-design-system
description: >-
  UI, theming, Compose component, and launcher icon guidelines for PhoneScanner.
  Use when updating screens, dialogs, A4 previews, typography, colors, or app icons.
---

# PhoneScanner UI & Design System

## Theme & Branding (`ui/theme/Theme.kt`)

- `PhoneScannerTheme` uses `dynamicColor = false` by default to preserve the branded cobalt-blue and slate palette:
  - **Light**: Primary `#1D4ED8`, Sky accent `#0284C7`, Background `#F1F5F9`, Card Surface `#FFFFFF`.
  - **Dark**: Primary `#60A5FA`, Sky accent `#38BDF8`, Background `#0B1120`, Card Surface `#1E293B`.
- Use `PhoneScannerTypography` and `MaterialTheme.colorScheme` tokens rather than hardcoded colors in screens.

## Shared Components (`ui/Components.kt`)

- `A4OrientationSelector`: Segmented pill control with animated active state (`animateColorAsState`) for switching between `A4 Portrait` and `A4 Landscape`.
- `A4SheetPreview`: Renders a `ScannedPage` inside an `aspectRatio(orientation.aspectRatio)` white A4 sheet using Coil's `RotateTransformation(page.rotationDegrees)` so rotated pages are fitted accurately.
- `openPdfDocument` & `sharePdfDocument`: Standard `Intent.ACTION_VIEW` / `Intent.ACTION_SEND` helpers with `FLAG_GRANT_READ_URI_PERMISSION`.

## Screen Conventions (`HomeScreen.kt`, `ScanSessionScreen.kt`)

- Use `Icons.AutoMirrored.Filled.*` (e.g., `OpenInNew`, `RotateRight`, `ArrowBack`, `KeyboardArrowLeft`, `KeyboardArrowRight`) to avoid deprecation warnings and support RTL.
- Keep `HomeScreen` focused on the hero scan CTA, A4 orientation preference, unsaved session resume banner, and recent PDFs list.
- Keep `ScanSessionScreen` focused on the A4 page grid, per-page rotate/reorder/remove controls, full-screen A4 preview dialog, and **Scan More** / **Create A4 PDF** bottom bar.

## Adaptive App Icon

- Launcher icon resources live in:
  - `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`
  - `app/src/main/res/drawable/ic_launcher_background.xml`
  - `app/src/main/res/drawable/ic_launcher_foreground.xml`
  - `app/src/main/res/drawable/ic_launcher_monochrome.xml`
- Keep vector drawables within the 108dp viewport safe zone (inner 66dp) so launcher masks (circle, squircle, rounded square) never clip the document or viewfinder corners.
