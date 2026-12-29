# SimplePDFViewer

A fast, fluid, and distraction-free PDF viewer for Android built with **Kotlin**, **Jetpack Compose**, **Material 3 Expressive**, and **Jetpack `androidx.pdf`**.

## Philosophy

Most PDF apps are weighed down by editors, cloud upsells, and cluttered toolbars. **SimplePDFViewer** focuses on doing one job exceptionally well: opening and reading PDFs smoothly with a modern, expressive Android UI. Editing, annotations, and other extras are intentionally deferred until the core reading experience is rock-solid.

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="23%" alt="Home tab" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="23%" alt="Recent tab" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="23%" alt="On This Device tab" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="23%" alt="PDF Reader" />
</p>

## Features

### Navigation (3 Bottom Tabs)
- **Home** — Quick access to continue reading your last document, open any PDF via the system file picker (SAF), and jump into recent highlights.
- **Recent** — Chronological history of PDFs you've opened, remembering your last viewed page for instant resume.
- **On This Device** — Automatically lists PDF files stored on your device, sorted by **newest created/modified first**, with quick search and pull-to-refresh.

### PDF Reader
- **Native `androidx.pdf` Rendering** — Smooth, sandboxed, hardware-accelerated PDF rendering via Jetpack's official `androidx.pdf` library.
- **In-PDF Text Search** — Tap the search icon to transform the top bar into a full-width search bar with live match highlighting and next/previous navigation.
- **Night Mode** — Hue-preserving soft dark charcoal reading mode (`#181818` pages, `#E8E8E8` text) that keeps highlights and diagrams natural.
- **Zoom In & Out** — Fluid pinch-to-zoom, double-tap zoom, and dedicated zoom controls in a floating toolbar.
- **Smart Landscape Mode** — Seamless system rotation, single-tap Smart Flip, and quick double-tap to lock the current orientation.
- **Go to Page** — Fast page indicator pill that opens a clean Go-to-Page dialog to jump directly to any page number.
- **Open From Anywhere** — Registers as an `application/pdf` handler (`ACTION_VIEW`) so you can open PDFs directly from file managers, downloads, and messaging apps.

### Non-Goals
- PDF editing, form filling, signing, or commenting/annotations
- Cloud storage integrations or user accounts
- Document conversion or OCR

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin |
| UI Framework | Jetpack Compose |
| Design System | Material 3 Expressive (`androidx.compose.material3:material3:1.5.0+`, `MaterialExpressiveTheme`, `MotionScheme.expressive()`) |
| PDF Engine | Jetpack PDF (`androidx.pdf:pdf-compose`, `androidx.pdf:pdf-viewer`, `androidx.pdf:pdf-document-service`) |
| Navigation | Navigation Compose (3-tab bottom bar + full-screen Reader route) |
| Local Persistence | Room (recent files history & last-read page) |
| Device Discovery | Android `MediaStore` + Storage Access Framework (SAF) |
| Architecture | MVVM + Unidirectional Data Flow (StateFlow) |

## Design Direction (Material 3 Expressive)

- **Dynamic Color & Expressive Theming** — Uses `MaterialExpressiveTheme` with `MotionScheme.expressive()` spring physics and Material You dynamic color palettes (with a warm fallback palette on Android < 12).
- **Floating Reader Controls** — Minimalist floating toolbar for zoom, go-to-page, and orientation lock that smoothly fades away on tap for full-bleed reading.
- **Expressive Feedback** — Uses M3 Expressive loading indicators, shape-morphing controls, and smooth shared-axis transitions between tabs and the reader.

## Project Structure

```text
app/src/main/java/com/kerneltweakers/simplepdfviewer/
├── MainActivity.kt
├── SimplePdfApplication.kt
├── ui/
│   ├── MainViewModel.kt
│   ├── theme/          # MaterialExpressiveTheme, Color, Type, Motion
│   ├── navigation/     # Bottom tabs (Home, Recent, On This Device) & Reader route
│   ├── home/           # HomeScreen, Continue Reading card, File Picker CTA
│   ├── recent/         # RecentScreen & clear/remove actions
│   ├── device/         # DevicePdfsScreen, MediaStore/SAF loader & permissions
│   ├── reader/         # PdfReaderScreen (androidx.pdf), Zoom, Landscape, GoToPageDialog
│   └── components/     # Shared PDF list item, empty states, M3 Expressive loading
├── data/
│   ├── local/          # Room database, RecentPdfEntity, RecentPdfDao
│   ├── repository/     # PdfRepository (MediaStore + Room + SAF tree/file persistence)
│   └── model/          # PdfDocumentItem
└── util/               # File formatting, relative dates, newest-first sorting
```

## Requirements

- **Minimum SDK:** Android 9.0 (API 28)
- **Target SDK:** API 36 / **Compile SDK:** API 37 (required by `androidx.pdf:1.0.0-beta01` and `material3:1.5.0`)
- **Java / Kotlin Toolchain:** Java 11 bytecode target (required by `androidx.pdf`), JDK 17+ to build

## Build & Run

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew assembleDebug testDebugUnitTest
```


## License

This project is licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [LICENSE](LICENSE) for details.
