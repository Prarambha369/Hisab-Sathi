# Bank SMS Support Matrix — Hisab Sathi (हिसाब साथी)

> **Nepal-exclusive.** All parsers live in
> `parser-core/src/main/kotlin/com/prarambha/parser/core/bank/` and output **NPR**.
> This matrix is derived from the parser implementations, not assumptions.

## Support chart

Status of every institution, with the alert shapes (templates) each parser reads. `<amt>`, `<acct>` and so on are placeholders, and `a|b` means either word. The same list is in the app under **Settings → SMS → Supported banks & wallets**, and comes from `parser-core/.../bank/BankSupport.kt`. `BankSupportTest` fails if a parser or an entry is missing from this chart.

| Status | Meaning |
|---|---|
| ✅ Verified | Built and tested on real, masked alerts |
| 🟡 Partial | Real alerts, but only some transaction types, or the sender ID or sample source is unconfirmed |
| ⚪ Generic | Reads common alert wording; no real alert on file yet |
| ⏳ Needs sample | Not supported yet: waiting for a real SMS |

<!-- support-chart:start -->
| Institution | Type | Status | Sender | Template(s) |
|---|---|---|---|---|
| eSewa | Wallet | ⚪ Generic | `ESEWA_ALERT` | `Payment Successful! You have paid NPR <amt> to <merchant>. Transaction ID: <id>`; most payments come as app notifications |
| Khalti | Wallet | ⚪ Generic | `KHALTI_ALERT` | `Payment Successful! You have paid NPR <amt> to <merchant>. Transaction ID: <id>`; covers IME Pay |
| Prabhu Pay | Wallet | ⏳ Needs sample | unknown | none yet: no public sample found (web, GitHub, Reddit archive); report one from Unrecognized Bank Messages |
| Namaste Pay | Wallet | ⏳ Needs sample | unknown | none yet: no public sample found (web, GitHub, Reddit archive); report one from Unrecognized Bank Messages |
| CellPay | Wallet | ⏳ Needs sample | unknown | none yet: no public sample found (web, GitHub, Reddit archive); report one from Unrecognized Bank Messages |
| Nabil Bank | Commercial | ⚪ Generic | `NABIL_ALERT` | `your A/C XXXX<last4> has been debited\|credited by NPR <amt> on <date>. Available Bal: NPR <bal>` |
| NMB Bank | Commercial | 🟡 Partial | `NMB_ALERT` | `A/C <acct> withdrawn NPR <amt> on <date>` · `Fund transfer of NPR <amt> to A/C <acct> was successful` |
| Everest Bank | Commercial | ✅ Verified | `EBL_ALERT` | `Your A/c ###<n> is debited\|credited by NPR <amt> For: <remarks>. Never Share Password/OTP With Anyone` |
| Laxmi Sunrise Bank | Commercial | 🟡 Partial | `LAXMI_ALERT` | `Your #<acct> has been debited\|credited by NPR <amt> on <dd/mm/yy>. Remarks:<remarks> -Laxmi Sunrise` |
| Siddhartha Bank | Commercial | 🟡 Partial | `SBL_ALERT` | `AC ###XXXX<last4>, NPR <amt> withdrawn\|deposited on <date> <time> for <remarks>` |
| Himalayan Bank | Commercial | ⚪ Generic | `HBL_ALERT` | `your A/C XXXX<last4> has been debited\|credited by NPR <amt> on <date>` |
| NIC Asia Bank | Commercial | ✅ Verified | `NICA_ALERT` | `Your <acct> has been Debited\|Credited by NPR <amt> on <date> <time>, Remarks: <remarks>` · QR: `Rs. <amt> received from <mobile> for RRN:<rrn>` |
| Global IME Bank | Commercial | ✅ Verified | `GBIME_ALERT` | `Your account ##<n> is credited\|debited by NPR <amt> on <date> <time> by:<remarks>` · `Payment successful to <merchant> with amount <amt> … Txn ID : <id>` |
| Prabhu Bank | Commercial | 🟡 Partial | `PRBU_ALERT` | `NPR <amt> has been deposited in your A/C <acct> on <date> <time>. Rmk: <remarks>` (deposit only seen) |
| Nepal Bank | Commercial | ✅ Verified | `NBL_Alert` | `Dear <name>,##<n> credited\|debited NPR <amt> <date> <time>,<ref>` |
| Nepal Investment Mega Bank | Commercial | 🟡 Partial | `*NIMB*` (unconfirmed) | `AC#<acct> Dr\|Cr by NPR <amt> on <ddMonyy> <time> - <remarks>` |
| Citizens Bank International | Commercial | ✅ Verified | `CTZN_ALERT` | `###<n> is debited\|credited by NPR <amt> on <date>, Remarks: <remarks> Av Bal: <bal>` |
| Machhapuchchhre Bank | Commercial | ✅ Verified | `MBL_ALERT` | `NPR <amt> Withdrawn from\|Deposited in your A/C ###<n> on <date> Remarks: <remarks> Available Bal: <bal>` |
| Standard Chartered Bank Nepal | Commercial | 🟡 Partial | `SC_ALERT` | `NPR <amt> has been debited from\|deposited into your account <n>.` (samples look shortened) |
| Nepal SBI Bank | Commercial | ✅ Verified | `NSBI_ALERT` | `Your A/c XX<n> Debited\|Credited by NPR <amt> on <date> <time>,Ref: <ref>. -NSBI` |
| Prime Commercial Bank | Commercial | ✅ Verified | `PRIME_ALERT` | `NPR <amt> is withdrawn from\|deposited in A/C XXX#<n> on <date> <time>. Rmk: <remarks>. Good Baln: NPR <bal>` |
| Kumari Bank | Commercial | 🟡 Partial | `*KUMARI*` (unconfirmed) | `A/C <acct> Credited\|Debited by NPR <amt> on <dd/mm/yyyy> <time>, <counterparty> Kumari Bank` (credit only seen) |
| Rastriya Banijya Bank | Commercial | ⏳ Needs sample | `RBB_ALERT`? | none yet; kept under Unrecognized Bank Messages so users can report one |
| Sanima Bank | Commercial | ⏳ Needs sample | unknown | none yet: no public sample found (web, GitHub, Reddit archive); report one from Unrecognized Bank Messages |
| Agricultural Development Bank | Commercial | ⏳ Needs sample | unknown | none yet: no public sample found (web, GitHub, Reddit archive); report one from Unrecognized Bank Messages |
| Muktinath Bikas Bank | Development | ⏳ Needs sample | unknown | none yet: no public sample found (web, GitHub, Reddit archive); report one from Unrecognized Bank Messages |
| Lumbini Bikas Bank | Development | ✅ Verified | `LBBL_SMART` | `NPR <amt> has been withdrawn from\|deposited in your A/C <acct> on <date> <time>. Remarks: <remarks>;<txn id>` |
| Manjushree Finance | Finance | 🟡 Partial | `MFL_ALERT` | `Your A/C ##<acct>, has been debited by NPR <amt> on <date> <time>,Remarks:<remarks>` (debit only seen) |
<!-- support-chart:end -->

