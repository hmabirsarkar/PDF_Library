# Privacy Policy for PDF Library (পিডিএফ লাইব্রেরি)

**Effective Date:** December 9, 2026  
**Application Name:** PDF Library (পিডিএফ লাইব্রেরি)  
**Package Name:** `com.hmibrahim.pdflibrary`  
**Developer Contact:** hmibrahimsarkar712@gmail.com
**Developer Name:** H.M. Ibrahim Toha Sarkar  

---

## 1. Introduction & Core Principle
PDF Library is built around strict **privacy-first and offline-first principles**. We believe your documents, reading notes, and personal reading habits belong solely to you. 
- We do **not** sell, rent, monetize, or transmit your personal data or PDF documents to third-party advertisers or data brokers.
- We do **not** use tracking SDKs, ad networks, or telemetry trackers.

---

## 2. Google Drive Data Access & Limited Scope (`drive.file`)
When you connect your Google Account to enable cloud synchronization:
- PDF Library strictly uses the least-privilege **`https://www.googleapis.com/auth/drive.file`** OAuth scope.
- **What this means:** The application can **only** view, create, and modify files that are created by or opened with PDF Library (inside the dedicated `PDF Library/` folder in your Google Drive).
- **Zero Access to Other Files:** The app has **no access** to your private photos, personal documents, spreadsheets, or any other folders in your Google Drive.
- **Direct REST Communication:** Sync requests travel directly between your device and Google's official Drive API over encrypted HTTPS/TLS. No intermediate proxy or third-party server ever intercepts your Google credentials or files.

---

## 3. Secure Vault & Hardware Cryptography
- PDF files stored in your **Personal Documents / Secure Folder** are encrypted on-device using **AES-256-GCM**.
- Cryptographic keys are generated and stored inside the **Android Keystore System** backed by hardware security modules (TEE / StrongBox). Encryption keys never leave your physical device.
- Sensitive screens enforce the Android `FLAG_SECURE` window attribute to protect your content from unintended screenshots, screen recorders, and app-switcher previews.

---

## 4. 100% On-Device Translation
- English ↔ Bengali document translation is performed locally using **Google ML Kit On-Device Translation**.
- Once language translation models are downloaded directly from Google, all text processing and inference run **100% offline** on your device CPU/NPU.
- Selected sentences, paragraphs, and translation queries are never uploaded or streamed to remote servers.

---

## 5. Biometric Authentication & App Lock PIN
- When App Lock is enabled, authentication is handled natively via Android's official **BiometricPrompt** system API.
- Your biometric data (fingerprint or face) is processed exclusively by the secure hardware of your Android operating system and is never accessible to the app.
- Fallback PIN codes are hashed using one-way cryptographic algorithms with unique salt (`PBKDF2WithHmacSHA256`) and stored in encrypted preferences.

---

## 6. Document Retention, Trash & Erasure
- Deleting a document places it in the **30-Day Safe Trash**, allowing you to restore it if accidentally deleted.
- After 30 days, background maintenance cleans and purges local cache files and moves the Drive file to Google Drive trash.
- You can permanently delete any document at any time using **Delete Permanently**, triggering immediate unrecoverable erasure from both your device and cloud storage.

---

## 7. Third-Party Services
PDF Library uses only official, standard platform SDKs:
- **Google Identity Services & Google Drive API:** For user-directed cloud backup and multi-device sync.
- **GitHub API:** Only to check for open-source app updates and download new releases.

---

## 8. Changes to This Privacy Policy
If we make changes to this policy, we will update the "Effective Date" at the top of this document and provide a release note within the app.

---

## 9. Contact Us
If you have questions, concerns, or requests regarding this Privacy Policy or your data, please reach out directly:
- **Email:** [hmibrahimsarkar712@gmail.com](mailto:hmibrahimsarkar712@gmail.com)
- **Developer:** H.M. Ibrahim Toha Sarkar
- **Project Repository:** [https://github.com/hmabirsarkar/PDF_Library](https://github.com/hmabirsarkar/PDF_Library)