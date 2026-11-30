package com.prarambha.hisabsathi.presentation.ui.features.irdprize

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.prarambha.hisabsathi.data.database.entity.IrdBillEntity
import com.prarambha.hisabsathi.data.database.entity.IrdBillStatus
import com.prarambha.hisabsathi.data.database.entity.IrdPaymentMode
import com.prarambha.hisabsathi.data.database.entity.TransactionEntity
import com.prarambha.hisabsathi.data.irdprize.IrdProfile
import com.prarambha.hisabsathi.domain.irdprize.IrdPrizeRules
import com.prarambha.hisabsathi.presentation.effects.overScrollVertical
import com.prarambha.hisabsathi.presentation.ui.components.CustomTitleTopAppBar
import com.prarambha.hisabsathi.presentation.ui.features.categories.NavigationContent
import com.prarambha.hisabsathi.presentation.ui.theme.Dimensions
import com.prarambha.hisabsathi.presentation.ui.theme.Spacing
import com.prarambha.hisabsathi.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.io.File
import java.time.format.DateTimeFormatter

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * Tracks VAT/PAN bills for IRD's Taxpayer Incentive Gift Programme: scan a bill (camera or
 * gallery, read on the phone), keep it, then enroll it on the official portal inside the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IrdPrizeScreen(
    onNavigateBack: () -> Unit,
    onOpenPortal: (billId: Long?, claim: Boolean) -> Unit,
    viewModel: IrdPrizeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val form by viewModel.form.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val hazeState = remember { HazeState() }
    val clipboard = LocalClipboardManager.current
    var editingProfile by remember { mutableStateOf(false) }

    // The camera app writes straight into our private file; no CAMERA permission needed.
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        viewModel.onPhotoCaptured(ok)
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        viewModel.onPhotoPicked(uri)
    }
    val onCamera: () -> Unit = {
        try {
            takePicture.launch(viewModel.createCaptureUri())
        } catch (e: Exception) {
            viewModel.onPhotoCaptured(false)
            viewModel.showMessage("No camera app found. Pick a photo from the gallery instead.")
        }
    }
    val onGallery: () -> Unit = {
        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it, withDismissAction = true)
            viewModel.clearMessage()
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
    val enroll: (IrdBillEntity) -> Unit = { bill ->
        if (!uiState.profileComplete) {
            editingProfile = true
            viewModel.showMessage("Add your name, mobile and address first; the portal asks for them")
        } else {
            onOpenPortal(bill.id, false)
        }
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
                    canReadText = viewModel.canReadText,
                    scanning = scanning,
                    onCamera = onCamera,
                    onGallery = onGallery,
                    onAddBill = viewModel::startNewBill,
                    onOpenPortal = { onOpenPortal(null, false) }
                )

                ProfileCard(profile = uiState.profile, complete = uiState.profileComplete, onEdit = { editingProfile = true })

                if (uiState.pending.isNotEmpty()) {
                    SectionTitle("To enroll (${uiState.pending.size})")
                    uiState.pending.forEach { bill ->
                        val cash = IrdPaymentMode.from(bill.paymentMode) == IrdPaymentMode.CASH
                        BillCard(
                            bill = bill,
                            photoFile = bill.photoPath?.let(viewModel::photoFile),
                            onClick = { viewModel.editBill(bill) },
                            actions = {
                                if (cash) {
                                    FilledTonalButton(onClick = { enroll(bill) }) { Text("Enroll") }
                                } else {
                                    TextButton(onClick = { viewModel.markUploaded(bill) }) { Text("Mark entered") }
                                }
                                TextButton(onClick = { copyBill(bill) }) { Text("Copy") }
                            }
                        )
                    }
                }

                if (uiState.suggestions.isNotEmpty()) {
                    SectionTitle("Did you get a VAT/PAN bill?")
                    Text(
                        text = "Purchases of Rs 100 or more since Shrawan 1, 2083. Scan or add the bill, " +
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
                    SectionTitle("Enrolled (${uiState.uploaded.size})")
                    uiState.uploaded.forEach { bill ->
                        BillCard(
                            bill = bill,
                            photoFile = bill.photoPath?.let(viewModel::photoFile),
                            onClick = { viewModel.editBill(bill) },
                            actions = {
                                if (bill.couponNumber != null) {
                                    TextButton(onClick = { onOpenPortal(bill.id, true) }) { Text("Won? Claim") }
                                }
                                TextButton(onClick = { copyBill(bill) }) { Text("Copy") }
                            }
                        )
                    }
                }

                if (!uiState.isLoading && uiState.pending.isEmpty() && uiState.uploaded.isEmpty() &&
                    uiState.suggestions.isEmpty()
                ) {
                    Text(
                        text = "No bills yet. Ask for a VAT or PAN bill whenever you pay Rs 100 or more, " +
                            "then scan it here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "Bills are read on your phone. Hisab Sathi is not affiliated with IRD: details " +
                        "go to IRD only when you submit the official form at ${IrdPrizeRules.PORTAL_HOST}, " +
                        "and the photo only with a prize claim. Prize amounts and draw dates can change; " +
                        "only trust that address.",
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
            scanning = scanning,
            canReadText = viewModel.canReadText,
            photoFile = f.photoPath?.let(viewModel::photoFile),
            onChange = viewModel::updateForm,
            onSave = viewModel::saveForm,
            onDismiss = viewModel::dismissForm,
            onCamera = onCamera,
            onGallery = onGallery,
            onRemovePhoto = viewModel::removePhotoFromForm,
            onDelete = if (f.id != 0L) {
                { viewModel.deleteBillById(f.id) }
            } else null
        )
    }

    if (editingProfile) {
        ProfileDialog(
            initial = uiState.profile,
            onSave = {
                viewModel.saveProfile(it)
                editingProfile = false
            },
            onDismiss = { editingProfile = false }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgrammeCard(
    pendingCount: Int,
    uploadedCount: Int,
    canReadText: Boolean,
    scanning: Boolean,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onAddBill: () -> Unit,
    onOpenPortal: () -> Unit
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
                text = "• Purchases of Rs 100 or more from Shrawan 1, 2083 count.\n" +
                    "• Paid in cash: enroll the bill on the portal to get a 12-digit coupon.\n" +
                    "• Paid by QR/wallet: entered automatically by IRD.\n" +
                    "• Keep the original bill: winners must show it to claim.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "$pendingCount to enroll · $uploadedCount enrolled",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            if (scanning) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(Spacing.sm))
                    Text("Reading the bill…", color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Button(onClick = onCamera, enabled = !scanning) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Scan bill")
                }
                OutlinedButton(onClick = onGallery, enabled = !scanning) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(Modifier.width(Spacing.xs))
                    Text("From gallery")
                }
                OutlinedButton(onClick = onAddBill) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Type it")
                }
                TextButton(onClick = onOpenPortal) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Portal")
                }
            }
            if (!canReadText) {
                Text(
                    text = "This build can't read bill text (no Google ML Kit). Photos are kept; type the details.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun ProfileCard(profile: IrdProfile, complete: Boolean, onEdit: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), onClick = onEdit) {
        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text("Your details for the portal", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = if (complete) {
                    "${profile.name} · ${profile.mobile} · ${profile.address}"
                } else {
                    "Add your name, mobile and address once; they fill the enrollment form."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (complete) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun BillCard(
    bill: IrdBillEntity,
    photoFile: File?,
    onClick: () -> Unit,
    actions: @Composable () -> Unit
) {
    val mode = IrdPaymentMode.from(bill.paymentMode)
    Card(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(modifier = Modifier.padding(Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (photoFile != null) {
                AsyncImage(
                    model = photoFile,
                    contentDescription = "Bill photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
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
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    actions()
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
    scanning: Boolean,
    canReadText: Boolean,
    photoFile: File?,
    onChange: ((IrdBillForm) -> IrdBillForm) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onRemovePhoto: () -> Unit,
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
                if (photoFile != null) {
                    AsyncImage(
                        model = photoFile,
                        contentDescription = "Bill photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(8.dp))
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    TextButton(onClick = onCamera, enabled = !scanning) {
                        Text(if (photoFile == null) "Take photo" else "Retake")
                    }
                    TextButton(onClick = onGallery, enabled = !scanning) { Text("Gallery") }
                    if (photoFile != null) {
                        TextButton(onClick = onRemovePhoto, enabled = !scanning) { Text("Remove") }
                    }
                }
                if (scanning) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            if (canReadText) "Reading the bill on your phone…" else "Saving photo…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                form.scanNote?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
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
                    supportingText = {
                        Text(if (form.panError) "PAN is exactly 9 digits" else "The seller's, printed on the bill")
                    },
                    isError = form.panError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.billNumber,
                    onValueChange = { v -> onChange { it.copy(billNumber = v.trim()) } },
                    label = { Text("Bill/invoice no.") },
                    supportingText = {
                        Text(if (form.billNumberError) "Letters, digits and . / _ - only (max 40)" else "As printed on the bill")
                    },
                    isError = form.billNumberError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.amount,
                    onValueChange = { v -> onChange { it.copy(amount = v.filter { c -> c.isDigit() || c == '.' }) } },
                    label = { Text("Total amount (Rs)") },
                    isError = form.amount.isNotEmpty() && form.parsedAmount == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.date,
                    onValueChange = { v -> onChange { it.copy(date = v) } },
                    label = { Text("Bill date (AD, yyyy-mm-dd)") },
                    supportingText = {
                        Text(
                            when {
                                form.parsedDate == null -> "Use yyyy-mm-dd"
                                form.dateInFuture -> "Can't be in the future"
                                else -> form.bsDateLabel ?: ""
                            }
                        )
                    },
                    isError = form.parsedDate == null || form.dateInFuture,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (form.parsedAmount != null && form.parsedDate != null && !form.isEligible) {
                    Text(
                        text = "Only purchases of Rs 100 or more from Shrawan 1, 2083 (17 Jul 2026) count.",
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
                        label = { Text("To enroll") }
                    )
                    FilterChip(
                        selected = form.status == IrdBillStatus.UPLOADED,
                        onClick = { onChange { it.copy(status = IrdBillStatus.UPLOADED) } },
                        label = { Text("Enrolled") }
                    )
                }
                if (form.status == IrdBillStatus.UPLOADED) {
                    OutlinedTextField(
                        value = form.couponNumber,
                        onValueChange = { v -> onChange { it.copy(couponNumber = v.filter(Char::isDigit).take(12)) } },
                        label = { Text("Coupon no. (12 digits)") },
                        isError = form.couponError,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = form.fiscalYearCode,
                        onValueChange = { v -> onChange { it.copy(fiscalYearCode = v.trim()) } },
                        label = { Text("Fiscal year code (from the coupon)") },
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
            TextButton(onClick = onSave, enabled = form.canSave && !scanning) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ProfileDialog(
    initial: IrdProfile,
    onSave: (IrdProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var mobile by remember { mutableStateOf(initial.mobile) }
    var address by remember { mutableStateOf(initial.address) }
    val valid = IrdPrizeRules.isValidName(name) && IrdPrizeRules.isValidMobile(mobile) &&
        IrdPrizeRules.isValidAddress(address)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    "The enrollment form needs these. They're kept on this phone and filled in only " +
                        "when you open the portal.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it.filter(Char::isDigit).take(15) },
                    label = { Text("Mobile number") },
                    singleLine = true,
                    isError = mobile.isNotEmpty() && !IrdPrizeRules.isValidMobile(mobile),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(IrdProfile(name.trim(), mobile.trim(), address.trim())) }, enabled = valid) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
