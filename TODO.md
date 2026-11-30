# TODO — Hisab Sathi (हिसाब साथी)

Nepal-first backlog. Upstream PennyWise leftovers (Indian banks, merchant logos) have been removed — do not re-add non-Nepali items here.

## Banks (core scope)
Full list with priorities: `docs/BANK_SUPPORT.md` → "Roadmap: every Nepali money institution". Every parser needs real, masked SMS samples first.

- [x] P1 commercial banks: Global IME, NIC Asia, NIMB, Prabhu, Nepal Bank Ltd (from public samples; collect ATM/POS/transfer samples from users)
- [ ] Rastriya Banijya Bank: no public SMS sample exists yet
- [ ] IME Pay: merged into Khalti in 2025; no public SMS sample. eSewa/Khalti customer payments arrive as app notifications, so consider a NotificationListener path
- [ ] Port upstream PennyWise parsers with fixtures: Citizens, Machhapuchchhre, Standard Chartered Nepal, Nepal SBI, Prime, Lumbini Bikas, Manjushree Finance
- [ ] P1 development bank: Muktinath Bikas
- [ ] P2 commercial banks: Kumari, Prime Commercial, Sanima, Machhapuchchhre, Citizens, ADBL, Nepal SBI, Standard Chartered Nepal
- [ ] P2 wallets: Prabhu Pay, Namaste Pay, CellPay
- [x] `EverestBankParser.canHandle()` no longer accepts bare numeric senders
- [ ] Credit card transaction handling (base parser already reads card type / due date / min-due / available limit — wire real Nepali card SMS formats)
- [ ] Add chart for existing bank support and templates

## Parsing & Data Integrity
- [x] Fix transaction hash collision issue: the ID now includes reference, account, balance, merchant and a hash of the full SMS (`ParsedTransaction.generateTransactionId`, legacy hash kept for old rows)
- [ ] Cleanup deleted hashes older than 6 months
- [ ] Bulk delete feature
- [ ] Full rescan option in settings

## Smart SMS Scanning
- [ ] Test with week-old unscanned messages (workers do first scan ≈ 3 months, then incremental last-3-day scans)

## AI
- [ ] BYOK (bring-your-own-key) as an alternative to the on-device MediaPipe model
