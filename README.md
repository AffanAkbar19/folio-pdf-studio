<div align="center">

# Folio

**A local-first, flagship-grade Android PDF & document studio — zero telemetry, zero ads, full SAF compliance.**

<p>
  <img src="https://img.shields.io/badge/Android-API%2036-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android API 36" />
  <img src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.0.21" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/License-MIT-111111?style=flat-square" alt="MIT License" />
  <img src="https://img.shields.io/badge/Release-v2.3.0-0A66C2?style=flat-square" alt="Release v2.3.0" />
</p>

<p>
  <a href="https://github.com/AffanAkbar19/folio-pdf-studio/releases/latest">
    <img src="https://img.shields.io/badge/Download%20APK-v2.3.0%20Release-111111?style=for-the-badge&logo=android&logoColor=3DDC84" alt="Download Folio v2.3.0 APK" />
  </a>
</p>

<p>
  <img src="docs/folio-showcase.jpg" alt="Folio Android PDF & Document Studio Showcase" width="100%" />
</p>

</div>

---

## Key Features

* **Dual Document Modes (Viewer & Editor):** Open documents in a distraction-free full-bleed Viewer Mode with pinch-to-zoom, double-tap zoom, auto-scroll, and inline text search, or switch in one tap to a Two-Tier Editor Mode while preserving exact scroll position.
* **Annotations & PDF Editing:** Highlight, underline, strikethrough, freehand ink, sticky notes, text boxes, shapes, audio/file attachments, image insertion/replacement, watermarks, headers/footers, Bates numbering, permanent redaction, and crash-safe atomic saves with undo/redo history.
* **Forms & Digital Signatures:** Interactive form filling, saved signature/initials library, autofill profiles, and local PKCS#12 cryptographic PDF signing via BouncyCastle.
* **Page Organizer & Document Tools:** Reorder, rotate, duplicate, delete, crop, extract, split, and merge PDFs; convert Office documents (DOCX, XLSX, PPTX), HTML, Markdown, CSV, TXT, and images to PDF; compress and export to multiple formats; native Android print support.
* **Document Scanner & On-Device OCR:** Capture multi-page scans using Google ML Kit Document Scanner (with CameraX fallback), enhance contrast/perspective, and run bundled on-device ML Kit OCR to extract or embed searchable text.
* **Read Aloud (TTS):** On-device Text-to-Speech playback with sentence-by-sentence controls, adjustable speed, voice selection, and a `mediaPlayback` foreground service notification.
* **Encrypted Vault:** Hardware-backed Android Keystore + Google Tink AES-256 encryption with BiometricPrompt unlock, PIN/passcode protection, offline recovery key, and `FLAG_SECURE` screen-capture protection.

---

## Multi-Module Architecture

Folio is organized into 9 Gradle modules defined in `settings.gradle.kts`:

| Module | Responsibility |
| --- | --- |
| `:app` | Application entry point, Hilt setup, navigation graph, onboarding/splash, Home & Tools workspace, and Vault UI. |
| `:core:designsystem` | Theme tokens (Light, Dark, AMOLED), typography, motion/spring specs, haptics, and shared Compose components. |
| `:core:data` | Room database, DAOs, DataStore preferences, SAF/document repository, draft recovery, and Tink AES-256 Vault crypto. |
| `:core:pdf-engine` | Atomic crash-safe PDF writer, tile renderer, text/search, annotations/editing, forms/PKCS#12 signing, OCR, compression, diffing, Office rendering, and print adapter. |
| `:feature:reader` | Dual-mode document reader screen, ReaderViewModel, edit history, dialogs/sheets, and `ReadAloudService` TTS foreground service. |
| `:feature:editor` | Two-tier editor toolbars, interactive page annotation overlay, and review/editing sheets. |
| `:feature:organizer` | Visual page grid organizer (reorder, rotate, crop, extract, delete) and multi-document PDF merger. |
| `:feature:scanner` | Document scanner studio (ML Kit Scanner + CameraX), image enhancement, and create-from-scratch workflows. |
| `:feature:ai` | Extensible document AI assistant module and provider abstractions. |

---

## Tech Stack

* **Language & UI:** Kotlin 2.0.21, Jetpack Compose (Material 3, Compose BOM `2024.10.01`), Coroutines & Flow
* **Platform Targets:** `minSdk = 26` (Android 8.0), `compileSdk = 36` / `targetSdk = 36` (Android 16), 16 KB ELF page-aligned 64-bit native libraries
* **DI & Persistence:** Dagger Hilt 2.52 (KSP), Room 2.6.1, Jetpack DataStore Preferences
* **PDF, Crypto & Security:** PDFBox-Android, BouncyCastle (`bcprov` / `bcpkix`), Google Tink Android, AndroidX Biometric
* **Scanning, OCR & Media:** Google ML Kit Document Scanner & Text Recognition, CameraX 1.4, Coil, AndroidX Media

---

## Download APK

Download the latest signed release APK directly from GitHub Releases:

* **Latest Release:** https://github.com/AffanAkbar19/folio-pdf-studio/releases/latest
* **v2.3.0 Release APK SHA-256:**
  ```text
  2E4AC006A350B592896900CA9AE5BFAE19500E1B467ACBE0753DA8B5375B1252
  ```

You can verify your download on macOS/Linux with `shasum -a 256 app-release.apk` or on Windows PowerShell with `Get-FileHash app-release.apk -Algorithm SHA256`.

---

## Build from Source

### Prerequisites
* **JDK 17**
* **Android SDK Platform 36** and **Build-Tools 36.0.0** (Android Studio or `sdkmanager`)

### Debug Build (No Keystore Required)
Debug builds compile cleanly out of the box without needing `keystore.properties` or any signing keystore:

```bash
git clone https://github.com/AffanAkbar19/folio-pdf-studio.git
cd folio-pdf-studio
./gradlew :app:assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
```

### Signed Release Build (Optional)
Release signing is automatically enabled only when `keystore/keystore.properties` and the referenced `.jks` file exist locally (both are ignored by `.gitignore`):

```properties
storeFile=keystore/folio-release.jks
storePassword=your-store-password
keyAlias=folio-release
keyPassword=your-key-password
```

Then run:

```bash
./gradlew :app:assembleRelease :app:bundleRelease
```

---

## Privacy & License

* **Privacy Policy:** See [PRIVACY_POLICY.md](PRIVACY_POLICY.md)
* **License:** Released under the [MIT License](LICENSE) — Copyright (c) 2026 Affan Akbar
