<div align="center">

<img src="app/src/main/res/drawable/img_onboarding_hero_1796748332864.jpg" alt="PDF Library Hero Banner" width="760" style="border-radius: 16px;" />

# 📚 PDF Library • পিডিএফ লাইব্রেরি

### **Cloud-First, Offline-Capable Android PDF Workspace**
*Read cleanly offline, annotate without touching original PDFs, translate English ↔ Bengali on-device, lock sensitive documents with AES-256-GCM, and sync effortlessly with Google Drive.*

<p>
  <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Android-API%2026%20%E2%80%93%2036-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android API 26-36" />
  <img src="https://img.shields.io/badge/Architecture-Clean%20%2B%20MVVM-0EA5E9?style=for-the-badge" alt="Clean Architecture" />
  <img src="https://img.shields.io/badge/Security-Keystore%20AES--256--GCM-10B981?style=for-the-badge&logo=shield&logoColor=white" alt="AES-256-GCM" />
</p>

<p>
  <a href="#-automated-github-actions--releases"><b>📦 Auto-Built APK Releases</b></a> •
  <a href="#-key-capabilities"><b>✨ Features</b></a> •
  <a href="#%EF%B8%8F-architecture--tech-stack"><b>🏗️ Architecture</b></a> •
  <a href="#-security--privacy-design"><b>🔒 Security</b></a> •
  <a href="#-local-development"><b>🛠️ Build Guide</b></a>
</p>

</div>

---

## 🌟 Overview

**PDF Library** (`com.hmibrahim.pdflibrary`) is a production-grade Android PDF reader, organizer, and cloud workspace engineered with **Clean Architecture + MVVM**, **Jetpack Compose (Material 3)**, and **zero-compromise offline resilience**.

- **Google Drive is the Single Source of Truth:** Uses strictly the least-privilege `https://www.googleapis.com/auth/drive.file` scope via Jetpack Credential Manager + `AuthorizationClient`.
- **Zero Risk to Local Originals:** Importing via Storage Access Framework (`ACTION_OPEN_DOCUMENT`) or Android Share Intent copies PDFs safely into private app storage—deleting the phone's original file never removes your library copy.
- **Non-Destructive Annotations:** Highlights, underlines, notes, and bookmarks live in Room + per-PDF JSON sidecars synced to Drive, leaving original PDFs untouched unless you explicitly choose **Save Annotated Copy**.

---

## ✨ Key Capabilities

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>📂 Library & Smart Organization</h3>
      <ul>
        <li><b>Grid & List Modes</b> with file size, date, and live sync status badges (<code>Synced</code>, <code>Syncing</code>, <code>Pending</code>, <code>Failed</code>, <code>Offline Only</code>)</li>
        <li><b>Filtered Views:</b> <code>All</code>, <code>Offline</code>, and <code>Drive-only</code> tabs</li>
        <li><b>Nested Folders:</b> Create, rename, move, and delete hierarchical folders via <code>parent_id</code></li>
        <li><b>Quick Access:</b> Favorites, Recently Opened, Search by filename & extracted PDF text</li>
        <li><b>30-Day Safe Trash:</b> Soft-delete with one-tap Restore and automatic WorkManager cleanup after 30 days</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>☁️ Google Drive Sync & Offline Cache</h3>
      <ul>
        <li><b>Resumable Uploads:</b> Dedicated <code>PDF Library</code> Drive folder with foreground upload progress notifications</li>
        <li><b>Duplicate Prevention:</b> Checks matching name & size before uploading</li>
        <li><b>Smart Network Monitor:</b> Auto-queues WorkManager sync when connectivity returns, with optional <b>Wi-Fi Only</b> (<code>UNMETERED</code>) constraint</li>
        <li><b>Exponential Backoff Queue:</b> Persistent Room sync queue with dedicated <b>Failed</b> retry screen</li>
        <li><b>LRU Offline Cache:</b> Auto-keeps Favorites + 10 most recent PDFs within a user-configurable limit (500 MB default); never evicts pending uploads</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>📖 PDFium Reader & Annotations</h3>
      <ul>
        <li><b>High-Speed Rendering:</b> Lazy PdfiumAndroid engine with memory-bounded bitmap LRU cache & pinch-to-zoom</li>
        <li><b>Navigation Suite:</b> Page indicator, thumbnail strip, jump-to-page, and per-file reading position memory</li>
        <li><b>Canvas Overlays:</b> Precision highlights, underlines, sticky note anchors, and per-page bookmarks</li>
        <li><b>Conflict Resolution:</b> Timestamp-based (<code>updated_at</code>) merge between local edits and Drive JSON sidecars</li>
        <li><b>PDF Export:</b> Flatten annotations into a brand-new shareable PDF using <b>PdfBox-Android</b></li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🌐 Translation & 🔒 Security Vault</h3>
      <ul>
        <li><b>Offline ML Kit Translation:</b> Select text in any PDF to translate <b>English ↔ Bengali</b> offline after model download</li>
        <li><b>Full Bilingual UI:</b> Instant in-app switcher between <b>English</b> and <b>বাংলা</b> with bundled <code>Noto Sans Bengali</code></li>
        <li><b>App Lock:</b> Hardware <code>BiometricPrompt</code> with salted PBKDF2-HMAC-SHA256 PIN fallback & configurable lock timeout</li>
        <li><b>Secure Folder:</b> Hardware-backed <b>Android Keystore AES-256-GCM</b> file encryption on a dedicated vault screen</li>
        <li><b>Screen Protection:</b> <code>FLAG_SECURE</code> blocks screenshots & app-switcher previews on sensitive screens</li>
      </ul>
    </td>
  </tr>
