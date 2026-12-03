# KhataPro

**Your Business. Your Ledger. Your Data.**

KhataPro is a native Kotlin and Jetpack Compose ledger for small Indian businesses. It uses Room for the on-device ledger and DataStore for preferences.

## Try the app

Open this branch in Android Studio or import it into Google AI Studio. The launcher opens the five-section app: Home, Customers, Transactions, Reports, and Settings.

Core flows currently wired into the app:

- Create customer and supplier accounts with opening balances; search, edit, and archive them.
- Record and edit credit/payment entries with dates, payment methods, notes, and references. Balances are recalculated from the ledger; deleted entries can be undone.
- Inspect supported OKCredit/ledger exports before importing. Import uses a safe duplicate policy and reports unsupported fields and verification results.
- Create a verified KhataPro backup, restore one after confirmation, or export the ledger as CSV.
- Share account statement PDFs, send reminder drafts through SMS, or open WhatsApp/sharing with a prefilled reminder.
- Create cash or credit invoices and track products and stock movements.
- Set business details, merchant UPI ID, light/dark appearance, and reminder-template language.

## Build

Open the project in Android Studio and sync Gradle, or build a debug APK with:

~~~sh
./gradlew assembleDebug
~~~

The app targets Android 36 and supports Android 7.0 (API 24) and newer. The source branch has not yet been compiled or exercised on a device in this workspace; build and runtime behavior should be checked in AI Studio/Android Studio.

## Current scope

This is an early usable version. The full product brief also calls for PIN/biometric locking, scheduled automatic backups, in-app encrypted-backup controls, full Hindi/Hinglish interface translation, invoice PDF/printing, attachments, and more report filters. Those workflows still need implementation and validation.

Import support depends on the source export being readable. Proprietary or encrypted OKCredit backups may require an unencrypted CSV/JSON/SQLite export; the importer reports unsupported data rather than inventing records.
