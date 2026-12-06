# TODO — Hisab Sathi (हिसाब साथी)

Nepal-first backlog. Upstream PennyWise leftovers (Indian banks, merchant logos) have been removed — do not re-add non-Nepali items here.

## Banks (core scope)
Full list with priorities: `docs/BANK_SUPPORT.md` → "Roadmap: every Nepali money institution". Every parser needs real, masked SMS samples first.

- [x] P1 commercial banks: Global IME, NIC Asia, NIMB, Prabhu, Nepal Bank Ltd (from public samples; collect ATM/POS/transfer samples from users)
- [ ] Rastriya Banijya Bank: no public SMS sample exists yet. RBB_ALERT-style messages are now kept under Unrecognized Bank Messages (`FinancialSender`), so ask users to report one
- [x] IME Pay: merged into Khalti in 2025 and the app is gone from Play; Khalti covers it. No separate parser
- [x] eSewa/Khalti app notifications: `WalletNotificationListener` (opt-in, Settings → SMS → Wallet notifications). Notification wording is unconfirmed; unread ones land in Unrecognized Bank Messages for reporting
- [x] Port upstream PennyWise parsers with fixtures: Citizens, Machhapuchchhre, Standard Chartered Nepal, Nepal SBI, Prime, Lumbini Bikas, Manjushree Finance
- [ ] P1 development bank: Muktinath Bikas: **needs sample** (no public alert found on the web, GitHub or the Reddit archive, Dec 2026)
- [x] Kumari Bank: parser from a real alert posted on r/technepal (credit only; sender ID unconfirmed)
- [ ] P2 commercial banks: Sanima, ADBL: **needs sample** (none public); get a full real Standard Chartered Nepal alert (upstream samples look shortened)
- [ ] P2 wallets: Prabhu Pay, Namaste Pay, CellPay: **needs sample** (none public)
- [x] `EverestBankParser.canHandle()` no longer accepts bare numeric senders
- [ ] Credit card transaction handling (base parser already reads card type / due date / min-due / available limit — wire real Nepali card SMS formats)
- [x] Add chart for existing bank support and templates: `docs/BANK_SUPPORT.md` → Support chart, README, and Settings → SMS → Supported banks & wallets, all from `BankSupport.kt` (checked by `BankSupportTest`)

## Parsing & Data Integrity
- [x] Fix transaction hash collision issue: the ID now includes reference, account, balance, merchant and a hash of the full SMS (`ParsedTransaction.generateTransactionId`, legacy hash kept for old rows)
- [x] Cleanup deleted hashes older than 6 months: after each completed scan, deleted rows dated before both 6 months ago and the full scan window are purged (`DeletedTransactionRetention`); newer ones keep their hash so rescans can't bring them back
- [x] Bulk delete: long-press a transaction to multi-select, Select all, confirm, Undo from the snackbar. Soft delete keeps the hashes so rescans skip those SMS; ID lists are batched under SQLite's 999-variable limit
- [x] Full rescan option in Settings → SMS: re-reads the scan window without deleting anything (saved and deleted transactions are skipped by hash), shows progress, cancel is safe (the scan marker only moves after a complete scan)

## Smart SMS Scanning
- [x] Test with week-old unscanned messages (`SmsScanWindowTest`). Gap fixed: an SMS dated more than 3 days back that reaches the inbox after the last scan (restored from a backup, delivered late) is now read too, via the highest SMS row ID already scanned

## AI
- [x] BYOK (bring-your-own-key) as an alternative to the on-device MediaPipe model: Settings → AI Models → Use your own API key (OpenAI-compatible or Anthropic). Off by default, chat only, disclosure names the host and lists what is sent, key in Android Keystore, "Cloud: <provider>" badge in chat
