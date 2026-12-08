package com.prarambha.hisabsathi.presentation.ui.features.settings.aimodels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prarambha.hisabsathi.data.ai.byok.ByokDisclosure
import com.prarambha.hisabsathi.data.ai.byok.ByokFeature
import com.prarambha.hisabsathi.data.ai.byok.ByokProvider
import com.prarambha.hisabsathi.presentation.ui.theme.Spacing

/**
 * "Use your own API key" card on the AI Models screen (hidden if [ByokFeature.ENABLED] is
 * turned off). On-device stays the default: cloud chat needs a key, a URL, and the user accepting
 * [ByokDisclosure] for that exact host.
 */
@Composable
fun ByokSection(viewModel: ByokViewModel = hiltViewModel()) {
    if (!ByokFeature.ENABLED) return
    val state by viewModel.state.collectAsStateWithLifecycle()
    var provider by rememberSaveable { mutableStateOf(state.config.provider) }
    var baseUrl by rememberSaveable { mutableStateOf(state.config.baseUrl) }
    var model by rememberSaveable { mutableStateOf(state.config.model) }
    var key by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showDisclosure by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)
    ) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Use your own API key (cloud)", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (state.active) "On: chat goes to ${state.config.host}"
                        else "Off: chat stays on your phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.active) colors.error else colors.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.active,
                    onCheckedChange = { on ->
                        if (!on) viewModel.turnOff()
                        else {
                            error = viewModel.save(provider, baseUrl, model, key)
                            if (error == null) { key = ""; showDisclosure = true }
                        }
                    }
                )
            }
            Text(
                "Optional. Sends your chat and a spending summary to the provider you choose. " +
                    "Bill scanning and SMS reading always stay on the phone.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ByokProvider.entries.forEach { p ->
                    FilterChip(
                        selected = provider == p,
                        onClick = {
                            if (provider != p) {
                                provider = p; baseUrl = p.defaultBaseUrl; model = p.defaultModel
                            }
                        },
                        label = { Text(p.label) }
                    )
                }
            }
            OutlinedTextField(baseUrl, { baseUrl = it }, Modifier.fillMaxWidth(), label = { Text("API base URL") }, singleLine = true)
            OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), label = { Text("Model") }, singleLine = true)
            OutlinedTextField(
                key, { key = it }, Modifier.fillMaxWidth(),
                label = { Text(if (state.hasKey) "API key (saved; paste to replace)" else "API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)
            )
            error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
            Text(
                "The key is encrypted with a key kept in Android's Keystore and is never backed up or shared.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            if (state.hasKey) {
                OutlinedButton(onClick = { viewModel.forget(); key = "" }) { Text("Delete key and turn off") }
            }
        }
    }

    if (showDisclosure) {
        AlertDialog(
            onDismissRequest = { showDisclosure = false },
            title = { Text(ByokDisclosure.TITLE) },
            text = {
                Text(
                    ByokDisclosure.body(state.config),
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.acceptDisclosure(); showDisclosure = false }) { Text(ByokDisclosure.ACCEPT) }
            },
            dismissButton = {
                TextButton(onClick = { showDisclosure = false }) { Text(ByokDisclosure.DECLINE) }
            }
        )
    }
}
