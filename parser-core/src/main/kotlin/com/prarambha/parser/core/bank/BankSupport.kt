package com.prarambha.parser.core.bank

/**
 * What Hisab Sathi can read, per institution: one list for the app's "Supported banks" screen,
 * `docs/BANK_SUPPORT.md` and the README. `BankSupportTest` checks it covers every parser in
 * [BankParserFactory] and that the docs chart lists every entry.
 *
 * Templates are masked shapes of the alerts each parser reads (`<amt>`, `<acct>`, ...), not
 * real messages.
 */
object BankSupport {

    enum class Kind(val label: String) {
        WALLET("Wallet"),
        COMMERCIAL_BANK("Commercial bank"),
        DEVELOPMENT_BANK("Development bank"),
        FINANCE_COMPANY("Finance company"),
    }

    enum class Status(val label: String, val meaning: String) {
        VERIFIED("Verified", "Built and tested on real, masked alerts"),
        PARTIAL("Partial", "Real alerts, but only some transaction types, or the sender ID or sample source is unconfirmed"),
        GENERIC("Generic", "Reads common alert wording; no real alert on file yet"),
        NEEDS_SAMPLE("Needs sample", "Not supported yet: waiting for a real SMS"),
    }

    data class Entry(
        val name: String,
        val kind: Kind,
        val status: Status,
        val senderIds: String,
        val templates: List<String>,
        val note: String = "",
    ) {
        val isSupported: Boolean get() = status != Status.NEEDS_SAMPLE
    }

