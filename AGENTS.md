# AGENTS.md — Hisab-Sathi (हिसाब साथी)

> **Pre-Beta Build Agent Guidelines** • v2.1.61 • Android APK • Nepal-Exclusive

---

## Purpose

This document guides AI agents in maintaining, building, and extending **Hisab-Sathi**, a privacy-first, on-device AI expense tracker for Nepal. All instructions prioritize **pre-beta APK readiness** for Android installation.

---

## Project Snapshot

| Field | Value |
|---|---|
| **Version** | `2.1.61` (versionCode: `94`) |
| **Package** | `com.prarambha.hisabsathi` |
| **Min SDK** | 26 (Android 8.0) |
| **Target SDK** | 36 |
| **Build System** | Gradle 8.13.2 + Kotlin DSL |
| **Language** | Kotlin 2.3.0 |
| **License** | GPL-3.0 |

---

## Tech Stack (Verified Against Build Files)

### Core Dependencies (`gradle/libs.versions.toml`)
```toml
[versions]
agp = "8.13.2"
kotlin = "2.3.0"
hiltAndroid = "2.58"
roomVersion = "2.8.4"
composeBom = "2026.03.01"
tasksGenai = "0.10.29"  # MediaPipe Tasks GenAI
```

### Architecture
- **Pattern**: MVVM + Clean Architecture (Data/Domain/Presentation)
- **UI**: Jetpack Compose + Material 3 (Dynamic Color)
- **DI**: Hilt 2.58
- **Database**: Room 2.8.4 with KSP 2.3.0
- **AI/ML**: MediaPipe Tasks GenAI (Qwen 2.5 on-device)
- **Background**: WorkManager 2.11.0

### Modules

| Module | Purpose | Constraints |
|---|---|---|
| `:app` | Android application | Full Android APIs |
| `:parser-core` | SMS parsing logic | **Pure Kotlin/JVM only** — NO Android dependencies |

---

## Supported Financial Institutions (Nepal-Only)

**21 parsers actively maintained in `parser-core/src/main/kotlin/com/prarambha/parser/core/bank/`:**

### Digital Wallets
- `EsewaParser.kt` — eSewa
- `KhaltiParser.kt` — Khalti

### Commercial Banks
- `NabilBankParser.kt` — Nabil Bank
- `NMBBankParser.kt` — NMB Bank
- `HimalayanBankParser.kt` — Himalayan Bank
- `LaxmiBankParser.kt` — Laxmi Sunrise Bank
- `SiddharthaBankParser.kt` — Siddhartha Bank
- `EverestBankParser.kt` — Everest Bank
- `NicAsiaBankParser.kt` — NIC Asia Bank
- `GlobalImeBankParser.kt` — Global IME Bank
- `PrabhuBankParser.kt` — Prabhu Bank
- `NepalBankParser.kt` — Nepal Bank Ltd
- `NimbBankParser.kt` — Nepal Investment Mega Bank (sender ID unconfirmed)
- `CitizensBankParser.kt` — Citizens Bank International
- `MachhapuchchhreBankParser.kt` — Machhapuchchhre Bank
- `StandardCharteredNepalParser.kt` — Standard Chartered Bank Nepal (format unconfirmed)
- `NepalSbiBankParser.kt` — Nepal SBI Bank
- `PrimeCommercialBankParser.kt` — Prime Commercial Bank
- `KumariBankParser.kt` — Kumari Bank (sender ID unconfirmed)

### Development Banks & Finance Companies
- `LumbiniBikasBankParser.kt` — Lumbini Bikas Bank
- `ManjushreeFinanceParser.kt` — Manjushree Finance

Shared amount/account/remarks helpers live in `NepaliSms.kt`. Parser tests must be `@TestFactory` methods returning `ParserTestUtils.runTestSuite(...)`: a plain `@Test` silently runs nothing. Samples must come from real alerts (cite the source in the parser KDoc). Every institution also needs an entry in `BankSupport.kt` (status, templates) and a row in the `docs/BANK_SUPPORT.md` support chart; `BankSupportTest` enforces both. Institutions with no public sample are listed there as "Needs sample" instead of getting a parser.

> ⚠️ **Do not add non-Nepali bank parsers**. The project scope is exclusively Nepal-focused with NPR currency support.

