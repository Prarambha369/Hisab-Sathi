package com.prarambha.hisabsathi.presentation.ui.features.irdprize

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prarambha.hisabsathi.data.database.entity.IrdBillEntity
import com.prarambha.hisabsathi.data.database.entity.IrdBillStatus
import com.prarambha.hisabsathi.data.database.entity.IrdPaymentMode
import com.prarambha.hisabsathi.data.database.entity.TransactionEntity
import com.prarambha.hisabsathi.domain.irdprize.IrdPrizeRules
import com.prarambha.hisabsathi.presentation.effects.overScrollVertical
import com.prarambha.hisabsathi.presentation.ui.components.CustomTitleTopAppBar
import com.prarambha.hisabsathi.presentation.ui.features.categories.NavigationContent
import com.prarambha.hisabsathi.presentation.ui.theme.Dimensions
import com.prarambha.hisabsathi.presentation.ui.theme.Spacing
import com.prarambha.hisabsathi.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.time.format.DateTimeFormatter

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * Tracks VAT/PAN bills for IRD's Taxpayer Incentive Gift Programme. Everything stays on the
 * phone; uploading happens on prize.ird.gov.np in the browser.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IrdPrizeScreen(
    onNavigateBack: () -> Unit,
    viewModel: IrdPrizeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val form by viewModel.form.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val hazeState = remember { HazeState() }
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it, withDismissAction = true)
            viewModel.clearMessage()
        }
    }

    val openPortal: () -> Unit = {
        try {
            uriHandler.openUri(IrdPrizeRules.PORTAL_URL)
        } catch (e: Exception) {
            viewModel.showMessage("No browser found to open ${IrdPrizeRules.PORTAL_URL}")
        }
    }
    val copyBill: (IrdBillEntity) -> Unit = { bill ->
        clipboard.setText(
            AnnotatedString(
                IrdPrizeRules.copyText(bill.sellerName, bill.sellerPan, bill.billNumber, bill.amount, bill.purchaseDate)
            )
        )
        viewModel.showMessage("Bill details copied")
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CustomTitleTopAppBar(
                title = "Bill Prize",
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehavior,
                hazeState = hazeState,
                hasBackButton = true,
                navigationContent = { NavigationContent { onNavigateBack() } }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
                    .overScrollVertical()
                    .verticalScroll(rememberScrollState())
                    .padding(top = paddingValues.calculateTopPadding())
                    .padding(horizontal = Dimensions.Padding.content),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Spacer(Modifier.height(Spacing.sm))
                ProgrammeCard(
                    pendingCount = uiState.pending.size,
                    uploadedCount = uiState.uploaded.size,
                    onOpenPortal = openPortal,
                    onAddBill = viewModel::startNewBill
                )

                if (uiState.pending.isNotEmpty()) {
                    SectionTitle("To upload (${uiState.pending.size})")
                    uiState.pending.forEach { bill ->
                        BillCard(
                            bill = bill,
                            onClick = { viewModel.editBill(bill) },
                            primaryLabel = "Mark uploaded",
                            onPrimary = { viewModel.markUploaded(bill) },
                            onCopy = { copyBill(bill) }
                        )
                    }
                }

                if (uiState.suggestions.isNotEmpty()) {
                    SectionTitle("Did you get a VAT/PAN bill?")
                    Text(
                        text = "Purchases over Rs 100 since Shrawan 1, 2083. Add the bill to track it, " +
                            "or hide purchases that had none.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    uiState.suggestions.forEach { txn ->
                        SuggestionCard(
                            txn = txn,
                            onHasBill = { viewModel.startBillFromTransaction(txn) },
                            onNoBill = { viewModel.markNoBill(txn) }
                        )
                    }
                }

                if (uiState.uploaded.isNotEmpty()) {
                    SectionTitle("Uploaded (${uiState.uploaded.size})")
                    uiState.uploaded.forEach { bill ->
                        BillCard(
                            bill = bill,
                            onClick = { viewModel.editBill(bill) },
                            primaryLabel = null,
                            onPrimary = {},
                            onCopy = { copyBill(bill) }
                        )
                    }
                }

                if (!uiState.isLoading && uiState.pending.isEmpty() && uiState.uploaded.isEmpty() &&
                    uiState.suggestions.isEmpty()
                ) {
                    Text(
                        text = "No eligible purchases yet. Ask for a VAT or PAN bill whenever you pay " +
                            "more than Rs 100, then add it here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "Hisab Sathi is not affiliated with IRD and never sends your bills anywhere. " +
                        "Prize amounts, draw dates and rules can change: check ${IrdPrizeRules.PORTAL_URL.removePrefix("https://")} " +
                        "and only trust that address.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(110.dp))
            }
        }
    }

    form?.let { f ->
        BillFormDialog(
            form = f,
            onChange = viewModel::updateForm,
            onSave = viewModel::saveForm,
            onDismiss = viewModel::dismissForm,
            onDelete = if (f.id != 0L) {
                { viewModel.deleteBillById(f.id) }
            } else null
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = Spacing.sm)
    )
}

