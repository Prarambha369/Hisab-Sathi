package com.prarambha.hisabsathi.presentation.ui.features.settings.sms

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prarambha.hisabsathi.presentation.ui.features.categories.NavigationContent
import com.prarambha.hisabsathi.presentation.ui.components.CustomTitleTopAppBar
import com.prarambha.hisabsathi.presentation.ui.components.ListItem
import com.prarambha.hisabsathi.presentation.ui.components.ListItemPosition
import com.prarambha.hisabsathi.presentation.ui.components.toShape
import com.prarambha.hisabsathi.presentation.effects.overScrollVertical
import com.prarambha.hisabsathi.presentation.ui.features.settings.SettingsViewModel
import com.prarambha.hisabsathi.presentation.ui.icons.Clock
import com.prarambha.hisabsathi.presentation.ui.icons.Iconax
import com.prarambha.hisabsathi.presentation.ui.theme.Dimensions
import com.prarambha.parser.core.bank.BankSupport
import com.prarambha.hisabsathi.presentation.ui.theme.Spacing
import com.prarambha.hisabsathi.presentation.ui.theme.blue_dark
import com.prarambha.hisabsathi.presentation.ui.theme.blue_light
import com.prarambha.hisabsathi.presentation.ui.theme.cyan_dark
import com.prarambha.hisabsathi.presentation.ui.theme.cyan_light
import com.prarambha.hisabsathi.presentation.ui.theme.green_dark
import com.prarambha.hisabsathi.presentation.ui.theme.green_light
import com.prarambha.hisabsathi.presentation.ui.theme.orange_dark
import com.prarambha.hisabsathi.presentation.ui.theme.orange_light
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeEffectScope
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalHazeApi::class
)
@Composable
fun SMSScreen(
    onNavigateBack: () -> Unit,
    onNavigateToUnrecognizedSms: () -> Unit = {},
    onFullRescan: () -> Unit = {},
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    blurEffects: Boolean
) {
    val smsScanMonths by settingsViewModel.smsScanMonths.collectAsStateWithLifecycle(initialValue = 3)
    val smsScanAllTime by settingsViewModel.smsScanAllTime.collectAsStateWithLifecycle(initialValue = true)
    val unreportedCount by settingsViewModel.unreportedSmsCount.collectAsStateWithLifecycle()

    var showSmsScanDialog by remember { mutableStateOf(false) }
    var showWalletDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var showFullRescanDialog by remember { mutableStateOf(false) }

    // Notification access is granted in system settings, so re-check whenever the screen resumes.
    val context = LocalContext.current
    var walletAccess by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        walletAccess = NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
        onPauseOrDispose { }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val hazeState = remember { HazeState() }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CustomTitleTopAppBar(
                title = "SMS",
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehavior,
                hazeState = hazeState,
                hasBackButton = true,
                navigationContent = { NavigationContent(onNavigateBack) }
            )
        }
    ) { paddingValues ->
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
                    .overScrollVertical()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = Dimensions.Padding.content,
                        end = Dimensions.Padding.content,
                        top = Dimensions.Padding.content +
                                paddingValues.calculateTopPadding()
                    ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {


                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    // SMS Scan Period
                    ListItem(
                        headline = {
                            Text(
                                text = "SMS Scan Period",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supporting = {
                            Text(
                                text = if (smsScanAllTime) "Scan all SMS messages"
                                else "Scan last $smsScanMonths months of messages",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(
                                        color = cyan_light,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Iconax.Clock,
                                    contentDescription = null,
                                    tint = cyan_dark,
                                )
                            }
                        },
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .background(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = MaterialTheme.shapes.large
                                    )
                                    .clickable(
                                        onClick = { showSmsScanDialog = true }
                                    )
                                    .padding(
                                        horizontal = Spacing.md,
                                        vertical = Spacing.sm
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (smsScanAllTime) "All Time"
                                    else "$smsScanMonths months",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        },
                        onClick = { showSmsScanDialog = true },
                        shape = ListItemPosition.Top.toShape(),
                        padding = PaddingValues(0.dp)
                    )

                    // Full rescan of the scan window (non-destructive)
                    ListItem(
                        headline = {
                            Text(
                                text = "Full rescan",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supporting = {
                            Text(
                                text = if (smsScanAllTime) "Read all SMS again and add any missed transactions"
                                else "Read the last $smsScanMonths months of SMS again and add any missed transactions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(color = orange_light, shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Sync,
                                    contentDescription = null,
                                    tint = orange_dark
                                )
                            }
                        },
                        trailing = {
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { showFullRescanDialog = true },
                        shape = ListItemPosition.Middle.toShape(),
                        padding = PaddingValues(0.dp)
                    )

                    // eSewa / Khalti app notifications
                    ListItem(
                        headline = {
                            Text(
                                text = "Wallet notifications",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supporting = {
                            Text(
                                text = if (walletAccess) "On: eSewa and Khalti payments are recorded from their notifications"
                                else "Off: record eSewa and Khalti payments that don't come by SMS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(color = green_light, shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = green_dark
                                )
                            }
                        },
                        trailing = {
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { showWalletDialog = true },
                        shape = ListItemPosition.Middle.toShape(),
                        padding = PaddingValues(0.dp)
                    )

                    // Supported banks & wallets (from parser-core's BankSupport)
                    ListItem(
                        headline = {
                            Text(
                                text = "Supported banks & wallets",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supporting = {
                            Text(
                                text = "${BankSupport.supported.size} institutions, with how well each is tested",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(color = blue_light, shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.AccountBalance,
                                    contentDescription = null,
                                    tint = blue_dark
                                )
                            }
                        },
                        trailing = {
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { showSupportDialog = true },
                        shape = ListItemPosition.Middle.toShape(),
                        padding = PaddingValues(0.dp)
                    )

                    // Unrecognized Bank Messages
                    ListItem(
                        headline = {
                            Text(
                                text = "Unrecognized Bank Messages",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supporting = {
                            Text(
                                text = if (unreportedCount > 0)
                                    "$unreportedCount message${if (unreportedCount > 1) "s" else ""} from potential banks"
                                else "No unrecognized messages",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(
                                        color = blue_light,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.BugReport,
                                    contentDescription = null,
                                    tint = blue_dark
                                )
                            }
                        },
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (unreportedCount > 0) {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                        Text(unreportedCount.toString())
                                    }
                                }

                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        onClick = { onNavigateToUnrecognizedSms() },
                        shape = ListItemPosition.Bottom.toShape(),
                        padding = PaddingValues(0.dp)
                    )
                }

                Spacer(modifier = Modifier.height(Spacing.xl))
            }
        }

        if (showSupportDialog) {
            AlertDialog(
                onDismissRequest = { showSupportDialog = false },
                title = { Text("Supported banks & wallets") },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 480.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        Text(
                            BankSupport.Status.entries.joinToString("\n") { "${it.label}: ${it.meaning}" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        BankSupport.entries.forEach { entry ->
                            Column {
                                Text(
                                    entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "${entry.status.label} · ${entry.kind.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when (entry.status) {
                                        BankSupport.Status.VERIFIED -> MaterialTheme.colorScheme.primary
                                        BankSupport.Status.NEEDS_SAMPLE -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                if (entry.note.isNotEmpty()) {
                                    Text(
                                        entry.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Text(
                            "Bank not listed, or an SMS wasn't read? Report it from Unrecognized Bank Messages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSupportDialog = false }) { Text("Close") }
                }
            )
        }

        if (showFullRescanDialog) {
            AlertDialog(
                onDismissRequest = { showFullRescanDialog = false },
                title = { Text("Full rescan") },
                text = {
                    Text(
                        (if (smsScanAllTime) "Hisab Sathi reads all your SMS again"
                        else "Hisab Sathi reads the last $smsScanMonths months of SMS again") +
                            " and adds bank and wallet transactions it missed, for example after a parser update.\n\n" +
                            "Nothing is deleted. Transactions you already have are skipped, and ones you " +
                            "deleted stay deleted. You can cancel at any time; the next scan then reads the whole period again.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showFullRescanDialog = false
                        onFullRescan()
                    }) { Text("Rescan") }
                },
                dismissButton = {
                    TextButton(onClick = { showFullRescanDialog = false }) { Text("Cancel") }
                }
            )
        }

        if (showWalletDialog) {
            AlertDialog(
                onDismissRequest = { showWalletDialog = false },
                title = { Text("Wallet notifications") },
                text = {
                    Text(
                        "eSewa and Khalti announce most payments with an app notification instead of an SMS. " +
                            "With notification access, Hisab Sathi reads only those two apps' notifications, " +
                            "on your phone, and adds the payments. Other apps' notifications are ignored and " +
                            "nothing is sent anywhere.\n\n" +
                            "On Android 13 and later, if the switch is greyed out: open App info for Hisab Sathi, " +
                            "tap ⋮ → Allow restricted settings, then try again.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showWalletDialog = false
                        context.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }) { Text(if (walletAccess) "Turn off" else "Turn on") }
                },
                dismissButton = {
                    TextButton(onClick = { showWalletDialog = false }) { Text("Cancel") }
                }
            )
        }

        // SMS Scan Period Dialog
        if (showSmsScanDialog) {
            val containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            AlertDialog(
                onDismissRequest = { showSmsScanDialog = false },
                title = { Text("SMS Scan Period") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
                        Text(
                            text = "Choose how many months of SMS history to scan for transactions",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(Spacing.md))

                        val options = listOf(-1) + listOf(1, 2, 3, 6, 12, 24)
                        options.forEachIndexed { index, months ->
                            val isSelected = if (months == -1) smsScanAllTime
                            else smsScanMonths == months && !smsScanAllTime

                            ListItem(
                                headline = {
                                    Text(
                                        text = when (months) {
                                            -1 -> "All Time"
                                            1 -> "1 month"
                                            24 -> "2 years"
                                            else -> "$months months"
                                        }
                                    )
                                },
                                trailing = {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = null
                                    )
                                },
                                selected = isSelected,
                                onClick = {
                                    if (months == -1) {
                                        settingsViewModel.updateSmsScanAllTime(true)
                                        showSmsScanDialog = false
                                    } else {
                                        settingsViewModel.updateSmsScanMonths(months)
                                        settingsViewModel.updateSmsScanAllTime(false)
                                        showSmsScanDialog = false
                                    }
                                },
                                shape = ListItemPosition.from(index, options.size).toShape(),
                                listColor = MaterialTheme.colorScheme.surface.copy(0.5f),
                                padding = PaddingValues(0.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { showSmsScanDialog = false },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(0.5f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .padding(horizontal = Spacing.xl)
                            .fillMaxWidth()
                    ) {
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                },
                containerColor = if (blurEffects)
                    MaterialTheme.colorScheme.surfaceContainerLow.copy(0.5f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .then(
                        if (blurEffects) Modifier.hazeEffect(
                            state = hazeState,
                            block = fun HazeEffectScope.() {
                                style = HazeDefaults.style(
                                    backgroundColor = Color.Transparent,
                                    tint = HazeDefaults.tint(containerColor),
                                    blurRadius = 20.dp,
                                    noiseFactor = -1f,
                                )
                                blurredEdgeTreatment = BlurredEdgeTreatment.Unbounded
                            }
                        ) else Modifier
                    ),
                shape = RoundedCornerShape(16.dp),
            )
        }
    }
}
