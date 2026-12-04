# KhataPro — Ad-Free Offline Digital Bahi Khata for Android

**KhataPro** is a native, 100% offline-first, completely ad-free Indian business ledger (Digital Bahi Khata) built with **Kotlin**, **Jetpack Compose**, **Material 3**, and **Room**. It is designed as a full-featured, independent replacement for OKCredit with zero ads, zero forced subscriptions, zero cloud lock-in, and direct migration support for OKCredit backup exports—including multi-page **Customer & Supplier Account Statement PDFs**.

---

## Key Features

### 1. Customer & Supplier Ledger
- **Exact Integer-Paise Math**: Every balance, credit (`You Gave`), payment (`You Got`), tax line, and cashbook total is stored and computed in integer paise (`Long`)—never floating-point—formatted with Indian numbering (`₹1,25,000.00`).
- **Running Balance & History**: Chronological transaction timeline per party with real-time running balances, soft-delete/restore, full edit audit trail, bill numbers, payment method tags (`Cash`, `UPI`, `Bank`, `Cheque`, `Card`), and collection due date reminders.
- **Built-in Ledger Calculator**: Inline `+`, `−`, `×`, `÷` keypad inside the transaction entry dialog so shopkeepers can total multiple items before saving an entry.
- **Zero-Permission Phone Contacts**: Pick customer or supplier name and mobile number directly from the device's contacts using Android's system contact picker—without requesting `READ_CONTACTS`.
- **1-Tap Customer Actions**: Direct dialer launch (`ACTION_DIAL`), instant SMS composer on payment save, WhatsApp / Sharesheet payment reminders, and shareable high-resolution **Balance Card PNGs**.

### 2. OKCredit Backup & Multi-PDF Migration Engine
- **Multi-File Selection**: Import both your **OKCredit Customer Account Statement PDF** and **OKCredit Supplier Account Statement PDF** together in a single batch via Android's Storage Access Framework (SAF).
- **Position-Aware PDF Parsing**:
  - Uses PDFBox text-coordinate geometry (`X`/`Y`) to distinguish right-aligned `Payment` vs `Credit` columns accurately.
  - Handles OKCredit's multi-line table layout: attaches line-2 10-digit mobile numbers to each customer/supplier without leaking the business header's phone number, and merges wrapped multi-line notes cleanly.
  - Correctly distinguishes **Customer** vs **Supplier** accounting signs (`Credit` = receivable for customers, payable for suppliers; `Payment` = received from customers, paid to suppliers).
  - Extracts `Bill Number: BILL-XX` references and detects UPI/Cash/Bank payment methods from notes.
  - Automatically cross-checks extracted counts and rupee sums against the PDF header's `Payment (N)` / `Credit (N)` totals (`PDF Totals Verified`).
  - Supports password-protected PDFs with an inline passphrase prompt.
- **Additional Formats**: Also inspects and imports **ZIP archives**, **JSON**, **CSV**, and **SQLite** database backups—flagging unmapped columns transparently and never fabricating records from unreadable or encrypted proprietary blobs.
- **Safe Transactional Import**: Preview detected parties, transactions, warnings, and 1-to-1 duplicates before importing; supports `Skip Duplicates`, `Merge Existing`, and `Keep Both` policies with full database rollback on error and post-import balance delta verification.

### 3. Daily Cashbook
- Track standalone daily **Cash In** and **Cash Out** alongside ledger payments, with live today totals and cumulative **Cash in Hand** balance.

### 4. UPI Payments & Custom Business QR
- **Custom Business QR Upload**: Upload your own BharatPe / PhonePe / Paytm / GPay / Bank merchant QR image via Android's zero-permission Photo Picker; KhataPro automatically decodes your **UPI ID (`pa`)** and merchant name via ZXing.
- **Dynamic Payment QR & UPI Deep Links**: Generate scannable UPI payment QRs pre-filled with a customer's exact pending due and share them over WhatsApp or any messaging app.

### 5. Billing, Inventory & Reports
- **GST & Non-GST Invoices**: Create multi-item bills with automatic CGST/SGST calculation, optional ledger posting, and instant stock deduction.
- **Inventory Management**: Track products, units, prices, GST slabs, and low-stock alerts.
- **PDF Statements & Digital Business Card**: Generate printable customer/supplier PDF statements, business summary reports, and shareable **Digital Business Card PNGs** with your shop details and UPI ID.

