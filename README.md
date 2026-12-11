<p align="center">
  <img src="docs/assets/logo.png" alt="GnuCash Pocket Plus Logo" width="144" height="144" />
</p>

<h1 align="center">GnuCash Pocket Plus</h1>

<p align="center">
  <strong>An open-source, offline-first, GnuCash-compatible double-entry accounting companion for Android.</strong><br/>
  Built with Kotlin &amp; Jetpack Compose — engineered for desktop GnuCash interoperability, 0ms shorthand smart entry, Git-style 3-way cloud file sync, and multi-currency personal &amp; small-business bookkeeping.
</p>

<p align="center">
  <a href="https://github.com/eozalp/Gnucash-Plus/releases/latest"><img src="https://img.shields.io/github/v/release/eozalp/Gnucash-Plus?style=flat-square&color=1B5E3A&label=Release" alt="Latest Release" /></a>
  <img src="https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024%2B)-2E7D32?style=flat-square&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.2" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Format-GnuCash%20XML%20%7C%20GZIP%20%7C%20QIF%20%7C%20CSV%20%7C%20HTML-FF9800?style=flat-square" alt="GnuCash Compatible" />
  <img src="https://img.shields.io/badge/Architecture-Offline--First%20%7C%20Zero%20Telemetry-143622?style=flat-square" alt="Offline-First" />
</p>

---

## Table of Contents