---

## Pre-Beta APK Build Instructions

### Prerequisites
```bash
# JDK Requirements
- Compile target: JVM 11 (see app/build.gradle.kts compileOptions)
- CI/Runner environment: JDK 17 (GitHub Actions workflow)

# Android SDK
- Compile SDK: 36
- Build Tools: 36.0.0+
- Min SDK: 26

# Environment Setup
echo "RELEASE_STORE_FILE=path/to/keystore.jks" >> local.properties
# Add remaining signing properties as needed
```

### Build Commands
```bash
# Clean build (recommended before release)
./gradlew clean

# Debug APK (for testing)
./gradlew assembleDebug

# Standard Release APK (universal, includes all ABIs)
./gradlew assembleStandardRelease

# F-Droid Release APK (ARM-only, no Google dependencies)
./gradlew assembleFdroidRelease

# Verify build outputs
ls app/build/outputs/apk/*/release/
```

### Output Locations
```
app/build/outputs/apk/
├── standard/release/app-standard-release.apk    # Universal release
├── fdroid/release/app-fdroid-release.apk        # ARM-only, F-Droid compatible
└── debug/app-debug.apk                          # Debug build
```

---

## Dependency Management Rules

1. **Single Source of Truth**: All versions defined in `gradle/libs.versions.toml`
2. **KSP Compatibility**: `com.google.devtools.ksp` version must match Kotlin version (`2.3.0`)
3. **Hilt Consistency**: Use `2.58` for both `hilt-android` and `hilt-android-compiler`
4. **Room Schema**: Export schemas to `app/schemas/` via KSP args:
   ```kotlin
   ksp {
       arg("room.schemaLocation", "$projectDir/schemas")
       arg("room.incremental", "true")
   }
   ```
5. **Conflict Resolution**: Prefer TOML-defined versions; document overrides in comments

---

## Module-Specific Guidelines

### `:parser-core` (Pure Kotlin/JVM)
```kotlin
// Allowed
import com.prarambha.parser.core.BankParser
import java.math.BigDecimal
import java.time.Instant

// Forbidden (Android-only APIs)
import android.content.Context
import androidx.room.*
```

**Adding a New Nepali Bank Parser:**
1. Create `parser-core/src/main/kotlin/com/prarambha/parser/core/bank/{BankName}Parser.kt`
2. Extend `BankParser` abstract class
3. Override `canHandle()`, `parse()`, and extraction helpers
4. Register in `BankParserFactory.parsers` list
5. Add tests using `ParserTestUtils` in `parser-core/src/test/`

### `:app` (Android Application)
- **Package**: `com.prarambha.hisabsathi`
- **Flavors**:
  - `standard`: Includes Google Play Services (in-app updates, reviews)
  - `fdroid`: Stripped of proprietary dependencies, ARM-only ABI