Totals: 21 supported (9 verified, 8 partial, 4 generic), 7 waiting on a sample. Credit-card alerts aren't wired yet for any bank (see `TODO.md`).

## Supported Institutions (21)

### Digital Wallets

| Institution | Parser | Amount | Debit/Credit | Merchant | Account Last-4 | Reference | Notes |
|---|---|---|---|---|---|---|---|
| **eSewa** | `EsewaParser.kt` | ✅ | ✅ (expense/income) | ✅ | ✅ | ✅ | Wallet balance SMS filtered; transaction keywords like paid/received |
| **Khalti** | `KhaltiParser.kt` | ✅ | ✅ (expense/income) | ✅ | ✅ | ✅ | Khalti Digital sender IDs + DLT pattern |

### Commercial Banks

| Institution | Parser | Amount | Debit/Credit | Merchant | Account Last-4 | Reference | Notes |
|---|---|---|---|---|---|---|---|
| **Nabil Bank** | `NabilBankParser.kt` | ✅ | ✅ | ✅ | ✅ | ✅ | ⚠️ See guard note below |
| **NMB Bank** | `NMBBankParser.kt` | ✅ | ✅ | ✅ | ✅ | ✅ | Matches `NMB` senders but excludes `NIMB` (Nepal Investment Mega Bank) |
| **Everest Bank** | `EverestBankParser.kt` | ✅ | ✅ | ✅ | ✅ | ✅ | Real alerts come from `EBL_ALERT`; bare numeric senders are no longer accepted |
| **Laxmi Sunrise Bank** | `LaxmiBankParser.kt` | ✅ | ✅ | ✅ | ✅ | ✅ | LAXMI sender family + DLT pattern |
| **Siddhartha Bank** | `SiddharthaBankParser.kt` | ✅ | ✅ | ✅ | ✅ | ✅ | Matches SBL/SIDDHARTHA senders |
| **Himalayan Bank** | `HimalayanBankParser.kt` | ✅ | ✅ | ✅ | ✅* | ✅* | Overrides amount and merchant; account and reference use the shared base patterns |
| **NIC Asia Bank** | `NicAsiaBankParser.kt` | ✅ | ✅ | ✅ | ✅ | ✅ | "has been Debited/Credited by NPR … Remarks:" and QR "received from … RRN" |
| **Global IME Bank** | `GlobalImeBankParser.kt` | ✅ | ✅ | ✅ | ✅ | ✅ | "is credited/debited by NPR … by:FonePay:IBFT:…" and "Payment successful to … Txn ID" |
| **Prabhu Bank** | `PrabhuBankParser.kt` | ✅ | ✅ (deposit seen) | ✅ | ✅ | ✅ | Only a deposit sample so far; withdrawals use the matching wording |
| **Nepal Bank Ltd** | `NepalBankParser.kt` | ✅ | ✅ | ✅ (VISA) | ✅ | ✅ | Format from upstream PennyWise fixtures |
| **Nepal Investment Mega Bank** | `NimbBankParser.kt` | ✅ | ✅ (Dr/Cr) | — | ✅ | ✅ | One user-reported sample; sender ID unconfirmed (any `*NIMB*`/`*NIBL*`) |
| **Citizens Bank International** | `CitizensBankParser.kt` | ✅ | ✅ | ✅ (ATM/VISA/remarks) | ✅ | ✅ | "###4041 is debited/credited by NPR … Remarks: … Av Bal:"; balance read |
| **Machhapuchchhre Bank** | `MachhapuchchhreBankParser.kt` | ✅ | ✅ | ✅ | ✅ | — | "NPR … Withdrawn from / Deposited in your A/C … Remarks: … Available Bal:"; the bank truncates remarks |
| **Standard Chartered Bank Nepal** | `StandardCharteredNepalParser.kt` | ✅ | ✅ | ✅ (ATM) | ✅ | — | Upstream samples are short and of unknown origin; format unconfirmed |
| **Nepal SBI Bank** | `NepalSbiBankParser.kt` | ✅ | ✅ | ✅ (named `Ref:`) | ✅ | ✅ (numeric `Ref:`) | No balance in the alert |
| **Prime Commercial Bank** | `PrimeCommercialBankParser.kt` | ✅ | ✅ | ✅ (`Rmk:`) | ✅ | — | "Good Baln: NPR …" read as balance; no transaction ID in the alert |
| **Kumari Bank** | `KumariBankParser.kt` | ✅ | ✅ (credit seen) | ✅ (counterparty) | ✅ | — | "A/C 0#1234 Credited by NPR … on … , <name> Kumari Bank" from r/technepal; sender ID unconfirmed (`*KUMARI*`, `KBL_*`) |