    val entries: List<Entry> = listOf(
        // Wallets
        Entry(
            "eSewa", Kind.WALLET, Status.GENERIC, "ESEWA_ALERT, ESEWA",
            listOf(
                "Payment Successful! You have paid NPR <amt> to <merchant>. Transaction ID: <id>",
                "Your eSewa wallet load of NPR <amt> was successful. Transaction ID: <id>",
            ),
            "Most eSewa payments come as app notifications (Settings → SMS → Wallet notifications)",
        ),
        Entry(
            "Khalti", Kind.WALLET, Status.GENERIC, "KHALTI_ALERT, KHALTI",
            listOf(
                "Payment Successful! You have paid NPR <amt> to <merchant>. Transaction ID: <id>",
                "NPR <amt> cashback has been credited to your Khalti wallet. Transaction ID: <id>",
            ),
            "Covers IME Pay (merged into Khalti in 2025); most payments come as app notifications",
        ),
        Entry("Prabhu Pay", Kind.WALLET, Status.NEEDS_SAMPLE, "unknown", emptyList(), NS),
        Entry("Namaste Pay", Kind.WALLET, Status.NEEDS_SAMPLE, "unknown", emptyList(), NS),
        Entry("CellPay", Kind.WALLET, Status.NEEDS_SAMPLE, "unknown", emptyList(), NS),
        // Commercial banks
        Entry(
            "Nabil Bank", Kind.COMMERCIAL_BANK, Status.GENERIC, "NABIL_ALERT, NABIL",
            listOf("Dear Customer, your A/C XXXX<last4> has been debited|credited by NPR <amt> on <date>. Available Bal: NPR <bal>"),
        ),
        Entry(
            "NMB Bank", Kind.COMMERCIAL_BANK, Status.PARTIAL, "NMB_ALERT, NMBBANK (not NIMB)",
            listOf(
                "A/C <acct> withdrawn NPR <amt> on <date>",
                "Fund transfer of NPR <amt> to A/C <acct> was successful",
            ),
            "Samples look real but their source isn't recorded",
        ),
        Entry(
            "Everest Bank", Kind.COMMERCIAL_BANK, Status.VERIFIED, "EBL_ALERT",
            listOf("Dear Customer, Your A/c ###<n> is debited|credited by NPR <amt> For: <remarks>. Never Share Password/OTP With Anyone"),
        ),
        Entry(
            "Laxmi Sunrise Bank", Kind.COMMERCIAL_BANK, Status.PARTIAL, "LAXMI_ALERT",
            listOf("Dear Customer, Your #<acct> has been debited|credited by NPR <amt> on <dd/mm/yy>. Remarks:<remarks> -Laxmi Sunrise"),
            "Samples look real but their source isn't recorded",
        ),
        Entry(
            "Siddhartha Bank", Kind.COMMERCIAL_BANK, Status.PARTIAL, "SBL_ALERT",
            listOf("Dear <name>, AC ###XXXX<last4>, NPR <amt> withdrawn|deposited on <date> <time> for <remarks>"),
            "Samples look real but their source isn't recorded",
        ),
        Entry(
            "Himalayan Bank", Kind.COMMERCIAL_BANK, Status.GENERIC, "HBL_ALERT, HBL",
            listOf("Dear Customer, your A/C XXXX<last4> has been debited|credited by NPR <amt> on <date>"),
        ),
        Entry(
            "NIC Asia Bank", Kind.COMMERCIAL_BANK, Status.VERIFIED, "NICA_ALERT",
            listOf(
                "Your <acct> has been Debited|Credited by NPR <amt> on <date> <time>, Remarks: <remarks>. NIC ASIA BANK",
                "Rs. <amt> received from <mobile> for RRN:<rrn> on <date> <time> (QR)",
            ),
        ),
        Entry(
            "Global IME Bank", Kind.COMMERCIAL_BANK, Status.VERIFIED, "GBIME_ALERT",
            listOf(
                "Dear user, Your account ##<n> is credited|debited by NPR <amt> on <date> <time> by:<remarks>",
                "Payment successful to <merchant> with amount <amt> and remarks <remarks> From a/c : ###<n> Txn ID : <id>",
            ),
        ),
        Entry(
            "Prabhu Bank", Kind.COMMERCIAL_BANK, Status.PARTIAL, "PRBU_ALERT",
            listOf("Dear <name>, NPR <amt> has been deposited in your A/C <acct> on <date> <time>. Rmk: <remarks>"),
            "Only a deposit has been seen; withdrawals use the matching wording",
        ),
        Entry(
            "Nepal Bank", Kind.COMMERCIAL_BANK, Status.VERIFIED, "NBL_Alert",
            listOf("Dear <name>,##<n> credited|debited NPR <amt> <date> <time>,<ref>"),
        ),
        Entry(
            "Nepal Investment Mega Bank", Kind.COMMERCIAL_BANK, Status.PARTIAL, "contains NIMB or NIBL (unconfirmed)",
            listOf("AC#<acct> Dr|Cr by NPR <amt> on <ddMonyy> <time> - <remarks>"),
            "One user-reported sample; sender ID unconfirmed",
        ),
        Entry(
            "Citizens Bank International", Kind.COMMERCIAL_BANK, Status.VERIFIED, "CTZN_ALERT",
            listOf("Dear CUSTOMER, ###<n> is debited|credited by NPR <amt> on <date>, Remarks: <remarks> Av Bal: <bal>"),
        ),
        Entry(
            "Machhapuchchhre Bank", Kind.COMMERCIAL_BANK, Status.VERIFIED, "MBL_ALERT",
            listOf("Dear CUSTOMER,NPR <amt> Withdrawn from|Deposited in your A/C ###<n> on <date> Remarks: <remarks> Available Bal: <bal>"),
            "The bank cuts remarks short",
        ),
        Entry(
            "Standard Chartered Bank Nepal", Kind.COMMERCIAL_BANK, Status.PARTIAL, "SC_ALERT",
            listOf("NPR <amt> has been debited from|deposited into your account <n>."),
            "Upstream samples look shortened; a full real alert is needed",
        ),
        Entry(
            "Nepal SBI Bank", Kind.COMMERCIAL_BANK, Status.VERIFIED, "NSBI_ALERT",
            listOf("Your A/c XX<n> Debited|Credited by NPR <amt> on <date> <time>,Ref: <ref>. -NSBI"),
        ),
        Entry(
            "Prime Commercial Bank", Kind.COMMERCIAL_BANK, Status.VERIFIED, "PRIME_ALERT, PCBLNPKA",
            listOf("Dear Customer, NPR <amt> is withdrawn from|deposited in A/C XXX#<n> on <date> <time>. Rmk: <remarks>. Good Baln: NPR <bal>"),
        ),
        Entry(
            "Kumari Bank", Kind.COMMERCIAL_BANK, Status.PARTIAL, "contains KUMARI, or KBL_ (unconfirmed)",
            listOf("A/C <acct> Credited|Debited by NPR <amt> on <dd/mm/yyyy> <time>, <counterparty> Kumari Bank"),
            "One real credit seen (r/technepal); sender ID unconfirmed",
        ),
        Entry(
            "Rastriya Banijya Bank", Kind.COMMERCIAL_BANK, Status.NEEDS_SAMPLE, "RBB_ALERT (expected)",
            emptyList(),
            "No public sample yet; its SMS are kept under Unrecognized Bank Messages for reporting",
        ),
        Entry("Sanima Bank", Kind.COMMERCIAL_BANK, Status.NEEDS_SAMPLE, "unknown", emptyList(), NS),
        Entry("Agricultural Development Bank", Kind.COMMERCIAL_BANK, Status.NEEDS_SAMPLE, "unknown", emptyList(), NS),
        // Development banks and finance companies
        Entry("Muktinath Bikas Bank", Kind.DEVELOPMENT_BANK, Status.NEEDS_SAMPLE, "unknown", emptyList(), NS),
        Entry(
            "Lumbini Bikas Bank", Kind.DEVELOPMENT_BANK, Status.VERIFIED, "LBBL_SMART",
            listOf("Dear Customer, NPR <amt> has been withdrawn from|deposited in your A/C <acct> on <date> <time>. Remarks: <remarks>;<txn id>"),
        ),
        Entry(
            "Manjushree Finance", Kind.FINANCE_COMPANY, Status.PARTIAL, "MFL_ALERT",
            listOf("Your A/C ##<acct>, has been debited by NPR <amt> on <date> <time>,Remarks:<remarks>"),
            "Only a debit has been seen",
        ),
    )

    private const val NS = "No public sample found yet (searched the web, GitHub and the Reddit archive); please report one from Unrecognized Bank Messages"

    val supported: List<Entry> get() = entries.filter { it.isSupported }
}