- **Permissions**: `READ_SMS` (runtime, with clear user justification)
- **Currency**: NPR is the base currency. Use `Constants.DEFAULT_CURRENCY` for every default or fallback, never a literal code. Format NPR with `CurrencyFormatter.formatNpr` (`रु 1,23,456`). Other currencies stay selectable for foreign-currency transactions only.
- **Fiscal year**: "Current FY" starts on Shrawan 1, which `nepalFiscalYearStart()` in `presentation/common/Filters.kt` approximates as 16 July.
- **Nepal-only content**: sample data, seed subcategories, placeholders, rule templates, `CategoryMapping` keywords and `BrandIcons` must use Nepali institutions and merchants. Remove India or other upstream leftovers when you find them; don't flag them as open questions.
- **Wallet notifications**: `service/WalletNotificationListener` reads only the packages in `domain/wallet/WalletNotifications.PACKAGES` (eSewa `com.f1soft.esewa`, Khalti `com.khalti`), opt-in via Settings → SMS. It feeds the existing parsers with the wallet's sender ID and skips payments already saved from the SMS (same amount, type and bank within 15 min).
- **Unrecognized messages**: `core/FinancialSender` decides which unparsed SMS are kept for reporting (alphanumeric IDs and 4-6 digit short codes; never phone numbers or telecom operators). Keep it Nepal-specific. The SMS parsing issue form's institution dropdown must list every entry of `GitHubIssues.FORM_INSTITUTIONS`.
- **On-device AI models**: the downloadable catalog lives in `data/model/AiModel.kt` (`AiModelCatalog`); device labels come from `ModelAdvisor.rate()`. Only add MediaPipe `.task` files that download without a Hugging Face login: check with `curl -sI -r 0-15 -L <url>` (206 = OK, 401 = gated, e.g. Gemma). `.litertlm` files (Qwen 3) need LiteRT-LM and won't load. Set `sizeBytes` from the `x-linked-size` header and `contextTokens` from the file's `ekvN`. Never rename `qwen2.5-1.5b-instruct.task`: existing installs already have it.
- **Database**: version 50. Changing a `@ColumnInfo(defaultValue = …)` changes the schema, so add an `AutoMigration` and commit the new `app/schemas/.../<n>.json`. Never edit older schema JSONs. KSP writes that JSON during a build; since local builds aren't run, download it from the `room-schemas` artifact of the Tests workflow and commit it. New backup lists must be nullable in `BackupModels` (Gson ignores Kotlin defaults).
- **IRD Bill Prize** (`presentation/ui/features/irdprize/`, `domain/irdprize/`, `data/irdprize/`, table `ird_bills`): tracker for IRD's Taxpayer Incentive Gift Programme. Bill photos are read on the phone: Tesseract (`data/irdprize/BillTextRecognizer.kt`, both flavors, `cz.adaptech.tesseract4android` from JitPack, eng+nep tessdata_fast downloaded once on first scan), then `BillTextParser`, then the optional on-device LLM (`BillAiPrompt`, answers kept only if they appear in the OCR text). Enrollment happens in an in-app WebView of the official portal (`IrdPortalScreen`): `IrdPortal.fillScript` fills the named text fields (`bill_number`, `seller_pan_no`, `billed_total_amount`, `name`, `mobile_number`, `address`) and sets the bill date through the portal's own date-picker `onChange` (the picker has no named input; if it can't be found the banner asks the user to set it), the user solves Turnstile and submits, and the coupon is read back from the portal's `receipt_prize_public_history_v1` localStorage. The portal shows one form at a time and the enroll and claim forms share field names, so each fill waits for a field only its form has (`PortalForm`: `bill_number` / `prize_coupon_number`); the claim form only opens from Claim on a coupon in the portal's Winner list. Validation mirrors the portal: amount at least NPR 100, PAN 9 digits, bill no. `[0-9A-Za-z./_-]{1,40}`, 12-digit coupon, manual enrollment cash only, purchases from Shrawan 1 2083 (2026-07-17). BS dates use `NepaliDate` (BS 2000-2090). Pure-Kotlin domain tests can be run without Gradle by compiling with the cached `kotlin-compiler-embeddable` jar. Prize amounts and draw dates change, so don't hard-code them.

---

## Common Build Issues & Fixes

### KSP/Hilt Symbol Resolution Errors
```bash
./gradlew clean
./gradlew kspDebugKotlin --refresh-dependencies
./gradlew build --no-daemon
```

### Room Migration Failures
1. Verify schema version in `@Database(version = X)`
2. Ensure migration classes exist in `app/src/main/java/.../db/migration/`
3. Check `room.schemaLocation` KSP arg points to valid directory

### MediaPipe Native Library Crashes
- Confirm `abiFilters` in `app/build.gradle.kts` matches target device:
  ```kotlin
  android {
      defaultConfig {
          ndk {
              abiFilters += listOf("armeabi-v7a", "arm64-v8a")
          }
      }
  }
  ```
- For universal APKs: `isUniversalApk = true` in `splits.abi`

### Signing Configuration Missing
- If `local.properties` lacks signing keys, build falls back to debug signing
- For release builds: ensure keystore path is absolute or project-relative

---

## Code Quality & Conventions

### Kotlin Style
- **Naming**: `PascalCase` for classes, `camelCase` for functions/variables
- **Null Safety**: Prefer non-nullable types; use `?.let {}` for null handling
- **Coroutines**: Use `viewModelScope.launch` in ViewModels; avoid `GlobalScope`

### Compose Guidelines
- **State Hoisting**: Lift state to ViewModel; use `StateFlow` + `collectAsStateWithLifecycle()`
- **Recomposition**: Mark stable parameters with `@Stable` or `@Immutable`
- **Theming**: Use `MaterialTheme.colorScheme` and `Typography` tokens

### Privacy & Security
- **NEVER** log raw SMS content, account numbers, or PII to Logcat in release builds
- **NEVER** transmit financial data to external servers. Two exceptions, both started by the user:
  1. The IRD Bill Prize portal view sends a bill's details to `prize.ird.gov.np` only when the user presses Submit on IRD's own form (never auto-submit, never alter its requests, never bypass its Cloudflare check).
  2. Bring-your-own-key AI chat (`data/ai/byok/`): off by default; it sends anything only after the user saves their own API key and accepts `ByokDisclosure` for that exact host (changing the host withdraws consent). It covers the AI chat only. Bill scanning, categorisation and SMS parsing always stay on-device. What it sends is built by `ByokContext`: the chat plus monthly totals, top categories, top shops and services, subscription cost and recent amounts by category. From saved data it never sends SMS text, account or card numbers, balances, phone numbers or names of people paid (transfers are left out, and merchants are named only when `CategoryMapping` recognises them as a business). What the user types is sent as written, and everything passes `ByokProtocol.redact` (phone, card and account numbers, plain or with spaces or dashes). The provider URL must pass `ByokProtocol.baseUrlProblem` (HTTPS, no user info), so the host shown in the disclosure is the one contacted. If you change what `ByokContext` sends, update `ByokDisclosure` and `ByokContextTest` in the same change. The key is encrypted with an Android Keystore AES-GCM key (`ByokKeyStore`) and never backed up (`allowBackup="false"`). Providers: any OpenAI-compatible endpoint (HTTPS only) and Anthropic's Messages API.
- Use `BuildConfig.DEBUG` guards for debug logging

---

## AI Agent Task Checklist

When assisting with this repository:

- [ ] **Verify versions** against `libs.versions.toml` before suggesting dependency changes
- [ ] **Respect modularity**: No Android APIs in `:parser-core`
- [ ] **Nepali context first**: NPR formatting, Nepali bank SMS patterns, Devanagari support
- [ ] **Build-ready output**: Always provide commands that produce installable APKs
- [ ] **Test coverage**: Suggest unit tests for new parsers using `ParserTestUtils`
- [ ] **Documentation**: Update this AGENTS.md if adding new build steps or constraints

---

## File Locations Reference

```
Hisab-Sathi/
├── AGENTS.md                          # This file (authoritative)
├── build.gradle.kts                   # Root build config
├── gradle/libs.versions.toml          # Dependency versions (single source)
├── settings.gradle.kts                # Module inclusion
├── app/
│   ├── build.gradle.kts               # App module config
│   ├── src/main/AndroidManifest.xml   # Permissions, components
│   └── src/main/java/com/prarambha/hisabsathi/
├── parser-core/
│   ├── build.gradle.kts               # Pure Kotlin/JVM config
│   └── src/main/kotlin/com/prarambha/parser/core/bank/
│       ├── BankParser.kt              # Abstract base class
│       ├── BankParserFactory.kt       # Parser registry
│       └── *.kt                       # Individual bank parsers
├── docs/
│   ├── architecture.md                # MVVM + Clean Architecture details
│   ├── design.md                      # Material 3 theming guide
│   └── parser-test-standards.md       # Parser testing guidelines
└── fastlane/metadata/android/         # Play Store/F-Droid metadata
```

---

## Versioning & Release

**Semantic Versioning (MAJOR.MINOR.PATCH):**
- `MAJOR`: Breaking architecture changes, major UI overhaul
- `MINOR`: New bank parsers, features, significant improvements
- `PATCH`: Bug fixes, dependency updates, performance tweaks

**Pre-Beta Release Checklist:**
- [ ] All parsers pass unit tests: `./gradlew :parser-core:test`
- [ ] Lint clean: `./gradlew lint`
- [ ] APK builds successfully for both flavors
- [ ] `versionName` and `versionCode` updated in `app/build.gradle.kts`
- [ ] CHANGELOG.md entry added (if maintained)

---

> **नेपालको लागि, नेपालबाट**
> Built for Nepal's financial ecosystem. All processing happens on-device. Your data never leaves your phone.

---

*Authoritative source: `gradle/libs.versions.toml` + actual parser-core implementations*