- [Why GnuCash Pocket Plus?](#why-gnucash-pocket-plus)
- [Download](#download)
- [Core Features](#core-features)
- [Smart Entry Shorthand Syntax](#smart-entry-shorthand-syntax)
- [GnuCash Desktop & Cloud Sync Workflow](#gnucash-desktop--cloud-sync-workflow)
- [Architecture & Project Structure](#architecture--project-structure)
- [Tech Stack](#tech-stack)
- [Building from Source](#building-from-source)
- [Running Tests](#running-tests)
- [Privacy & Data Integrity](#privacy--data-integrity)
- [Contributing](#contributing)
- [Disclaimer & Trademark Notice](#disclaimer--trademark-notice)
- [License](#license)

---

## Why GnuCash Pocket Plus?

[GnuCash](https://www.gnucash.org/) is one of the most trusted open-source double-entry accounting tools on desktop, yet capturing everyday transactions quickly on mobile—without breaking desktop `.gnucash` files or losing changes over cloud storage—remains challenging.

**GnuCash Pocket Plus** bridges that gap:

- **True GnuCash Interoperability:** Opens, edits, and writes back standard `.gnucash` (GZIP-compressed or plain XML), `.gnca`, `.xml`, `.qif`, and `.csv` files using canonical 32-character hex GUIDs and double-entry splits.
- **Zero-Friction Speed:** Log a single expense, a multi-item receipt, or a split payment in seconds using a deterministic **0ms Smart Entry** parser, live preview, type-colored account chips, and an inline calculator pad.
- **Safe Cloud File Sync:** Link a `.gnucash` file from Google Drive, Syncthing, Nextcloud, or local storage via Android's Storage Access Framework (SAF) with staged writes, SHA-256 readback verification, stale cloud-cache detection, and Git-style 3-way merge conflict resolution.
- **100% Local & Private:** All financial data lives in your device's Room SQLite database and the files you explicitly choose. No proprietary cloud lock-in, no ads, and no analytics trackers.

---

## Download

Grab the latest R8-optimized APK (~2.6 MB) directly from **[GitHub Releases](https://github.com/eozalp/Gnucash-Plus/releases/latest)**.

---

## Core Features

### Double-Entry Bookkeeping & Multi-Book Support
- **Hierarchical Chart of Accounts:** Full support for `ASSET`, `LIABILITY`, `INCOME`, `EXPENSE`, and `EQUITY` account trees (arbitrary nesting depth), placeholder/folder accounts, favorites, hidden flags, account codes, and custom GnuCash color accents.
- **Multi-Book Management:** Maintain completely isolated ledger books (e.g., Personal, Business, Travel), each with its own SQLite database, base currency, linked file, and Git-style history.
- **Transfer & Multi-Split Editor:** Clean, distraction-free transaction editor supporting simple 2-account transfers, arbitrary multi-split transactions with real-time debit/credit balance validation, built-in expression calculator, duplicate transaction action, and optional description/notes (left cleanly blank unless you type them).
- **Scheduled / Recurring Transactions:** Automate regular bills, rent, salaries, and subscriptions with one-tap execution and next-run tracking.

### GnuCash Interoperability & Formats
- **High-Throughput Streaming Importer:** Zero double-buffering GZIP auto-detection via `PushbackInputStream`, SAX XML streaming, and fast zero-allocation ISO-8601 date parsing.
- **Supported Import Formats:**
  - GnuCash compressed & uncompressed XML (`.gnucash`, `.gnca`, `.xml`)
  - GnuCash SQLite books
  - Quicken Interchange Format (`.qif`)
  - Comma-Separated Values (`.csv`)
- **Supported Export Formats:**
  - Standard GnuCash GZIP XML (`.gnucash`) & GnuCash Pocket (`.gnca`)
  - Plain GnuCash XML (`.xml`) with strict XML 1.0 control-char sanitization and local `<gdate>` accuracy
  - **1-Tap Shareable Interactive HTML Report (`.html`):** Self-contained, 100% offline visual financial dashboard embedding your full GnuCash XML ledger — recipients can filter date ranges, inspect Sankey money flow (with pinch-zoom), scroll wide charts with a pinned Y-axis, compare accounts, search transactions, view charts fullscreen, or download the raw `.gnucash` file right from the browser.
  - Full or incremental exports (tracking both posting date and entry/modification timestamp so backdated and edited entries are never missed)
  - `.qif` and `.csv`
- **Metadata Preservation:** Preserves GnuCash commodities, account hierarchies, account color slots, historical price/exchange rates, transaction timestamps, and canonical 32-char lowercase hex GUIDs.

### Built-in Git-Style Semantic Ledger History & 3-Way Sync
- **Per-Book Semantic Commit Log:** Stores an append-only SHA-256 hash-chained history (`commits.jsonl`), refs (`refs.json`), and compressed common-ancestor snapshots (`base_state.json.gz`) locally—while keeping your exported `.gnucash` file 100% standard and untouched.
- **Tombstone-Aware 3-Way Merge:** When syncing with a linked `.gnucash` file modified on desktop GnuCash or another device, disjoint edits merge cleanly while true conflicts open an interactive per-entity conflict resolver (keep local vs. accept remote).
- **Single-Commit Revert & Audit Trail:** Inspect every recorded change and safely roll back individual commits directly from the Git History sheet.
- **Cloud Provider Safeguards:** Staged file writes with truncation/sync fallbacks, full post-write SHA-256 readback verification, stale cloud cache detection (rejecting silent overwrites from outdated Drive caches), and picker lifecycle guards so SAF export/import dialogs never race with foreground sync.

### Multi-Currency & Financial Reports
- **6-Decimal Multi-Currency & Commodity Precision:** Track accounts in TRY, USD, EUR, GBP, gold (`XAU`/`ALT`), crypto (`BTC`), and custom commodities using 6-decimal micro-unit precision (`effectiveAmountMicros`) and same-day historical FX lookups.
- **Interactive Analytics & Privacy Mode:** Net Worth (Assets − Liabilities), Net Cash Flow, Income/Expense Breakdown charts, Monthly Cash Flow, Account Movers, and Balance Sheet snapshots across *This Month*, *Last Month*, *This Year*, *All Time*, and custom date ranges — with full **Privacy Mode** balance masking.

### Ergonomics, Security & Localization
- **Fluid Mobile Navigation:** Swipeable `Recent` / `All` / `Favorites` account tabs (`HorizontalPager`), native horizontal slide screen transitions, and Turkish-diacritic-insensitive search across accounts and registers.
- **Home Screen Widget & App Shortcuts:** Launch directly into New Transaction or Smart Entry from your launcher.
- **Security:** Optional 4-digit PIN protection (salted PBKDF2 hash excluded from Android Auto Backup) and Android Biometric unlock.
- **Safety Backups:** Automatic pre-import, pre-restore, and pre-reset snapshots via `LedgerBackupManager`.
- **Bilingual UI & Parser:** Full **English** and **Turkish** localization across the entire interface and Smart Entry engine.

---

## Smart Entry Shorthand Syntax

The **Smart Entry** screen runs a deterministic, **0ms, 0 MB RAM** bilingual parser (`SmartLedgerParser`) with live visual preview, type-colored account autocomplete chips, a context-aware numeric keypad, and learned merchant memory.

| Operator / Pattern | Purpose | Example |
|---|---|---|
| `@account` | Source account (money out) | `@cash 45 groceries` |
| `#account` | Target account (money in) | `450 #groceries` |
| `->` / `<-` | Explicit flow direction | `card -> dining 85$` · `dining <- card 85` |
| `>` | Nested account path selector | `bank -> expenses>travel>flights 420 eur` |
| `+` | Multiple items / split targets | `@bank -> 850 #utilities + 440 #internet` |
| `?` | Auto-calculate remaining budget | `2000 @bank -> 850 #rent + ? #savings` |
| `:` | Batch multiple transactions at once | `@cash 15 #coffee : @card 60 #fuel` |
| `^date` | Relative or explicit date sigil | `@cash 120 #market ^yesterday` · `^2026-12-01` |
| `//` | Optional transaction note / memo | `@card 125 #groceries // weekly shop` |
| Inline math | Instant expression evaluation | `@cash 3*45 #groceries` · `(120+80)/2 #dining` |

It also understands natural everyday phrasing in both English and Turkish (e.g., `"1000 dinner 300 cash rest card"`, `"1000 market yarısı kart kalanı nakit"`).

---

## GnuCash Desktop & Cloud Sync Workflow

GnuCash Pocket Plus is designed to work smoothly alongside **GnuCash Desktop** using any SAF-compatible cloud storage provider (Google Drive, Syncthing, Nextcloud, Dropbox, or local storage):

1. **Open & Link:** Open your existing `.gnucash` file from the drawer (**Open / Link File**). The app imports the book into a dedicated local SQLite database and remembers the persistent SAF document URI.
2. **Record Offline Anywhere:** Add transactions via Smart Entry or the Transaction Editor with instant local performance. Every edit is recorded in the local semantic commit log.
3. **Sync Back Safely:**
   - Save changes directly back to the linked `.gnucash` file (with automatic write-back or manual trigger).
   - Before overwriting, the app hashes the remote file, compares it against the last-synced SHA-256 and recent sync history, runs a 3-way merge if desktop GnuCash also made edits, and verifies the written file via full SHA-256 readback.
   - If a cloud provider rejects in-place overwrite or returns stale bytes, the app detects it immediately and prompts **Save As** instead of silently dropping data.

> **Tip:** When using GnuCash Desktop simultaneously, always save and close the file on desktop before syncing on mobile to avoid file-lock conflicts.

---

## Architecture & Project Structure

The project follows an **MVVM + Unidirectional Data Flow (UDF)** architecture powered by Kotlin Coroutines, `StateFlow`, and Room.

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge Compose host, navigation drawer, SAF launchers
├── ai/
│   ├── SmartLedgerParser.kt         # Deterministic 0ms bilingual shorthand & natural-language parser
│   ├── SmartEntryAssistant.kt       # Autocomplete ranking, chip classification, learned rules
│   ├── SmartKeyboardAdvisor.kt      # Context-aware keyboard / numpad visibility router
│   └── AppDebugLog.kt               # On-device diagnostic logger
├── data/
│   ├── backup/
│   │   └── LedgerBackupManager.kt   # Atomic staged exports & automatic pre-mutation safety backups
│   ├── fx/
│   │   └── ExchangeRateService.kt   # Multi-currency FX rates & conversion helpers
│   ├── git/
│   │   ├── LedgerGitModels.kt       # Semantic commit, diff op, and snapshot models
│   │   ├── LedgerGitStore.kt        # Append-only SHA-256 hash-chained per-book journal
│   │   └── LedgerThreeWayMerger.kt  # Canonical GUID & tombstone-aware 3-way merge engine
│   ├── importexport/
│   │   ├── GnuCashImporter.kt       # Streaming SAX XML/GZIP, SQLite, QIF, and CSV importer
│   │   └── InteractiveHtmlReportExporter.kt # 1-tap offline single-file HTML report generator
│   ├── local/
│   │   ├── AppDatabase.kt           # Room database & migrations
│   │   ├── BookManager.kt           # Multi-book metadata, linked URIs & sync fingerprints
│   │   ├── CurrencyPreferencesManager.kt
│   │   ├── Entities.kt              # Accounts, Transactions, Splits, Scheduled, Rules, Rates
│   │   └── GnuCashDao.kt            # Reactive Flow DAOs & atomic SQLite transactions
│   └── repository/
│       ├── GnuCashRepository.kt     # Core accounting engine, GUIDs, balances, GnuCash XML exporter
│       └── InitialData.kt           # Default multi-currency starter Chart of Accounts
├── model/
│   └── AccountModels.kt             # Domain models, currencies, split types, UI states
├── security/
│   └── PinSecurityHelper.kt         # Salted PBKDF2 PIN hashing & verification
├── ui/
│   ├── components/                  # SmartEntryDock, LivePreviewCanvas, BottomNav, Motion, Sheets
│   ├── dialogs/                     # Account, Transaction, Import/Export, Conflict & Git History UI
│   ├── i18n/                        # Complete English & Turkish string tables
│   ├── reports/                     # Financial analytics & Compose Canvas charts
│   ├── screens/                     # Accounts, Register, Ledger, Editor, Smart Entry, Reports, Settings
│   ├── theme/                       # Material 3 ColorScheme (Classic GnuCash Dark/Light), Typography
│   └── viewmodel/
│       └── GnuCashViewModel.kt      # Central state management, sync lifecycle & conflict flows
└── widget/
    └── GnuCashVoiceWidgetProvider.kt # Android Home Screen quick-entry widget
```

---

## Tech Stack

| Layer | Technology |
|---|---|
| **Language** | Kotlin 2.2 |
| **UI Framework** | Jetpack Compose + Material Design 3 |
| **Navigation** | Jetpack Navigation Compose |
| **Local Persistence** | AndroidX Room 2.7 + KSP (SQLite) |
| **Concurrency** | Kotlin Coroutines & `StateFlow` |
| **XML / Compression** | `javax.xml.parsers.SAXParser`, `GZIPInputStream` / `GZIPOutputStream` |
| **Cloud / File Access** | Android Storage Access Framework (SAF) |
| **Testing** | JUnit 4, Kotlin Coroutines Test, Robolectric |
| **Build System** | Gradle Kotlin DSL + Version Catalog (`gradle/libs.versions.toml`) |

---

## Building from Source

### Prerequisites
- **Android Studio** (Ladybug / Meerkat or newer) or Android SDK Command-Line Tools
- **JDK 17** (or compatible Gradle JVM toolchain; targets Java 11 bytecode)
- **Android SDK** with `compileSdk = 36` and `minSdk = 24`

### Clone & Build

```bash
git clone https://github.com/eozalp/Gnucash-Plus.git
cd Gnucash-Plus

# Assemble the debug APK
./gradlew :app:assembleDebug

# Assemble the R8-optimized preview APK (~2.6 MB, debug-signed)
./gradlew :app:assemblePreview
```

The compiled APKs will be generated at:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/preview/app-preview.apk`

### Release Build

To sign a release APK/AAB locally, supply your keystore credentials via environment variables:

```bash
KEYSTORE_PATH=/path/to/upload-key.jks \
STORE_PASSWORD=your_store_password \
KEY_PASSWORD=your_key_password \
./gradlew :app:assembleRelease
```

---

## Running Tests

The repository includes an extensive JVM unit & Robolectric test suite covering double-entry balance math, GnuCash XML/GZIP/QIF/CSV round-trip fidelity, canonical GUID 3-way merging, incremental exports, backup verification, and Smart Entry parsing.

```bash
# Run all local JVM & Robolectric unit tests
./gradlew :app:testDebugUnitTest
```

---

## Privacy & Data Integrity

- **Zero Telemetry:** No analytics SDKs, crash-reporting trackers, or advertising libraries are included.
- **No Mandatory Cloud Account:** Works 100% offline out of the box. External files are only accessed when explicitly selected through Android's system file picker (SAF).
- **Backup Hygiene:** Security preferences (`alvetak_security_prefs.xml`) are explicitly excluded from Android cloud backup rules (`backup_rules.xml` & `data_extraction_rules.xml`).
- **Round-Trip Verified:** Exports are written to a staged temporary file, verified for non-empty balanced output, flushed to the destination URI, and cross-checked with SHA-256 readback.

---

## Contributing

Contributions are warmly welcomed! Whether it's a bug fix, a new translation, a GnuCash XML edge case, or a UI improvement:

1. **Fork** the repository and create a feature branch (`git checkout -b feat/your-feature`).
2. **Keep accounting invariants strict:** All double-entry splits must balance (`debits == credits`), and GnuCash XML exports must remain 100% compatible with desktop GnuCash.
3. **Add unit tests:** Add regression tests in `app/src/test/java/com/example/` for parser rules, import/export formats, or sync edge cases.
4. **Verify locally:** Ensure `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest` pass cleanly.
5. **Open a Pull Request** with a clear description of the motivation and changes.

---

## Disclaimer & Trademark Notice

GnuCash Pocket Plus is an independent open-source community project designed for compatibility with the GnuCash file format. It is **not** officially affiliated with, endorsed by, or maintained by the GnuCash Development Team. "GnuCash" is a trademark of the GnuCash project.

---

## License

This project is open source. Add your preferred open-source license file (such as **GNU GPLv3** or **Apache-2.0**) to the root `LICENSE` file before publishing your first release.