</table>

---

## 🏗️ Architecture & Tech Stack

```mermaid
flowchart LR
    UI["Presentation Layer\n(Jetpack Compose M3 + ViewModels + StateFlow)"] --> Domain["Domain Layer\n(Pure Kotlin Models, Repositories, UseCases)"]
    Domain --> Data["Data Layer\n(Room DB, DataStore, Drive REST API v3, WorkManager)"]
    Domain --> Engine["Engine Layer\n(PdfiumEngine, PdfBox Exporter, CacheManager, Keystore AES-256-GCM)"]
    Data --> Drive["Google Drive API v3\n(scope: drive.file)"]
    Data --> MLKit["ML Kit On-Device\n(English ↔ Bengali)"]
```

| Layer / Domain | Technologies Used |
| :--- | :--- |
| **UI & Styling** | Jetpack Compose, Material Design 3, Custom Indigo/Slate Palette, `Plus Jakarta Sans`, `Space Grotesk`, `Noto Sans Bengali` |
| **Navigation** | Navigation Compose with type-safe `@Serializable` routes & `AppCompatDelegate` locale management |
| **DI & Concurrency** | Hilt (`@HiltViewModel`, `@HiltWorker`), Kotlin Coroutines & `StateFlow` / `Flow` |
| **Persistence** | Room (`PdfFile`, `Folder`, `Annotation`, `Bookmark`, `SyncQueue`) + Preferences DataStore |
| **Background Sync** | WorkManager (`DriveSyncWorker`, `TrashCleanupWorker`) + `ConnectivityManager.NetworkCallback` |
| **Cloud & Auth** | Jetpack Credential Manager (`GetSignInWithGoogleOption`), `AuthorizationClient`, Retrofit 2, OkHttp, Moshi |
| **PDF & Translation** | `PdfiumAndroid`, `PdfBox-Android`, Google ML Kit On-Device Translation |
| **Security** | `androidx.biometric:biometric`, Android Keystore (`AES/GCM/NoPadding`), PBKDF2-HMAC-SHA256, `FLAG_SECURE` |
| **Testing** | JUnit 4, Kotlin Coroutines Test, Robolectric 4.16 |

---

## 🔒 Security & Privacy Design

1. **Least-Privilege Drive Access:** Only requests `https://www.googleapis.com/auth/drive.file` — the app can never access unrelated personal files in your Google Drive.
2. **Hardware-Backed Vault:** Files moved into the **Personal Documents / Secure Folder** are encrypted with unique 96-bit IVs using a non-exportable `AES-256-GCM` key stored inside the Android Keystore.
3. **Zero Token Leakage:** OAuth access tokens are held in-memory / DataStore without ever being printed to Logcat.
4. **Zero Deprecated Storage APIs:** Strictly avoids deprecated `EncryptedFile` and broad storage permissions (`READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`), relying exclusively on Android SAF.

---

## 🚀 Automated GitHub Actions & Releases

This repository includes a ready-to-run CI/CD pipeline at [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml) that automatically:

1. Sets up **JDK 21**, **Gradle 9**, and Android SDK licenses.
2. Runs the full JVM & Robolectric test suite (`./gradlew testDebugUnitTest`).
3. Builds the Android APK and outputs a cleanly named package (**`PDF-Library-v<version>.apk`** — never `app-debug.apk`).
4. Generates premium release notes containing version metadata, feature summary, file size, and **SHA-256 verification checksum**.
5. Publishes the APK directly to **GitHub Releases** (and uploads a 30-day workflow artifact) on every push to `main` / `master`, version tag (`v*`), or manual **Run workflow** trigger.

### Optional Production Release Signing

Out of the box, the workflow works **with zero configuration** using the project keystore (`debug.keystore.base64`). To sign releases with your own Play Store / release upload keystore, add these **Repository Secrets** under **Settings → Secrets and variables → Actions**:

| Secret Name | Description |
| :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded `.jks` keystore (`base64 -w 0 my-upload-key.jks`) with key alias `upload` |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password for alias `upload` |

---

## 🛠️ Local Development

### Prerequisites
- **Android Studio** (Ladybug / Meerkat or newer) with **JDK 17+**
- **Android SDK 36** (Min SDK **26**)

### Build & Test Commands

```bash
# Run all unit & Robolectric tests
./gradlew testDebugUnitTest

# Build APK locally
./gradlew assembleDebug

# Build signed Release APK (with STORE_PASSWORD & KEY_PASSWORD exported)
./gradlew assembleRelease
```

---

<div align="center">

Built with ❤️ using **Kotlin**, **Jetpack Compose**, and **Clean Architecture**.

</div>