### 6. Backup, Security & Localization
- **Encrypted Local Backups**: Export and verify SHA-256 checksummed backups with optional **AES-256-GCM** passphrase encryption via SAF.
- **App Lock**: Protect your ledger with a 4-digit PIN and Android **BiometricPrompt** (fingerprint/face).
- **Languages & Themes**: Switch anytime between **English**, **हिन्दी (Hindi)**, and **Hinglish**, with Material 3 Light and Dark themes.

---

## Privacy & Minimal Permissions

KhataPro operates **100% offline** with no analytics, no ad SDKs, and no remote servers.

| Capability | Android Integration Used | Runtime Permission Needed? |
|---|---|---|
| Contacts Picker | `ActivityResultContracts.PickContact` + `CommonDataKinds.Phone` | **None** |
| Business QR / Photo Upload | Android Photo Picker (`PickVisualMedia`) | **None** |
| Backup & PDF Import/Export | Storage Access Framework (`OpenDocument` / `OpenMultipleDocuments` / `CreateDocument`) | **None** |
| Instant SMS Receipt / Reminder | `Intent.ACTION_SENDTO` (`smsto:`) | **None** |
| 1-Tap Call | `Intent.ACTION_DIAL` (`tel:`) | **None** |
| WhatsApp / PDF / Card Sharing | `FileProvider` + Android Sharesheet | **None** |
| App Lock | `androidx.biometric:biometric` (`USE_BIOMETRIC`) | Normal install-time permission only |

---

## Tech Stack & Architecture

- **Architecture**: MVVM + Repository pattern with reactive `StateFlow` / `Flow` streams and strict separation of UI, business logic, and persistence.
- **UI**: Jetpack Compose + Material 3 (Edge-to-edge, adaptive layouts, custom Emerald/Amber/Coral ledger color system).
- **Database**: Room SQLite (`KhataProDatabase` v2 with non-destructive `MIGRATION_1_2`) + Jetpack DataStore for business profile and preferences.
- **PDF & QR**: `com.tom-roush:pdfbox-android` (position-aware PDF parsing & text extraction), Android `PdfDocument` (statement generation), `com.google.zxing:core` (QR encoding & decoding).
- **Security**: `javax.crypto` AES-256-GCM + PBKDF2WithHmacSHA256 for encrypted backups, `androidx.biometric` for biometric lock.
- **Testing**: JUnit 4 + Robolectric (`@Config(sdk = [34])`) covering integer-paise math, Room ledger calculations, AES-256-GCM backup roundtrips, ZIP/CSV/PDF imports, QR auto-UPI decoding, and real OKCredit statement verification.

---

## Project Structure

```text
app/src/main/java/com/example/
├── KhataProApp.kt                  # Application initialization & PDFBox loader
├── MainActivity.kt                 # Edge-to-edge Compose host & BiometricPrompt
├── data/
│   ├── backup/                     # BackupRestoreEngine (SHA-256 + AES-256-GCM)
│   ├── importengine/               # OkCreditImportEngine & OkCreditPdfParser
│   ├── local/                      # Room database, DAOs, entities & DataStore
│   ├── pdf/                        # PDF statement & invoice generator
│   └── repository/                 # LedgerRepository & reactive summary models
├── ui/
│   ├── components/                 # Calculator, cards, dialogs & reusable M3 UI
│   ├── i18n/                       # English, Hindi & Hinglish string bundles
│   ├── screens/                    # Dashboard, Party Detail, Cashbook, Import, Bills, Settings
│   ├── theme/                      # Material 3 Color, Typography & Theme tokens
│   └── viewmodel/                  # KhataProViewModel & UI state flows
└── util/                           # MoneyUtils (exact paise), DateUtils, UpiAndQrUtils,
                                    # BusinessCardGenerator, AndroidIntents
```

---

## Building & Running Tests

> Requires JDK 17+ and Android SDK (compileSdk 36, minSdk 24).

```bash
# Build debug APK
gradle assembleDebug

# Run all unit & Robolectric integration tests
gradle :app:testDebugUnitTest
```