### Development banks and finance companies

| Institution | Parser | Amount | Debit/Credit | Merchant | Account Last-4 | Reference | Notes |
|---|---|---|---|---|---|---|---|
| **Lumbini Bikas Bank** | `LumbiniBikasBankParser.kt` | ✅ | ✅ | ✅ | ✅ | ✅ | "Remarks: <text>;<txn id>" |
| **Manjushree Finance** | `ManjushreeFinanceParser.kt` | ✅ | ✅ (debit seen) | ✅ (IBFT transfer) | ✅ | ✅ | Only one debit sample |

Samples for NIC Asia, Global IME, Prabhu, Nepal Bank and NIMB come from real, already-masked alerts published in open-source Nepali trackers (charitraa/Hisab, yonkorabi1/Personal-Expense-Tracker, upstream PennyWise tests and issue #206). Citizens, Machhapuchchhre, Standard Chartered Nepal, Nepal SBI, Prime Commercial, Lumbini Bikas and Manjushree Finance were ported from upstream PennyWise; their test messages are the anonymised samples from its parser-core tests (`PortedNepaliBankParsersTest.kt`). Each needs more samples (ATM, POS, transfers) from real users.

`*` handled by the shared base-class patterns in `BankParser.kt`
(`CompiledPatterns.Account` / `CompiledPatterns.Reference` / `CompiledPatterns.Balance`).

### Sender IDs (from `canHandle()`)

| Institution | Sender IDs |
|---|---|
| eSewa | `ESEWA_ALERT`, `ESEWA`, `*ESEWALIMITED*`, `XX-ESEWA-X` (DLT) |
| Khalti | `KHALTI_ALERT`, `KHALTI`, `*KHALTIDIGITAL*`, `XX-KHALTI-X` (DLT) |
| Nabil Bank | `NABIL_ALERT`, `NABIL`, `*NABILBANK*`, `XX-NABIL-X` (DLT) |
| NMB Bank | `NMB_ALERT`, `NMBBANK`, `*NMB*` except `*NIMB*` |
| Everest Bank | `EBL_ALERT` (seen), `EVEREST`, `*EVERESTBANK*`, `*EBL*`, `UJJ SH`, `CWRD`, `XX-EVEREST-X` |
| Laxmi Sunrise | `LAXMI_ALERT`, `*LAXMI*`, `*LAXMISUNRISE*`, `XX-LAXMI-X` |
| Siddhartha Bank | `SBL_ALERT`, `*SBL*`, `*SIDDHARTHA*` |
| Himalayan Bank | `HBL_ALERT`, `HBL`, `*HIMALAYANBANK*`, `XX-HBL-X` (DLT) |
| NIC Asia Bank | `NICA_ALERT` (seen), `NIC_ALERT`, `NIC_ASIA`, `*NICASIA*` |
| Global IME Bank | `GBIME_ALERT` (seen), `GIBL_ALERT`, `*GLOBALIME*` |
| Prabhu Bank | `PRBU_ALERT` (seen), `PRABHU_BANK`, `*PRABHUBANK*` |
| Nepal Bank Ltd | `NBL_Alert` (seen) |
| NIMB | `*NIMB*`, `*NIBL*` (unconfirmed) |
| Citizens Bank International | `CTZN_ALERT` (seen), `*CITIZENSBANK*` |
| Machhapuchchhre Bank | `MBL_ALERT` (seen), `*MACHHAPUCHCHHRE*` |
| Standard Chartered Nepal | `SC_ALERT` (seen) |
| Nepal SBI Bank | `NSBI_ALERT` (seen) |
| Kumari Bank | `*KUMARI*`, `KBL_*` (unconfirmed) |
| Prime Commercial Bank | `PCBLNPKA`, `PRIME_ALERT` (seen), `PRIME`, `XX-PRIME-ALERT`, `*PRIMEBANK*`, `*PRIMECOMMERCIAL*` (not `PRIMELIFE` etc.) |
| Lumbini Bikas Bank | `LBBL_SMART` (seen), `*LUMBINIBIKAS*` |
| Manjushree Finance | `MFL_ALERT` (seen), `MFL`, `*MANJUSHREE*` |

### Universal capabilities (base class, all parsers)

- **OTP / verification-code filtering** — non-transaction SMS are never parsed
- **Card metadata** — card type, due date, minimum due, available limit (regex ready; Nepali card SMS formats on TODO)
- **Balance extraction** via `CompiledPatterns.Balance` (`NPR`, `Rs`, `रु` after Bal/Balance/Avl Bal/Available Balance)
- **Currency** — NPR on every parsed transaction

## Known Issues (tracked in `TODO.md`)

1. Credit card transaction handling is not wired per-bank yet.

## Parser Registry API

```kotlin
// Singleton (used throughout the app)
val parser = BankParserFactory.getParser(senderAddress)
val transaction: ParsedTransaction? = parser?.parse(smsBody, senderAddress, timestamp)

// Injectable registry (recommended for DI / testing)
val registry = BankParserRegistry.default()
```

Parse order in `BankParserFactory` (first match wins):
`Esewa → Khalti → Nabil → NMB → Everest → Laxmi Sunrise → Siddhartha → Himalayan → NIC Asia → Global IME → Prabhu → Nepal Bank → NIMB → Citizens → Machhapuchchhre → Standard Chartered Nepal → Nepal SBI → Prime Commercial → Kumari → Lumbini Bikas → Manjushree Finance`

## Roadmap: every Nepali money institution

The full list of institutions a Nepali user's money might move through, so parser work can be planned. The list follows Nepal Rastra Bank's license classes as of mid-2025. Mergers change it often, so check NRB's list of licensed institutions (nrb.org.np) before starting one, and update this table when a merger happens.

**How to add one:** a parser needs real SMS samples. Collect 3–5 transaction SMS per institution (debit, credit, ATM/QR if possible) with account numbers and names masked. File them with the [Bank Support Request template](https://github.com/Prarambha369/Hisab-Sathi/issues/new?template=3-bank_support_request.yml), then follow `docs/CONTRIBUTING_BANK_PARSERS.md` and `docs/parser-test-standards.md`. Never write a parser from a guessed SMS format. Until a parser exists, users can teach the app a message's shape from **Settings → Unrecognized SMS**.

Status: ✅ supported · ⬜ not started (needs SMS samples)

Priority: **P1** large customer base, build next · **P2** worth adding · **P3** rarely sends transaction SMS

### Commercial banks (NRB class A, 20)

| Institution | Ownership | Status | Priority | Notes |
|---|---|---|---|---|
| Nabil Bank | Private | ✅ | — | |
| NMB Bank | Private | ✅ | — | |
| Himalayan Bank | Private | ✅ | — | Merged with Civil Bank |
| Laxmi Sunrise Bank | Private | ✅ | — | Laxmi + Sunrise merger |
| Siddhartha Bank | Private | ✅ | — | |
| Everest Bank | Private | ✅ | — | |
| Global IME Bank | Private | ✅ | — | One of the largest by customers |
| NIC Asia Bank | Private | ✅ | — | |
| Nepal Investment Mega Bank (NIMB) | Private | ✅ | — | One sample; needs more and the real sender ID |
| Prabhu Bank | Private | ✅ | — | Deposits only so far |
| Nepal Bank Ltd (NBL) | State | ✅ | — | Oldest bank, very large customer base |
| Rastriya Banijya Bank (RBB) | State | ⬜ | P1 | Largest state bank; no public SMS sample found (Dec 2026) |
| Kumari Bank | Private | 🟡 | P2 | One real credit (r/technepal) |
| Prime Commercial Bank | Private | ✅ | — | Two upstream samples |
| Sanima Bank | Private | ⬜ | P2 | Needs sample |
| Machhapuchchhre Bank | Private | ✅ | — | Two upstream samples |
| Citizens Bank International | Private | ✅ | — | Three upstream samples |
| Agricultural Development Bank (ADBL) | State | ⬜ | P2 | Needs sample |
| Nepal SBI Bank | Joint venture | ✅ | — | Two upstream samples |
| Standard Chartered Bank Nepal | Foreign JV | ✅ | — | Upstream samples look shortened; needs a full real alert |

### Development banks (NRB class B, about 17; verify against NRB)

✅ Lumbini Bikas Bank (two upstream samples). All others ⬜, P2 unless noted: Jyoti Bikas Bank, Garima Bikas Bank, Muktinath Bikas Bank (P1 within this class, the largest; needs sample), Shine Resunga Development Bank, Kamana Sewa Bikas Bank, Mahalaxmi Bikas Bank, Shangrila Development Bank, Excel Development Bank, Miteri Development Bank, Narayani Development Bank, Karnali Development Bank, Sindhu Bikas Bank, Green Development Bank, Salapa Bikas Bank, Saptakoshi Development Bank, Corporate Development Bank.

### Finance companies (NRB class C, about 17; verify against NRB)

✅ Manjushree Finance (one upstream sample). All others ⬜, P3: ICFC Finance, Goodwill Finance, Guheshwori Merchant Banking & Finance, Gurkhas Finance, Pokhara Finance, Progressive Finance, Reliance Finance, Samriddhi Finance, Shree Investment & Finance, Central Finance, Best Finance, Janaki Finance, Multipurpose Finance, Nepal Finance, Nepal Share Markets & Finance, Capital Merchant Banking & Finance.

### Microfinance (NRB class D, about 50)

P3. Most members don't receive SMS alerts. If samples appear, start with the largest: Nirdhan Utthan, Chhimek, Swabalamban, Deprosc, Forward, Sana Kisan Bikas and NMB Laghubitta.

### Digital wallets and payment apps (NRB-licensed PSPs)

| Institution | Status | Priority | Notes |
|---|---|---|---|
| eSewa | ✅ | — | |
| Khalti | ✅ | — | |
| IME Pay | ⬜ | P2 | Merged into Khalti ("IME by Khalti", July 2025); no public SMS sample found |
| Prabhu Pay | ⬜ | P2 | Needs sample |
| Namaste Pay (Nepal Telecom) | ⬜ | P2 | Needs sample |
| CellPay | ⬜ | P2 | Needs sample |
| MyPay | ⬜ | P3 | |
| QPay | ⬜ | P3 | |
| Hamro Pay | ⬜ | P3 | |

### Payment networks (no parser needed; recognise them in SMS text)

These move money between banks and appear in remarks and merchant fields rather than as SMS senders. Treat them as merchant or transfer keywords, not as accounts: ConnectIPS / NCHL (bank transfers), Fonepay (QR, run by F1Soft), NepalPay QR (national QR standard), NPS (Nepal Payment Solution) and SCT (Smart Choice Technologies) card/ATM switches, and Visa / Mastercard / UnionPay.

### Remittance (P2, credits only)

IME Ltd, Prabhu Money Transfer, City Express, Himal Remit; Western Union and MoneyGram through local agents. Most arrive as a credit SMS from the receiving bank, so bank parsers cover them first; a dedicated parser only helps for cash-pickup alerts.

### Other money flows (categorisation, not parsers)

Already handled by `CategoryMapping` keywords rather than parsers:
- **Insurance:** Nepal Life, National Life, LIC Nepal, MetLife, Sanima Life, Himalayan Life, Shikhar, Sagarmatha Lumbini, NECO.
- **Investment:** NEPSE, CDSC/MeroShare, bank capital arms (Nabil Invest, NIBL Ace, NMB Capital, Global IME Capital).
- **Utilities and telecom:** NEA, KUKL, NTC, Ncell, WorldLink, Vianet, DishHome.
- **Cooperatives:** thousands of saving & credit cooperatives, mostly without SMS alerts; out of scope unless samples arrive.
