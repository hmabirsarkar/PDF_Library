# PDF Library - Manual Real-Device Testing Checklist

This checklist is designed for real-device verification of the **PDF Library** Android application (running Android 8.0+ / API 26+ up to Android 15 / API 35/36).

---

## Pre-requisites for Device Testing
- Physical Android phone or tablet.
- Test PDF files:
  1. Standard PDF (`sample_doc.pdf`).
  2. Password-protected PDF (`sample_locked.pdf`).
  3. Large PDF (>50 MB).
- Active Google account signed into Google Play Services on the device.
- Internet connectivity (Wi-Fi and Mobile Data) with Airplane Mode capability.

---

## 1. Import a PDF (Thumbnail Rendering)
- [ ] **Action:** Tap the floating action button (FAB) or "Import PDF" button on Home or My PDFs screen. Select a valid PDF file via system Storage Access Framework (SAF).
- [ ] **Verification - Grid:** First-page thumbnail is generated and rendered with correct aspect ratio inside the card grid.
- [ ] **Verification - List:** Switch to list view; first-page thumbnail appears crisply in the 48dp leading thumbnail square.
- [ ] **Verification - Reader:** Tap the item to open Reader; the horizontal page strip and bottom thumbnail preview strip show generated page previews.

## 2. Duplicate PDF Import Prevention
- [ ] **Action:** Tap Import PDF again and pick the exact same PDF file previously imported.
- [ ] **Verification:** App calculates content hash and detects existing file. A duplicate warning dialog appears stating: *"This PDF is already in your library."*
- [ ] **Verification - Options:** Choose *"Import as Copy"*; verify a duplicate entry with distinct title/ID is created. Cancel prevents duplicate entry.

## 3. Password-Protected PDF Import
- [ ] **Action:** Import a password-protected PDF.
- [ ] **Verification - Prompt:** A secure password prompt dialog appears requesting the PDF decryption password.
- [ ] **Verification - Security:** Enter the password. The document renders in the reader.
- [ ] **Verification - Zero-Persistence:** Close and reopen the app or inspect storage; the password is never saved in DataStore, Room database, or logs. Reopening prompts for password as required by security policy.

## 4. Keep Offline in Airplane Mode
- [ ] **Action:** Open PDF details or item menu, enable the **"Keep Offline"** toggle.
- [ ] **Action:** Enable device **Airplane Mode** (disconnect Wi-Fi and Cellular).
- [ ] **Verification:** Open the PDF in Reader. The complete document renders and scrolls smoothly without network errors.
- [ ] **Verification - Eviction Protection:** Even when cache eviction occurs or offline cache is cleared, this file is preserved on device.

## 5. Deletion of Original Phone File (App Isolation)
- [ ] **Action:** Import a PDF from the device's external `/Download` directory into PDF Library.
- [ ] **Action:** Open the system "Files by Google" or file manager app and permanently delete the original PDF from `/Download`.
- [ ] **Verification:** Return to PDF Library. The PDF remains fully intact, readable, and functional because the app stores an internal sandbox copy.

## 6. Remote Drive Deletion Reconciliation
- [ ] **Action:** Connect Google Drive in Cloud screen and sync a PDF to Google Drive (`PDF_Library_Backups` folder).
- [ ] **Action:** Open Google Drive on a computer or browser, navigate to the folder, and move that PDF to Google Drive trash.
- [ ] **Action:** In PDF Library Cloud screen, tap "Sync Now".
- [ ] **Verification:** Sync reconciliation detects remote deletion; the non-offline local copy is safely moved to Trash or removed from the active library view according to sync settings.

## 7. Biometric-Only App Lock
- [ ] **Action:** Open Settings > App Lock.
- [ ] **Action:** Enable **App Lock** and turn ON **Biometric unlock**; keep **PIN** disabled.
- [ ] **Action:** Press Home button to background the app for longer than the auto-lock timeout (or select "Immediately").
- [ ] **Action:** Re-open PDF Library from launcher.
- [ ] **Verification:** Android BiometricPrompt bottom sheet appears automatically.
- [ ] **Verification:** Touching device fingerprint scanner unlocks and presents the app immediately.

## 8. PIN-Only App Lock & 30-Second Lockout
- [ ] **Action:** In Settings > App Lock, turn OFF Biometric and turn ON **PIN**. Set a 4-digit PIN (e.g. `2580`).
- [ ] **Action:** Background the app and reopen to display the PIN lock screen.
- [ ] **Action:** Enter an incorrect PIN (e.g. `0000`) 5 consecutive times.
- [ ] **Verification:** On the 5th failed attempt, the lock gate displays a 30-second lockout message and countdown timer.
- [ ] **Verification:** Entering the correct PIN during the 30-second window is rejected.
- [ ] **Verification:** Kill the app task from recent apps and relaunch; the lockout countdown persists and continues until the 30 seconds expire. After 30 seconds, entering `2580` successfully unlocks.

## 9. Warning on Disabling Last Unlock Method
- [ ] **Action:** Ensure only one lock method is active (e.g. Biometric is ON, PIN is OFF).
- [ ] **Action:** Tap the switch to turn OFF Biometric.
- [ ] **Verification:** A confirmation alert dialog appears warning: *"Disabling this will leave your app and Secure Folder without protection. Are you sure you want to proceed?"*
- [ ] **Verification:** Cancelling retains the lock method; confirming disables it.

## 10. Custom Cache Limit (e.g., 700 MB) & Confirmation
- [ ] **Action:** Go to Settings > Storage & Sync > Offline Cache.
- [ ] **Action:** Tap the custom limit input field, type `700`, and select `MB` in the unit dropdown.
- [ ] **Action:** Tap Save.
- [ ] **Verification - Limit Display:** The progress label updates to reflect `... of 700.0 MB used`.
- [ ] **Verification - Lowering Confirmation:** If current offline cache exceeds 700 MB, a confirmation dialog pops up indicating files will be evicted. Eviction only executes upon tapping "Confirm".

## 11. Bengali Language Switch (বাংলা) & Typography
- [ ] **Action:** Go to Settings > Language and select **বাংলা**.
- [ ] **Verification - Instant Switch:** UI language updates immediately across:
  - Bottom Navigation labels (হোম, আমার পিডিএফ, ক্লাউড ও সিঙ্ক, সেটিংস).
  - AppHeader titles and buttons.
  - SectionCard titles and descriptions.
  - Empty states, Error states, Snackbars, and Dialogs.
- [ ] **Verification - Font Rendering:** Text renders with **Hind Siliguri** font with proper Bengali conjuncts (যুক্তাক্ষর), correct line height, and zero clipping or ellipsis truncation in AppHeader and cards.

## 12. Theme Switching (Light & Dark)
- [ ] **Action:** In Settings > Appearance, toggle between **Light**, **Dark**, and **System default**.
- [ ] **Verification - Contrast:** Test on Home, Library, Cloud, Settings, Reader, and Trash.
- [ ] **Verification - Elements:** Surface colors, cards, top AppHeader, navigation bar, and dialog borders maintain high contrast and follow Material 3 dynamic guidelines in both modes.

## 13. Google Drive Sign Out Dialog
- [ ] **Action:** While signed into Google Drive, scroll to the bottom of Settings and tap **Sign Out**.
- [ ] **Verification:** Confirmation dialog clearly explains:
  - Offline cached files and session credentials will be cleared from this device.
  - Files backed up to Google Drive remain untouched and safe in the cloud.
- [ ] **Verification:** Confirming resets account state to "Not connected" and disables Wi-Fi only / sync switches.