@Composable
private fun ProgrammeCard(
    pendingCount: Int,
    uploadedCount: Int,
    onOpenPortal: () -> Unit,
    onAddBill: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(
                text = "करदाता प्रोत्साहन उपहार",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "IRD draws cash prizes every day, plus a bumper prize twice a month, from VAT/PAN bills.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "• Purchases over Rs 100 from Shrawan 1, 2083 count.\n" +
                    "• Paid in cash: upload the bill on prize.ird.gov.np to get a coupon.\n" +
                    "• Paid by QR: may be entered automatically.\n" +
                    "• Keep the original bill: winners must show it to claim.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "$pendingCount to upload · $uploadedCount uploaded",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button(onClick = onOpenPortal) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.padding(start = Spacing.xs))
                    Text("Open portal")
                }
                OutlinedButton(onClick = onAddBill) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.padding(start = Spacing.xs))
                    Text("Add bill")
                }
            }
        }
    }
}

@Composable
private fun BillCard(
    bill: IrdBillEntity,
    onClick: () -> Unit,
    primaryLabel: String?,
    onPrimary: () -> Unit,
    onCopy: () -> Unit
) {
    val mode = IrdPaymentMode.from(bill.paymentMode)
    Card(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = bill.sellerName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = CurrencyFormatter.formatNpr(bill.amount),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            val details = buildList {
                add(bill.purchaseDate.format(dateFormat))
                add(if (mode == IrdPaymentMode.QR) "QR" else "Cash")
                bill.billNumber?.let { add("Bill $it") }
                bill.sellerPan?.let { add("PAN $it") }
                bill.couponNumber?.let { add("Coupon $it") }
            }.joinToString(" · ")
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (bill.sellerPan.isNullOrBlank() || bill.billNumber.isNullOrBlank()) {
                Text(
                    text = "Tip: note the seller's PAN and bill number; the portal may ask for them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextButton(onClick = onCopy) { Text("Copy details") }
                if (primaryLabel != null) {
                    TextButton(onClick = onPrimary) { Text(primaryLabel) }
                }
            }
        }
    }
}

@Composable
private fun SuggestionCard(
    txn: TransactionEntity,
    onHasBill: () -> Unit,
    onNoBill: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = txn.merchantName,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = CurrencyFormatter.formatNpr(txn.amount),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = txn.dateTime.format(dateFormat),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextButton(onClick = onHasBill) { Text("Add bill") }
                TextButton(onClick = onNoBill) { Text("No bill") }
            }
        }
    }
}

@Composable
private fun BillFormDialog(
    form: IrdBillForm,
    onChange: ((IrdBillForm) -> IrdBillForm) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (form.id == 0L) "Add bill" else "Edit bill") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                OutlinedTextField(
                    value = form.sellerName,
                    onValueChange = { v -> onChange { it.copy(sellerName = v) } },
                    label = { Text("Seller name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.sellerPan,
                    onValueChange = { v -> onChange { it.copy(sellerPan = IrdPrizeRules.normalizePan(v)) } },
                    label = { Text("Seller PAN/VAT no.") },
                    supportingText = { Text(if (form.panError) "PAN is 9 digits" else "Printed on the bill") },
                    isError = form.panError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.billNumber,
                    onValueChange = { v -> onChange { it.copy(billNumber = v) } },
                    label = { Text("Bill/invoice no.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.amount,
                    onValueChange = { v -> onChange { it.copy(amount = v.filter { c -> c.isDigit() || c == '.' }) } },
                    label = { Text("Amount (Rs)") },
                    isError = form.amount.isNotEmpty() && form.parsedAmount == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.date,
                    onValueChange = { v -> onChange { it.copy(date = v) } },
                    label = { Text("Date (AD, yyyy-mm-dd)") },
                    isError = form.parsedDate == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (form.parsedAmount != null && form.parsedDate != null && !form.isEligible) {
                    Text(
                        text = "Only purchases over Rs 100 from Shrawan 1, 2083 (17 Jul 2026) count.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text("Paid by", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilterChip(
                        selected = form.paymentMode == IrdPaymentMode.CASH,
                        onClick = { onChange { it.copy(paymentMode = IrdPaymentMode.CASH) } },
                        label = { Text("Cash") }
                    )
                    FilterChip(
                        selected = form.paymentMode == IrdPaymentMode.QR,
                        onClick = { onChange { it.copy(paymentMode = IrdPaymentMode.QR) } },
                        label = { Text("QR / wallet") }
                    )
                }
                Text("Status", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilterChip(
                        selected = form.status == IrdBillStatus.PENDING,
                        onClick = { onChange { it.copy(status = IrdBillStatus.PENDING) } },
                        label = { Text("To upload") }
                    )
                    FilterChip(
                        selected = form.status == IrdBillStatus.UPLOADED,
                        onClick = { onChange { it.copy(status = IrdBillStatus.UPLOADED) } },
                        label = { Text("Uploaded") }
                    )
                }
                if (form.status == IrdBillStatus.UPLOADED) {
                    OutlinedTextField(
                        value = form.couponNumber,
                        onValueChange = { v -> onChange { it.copy(couponNumber = v) } },
                        label = { Text("Coupon no. (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete bill", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = form.canSave) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
