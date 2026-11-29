# Privacy Policy — Folio

**Effective Date:** November 29, 2026  
**Application:** Folio (`com.foliopdf.studio`)  
**Developer:** Affan Akbar  

Folio is built as a local-first Android document studio. Your privacy is foundational to how the app operates: **Folio processes all documents locally on your device and does not collect, transmit, store on external servers, or sell any personal data.**

---

## 1. Data Collection & Storage

* **Zero Data Collection:** Folio does not require an account, does not collect personally identifiable information, and does not transmit your documents, annotations, signatures, or metadata to any developer-operated server.
* **Local-Only Storage:** Imported documents, annotations, signatures, bookmarks, recovery drafts, and app preferences are stored exclusively in app-private storage on your device.
* **Encrypted Vault:** Documents protected in the Folio Vault are encrypted locally using Android Keystore–backed AES-256 encryption (Google Tink). Cloud backup and device-to-device transfer rules explicitly exclude Vault files, Tink keysets, Room databases, drafts, and DataStore preferences.
* **No Analytics or Ads:** Folio v2.3.0 contains **zero** third-party analytics SDKs, crash-reporting trackers, or advertising SDKs, and does not request the Android Advertising ID (`AD_ID`).

---

## 2. Permissions & How They Are Used

Folio requests only the minimum Android permissions needed for the features you explicitly invoke:

* **Storage Access Framework (User-Selected Files Only):** Folio uses Android's Storage Access Framework (`ACTION_OPEN_DOCUMENT`, `OpenDocumentTree`, `CreateDocument`) and Photo Picker to open, import, and export files you explicitly select. Folio does **not** request broad storage access (`MANAGE_EXTERNAL_STORAGE` or legacy external storage permissions).
* **Camera (`CAMERA`):** Used strictly on demand when you scan physical documents or capture pages inside the Scanner studio. Captured images are processed locally on your device and never uploaded.
* **Microphone (`RECORD_AUDIO`):** Used strictly on demand when you record an on-device audio note annotation attached to a document. Audio recordings remain local on your device.
* **Biometrics (`USE_BIOMETRIC`):** Used solely to authenticate and unlock your local encrypted Vault via Android's `BiometricPrompt`. Folio never accesses or stores your biometric data.
* **Notifications (`POST_NOTIFICATIONS`) & Media Playback Foreground Service (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`):** Used to display media playback controls (Play, Pause, Next, Previous, Stop) while Read Aloud (Text-to-Speech) is actively reading a document. If you deny notification permission on Android 13+, Read Aloud continues to operate safely without showing a notification.

---

## 3. On-Device OCR & Text-to-Speech

* **On-Device OCR:** Optical Character Recognition uses Google ML Kit's bundled on-device text recognition model. Document pages are processed locally on your device without uploading PDF contents to external servers.
* **On-Device Read Aloud:** Text-to-Speech uses Android's local system TTS engine to speak document text directly on your device.

---

## 4. Data Deletion

Because all data lives locally on your device, you have full control at all times. You can permanently delete individual documents, empty the trash, clear caches inside Folio's Storage Manager, or remove all app data by uninstalling Folio from Android Settings.

---

## 5. Changes to This Policy

If future updates introduce optional features that change how data or permissions are handled, this Privacy Policy will be updated accordingly in the repository and Play Store listing prior to release.

---

## 6. Contact & Support

If you have questions, security reports, or privacy inquiries regarding Folio, please reach out via GitHub:

* **Developer GitHub:** https://github.com/AffanAkbar19
* **Project Issues & Support:** https://github.com/AffanAkbar19/folio-pdf-studio/issues
