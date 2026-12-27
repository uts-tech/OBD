package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.AiAssessmentUiState
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiChatUiState
import com.example.data.ai.AlertSeverity
import com.example.data.ai.EngineAlert
import com.example.data.model.AppPreferences
import com.example.data.model.ConnectionState
import com.example.data.model.DtcCode
import com.example.data.model.DtcSeverity
import com.example.data.model.EngineTelemetry
import com.example.data.model.TelemetryHistory
import com.example.data.model.TerminalEntry
import com.example.ui.components.CockpitCard
import com.example.ui.components.SimulationSafetyBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCockpitColors

enum class DiagnosticsSection {
    FAULT_CODES,
    AI_ENGINEER,
}

@Composable
fun DiagnosticsScreen(
    connectionState: ConnectionState,
    telemetry: EngineTelemetry,
    history: TelemetryHistory,
    preferences: AppPreferences,
    dtcCodes: List<DtcCode>,
    engineAlerts: List<EngineAlert>,
    aiAssessmentState: AiAssessmentUiState,
    aiChatMessages: List<AiChatMessage>,
    aiChatState: AiChatUiState,
    openAiTabToken: Int,
    isBusy: Boolean,
    statusMessage: String?,
    terminalLog: List<TerminalEntry>,
    onReadDtcs: () -> Unit,
    onClearDtcs: () -> Unit,
    onSendCommand: (String) -> Unit,
    onClearTerminal: () -> Unit,
    onAnalyzeEngine: (EngineAlert?) -> Unit,
    onSendAiQuestion: (String) -> Unit,
    onClearAiChat: () -> Unit,
    onStopSimulation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    var showClearConfirm by remember { mutableStateOf(false) }
    var terminalExpanded by remember { mutableStateOf(false) }
    var commandInput by remember { mutableStateOf("") }
    var activeSection by remember { mutableStateOf(DiagnosticsSection.FAULT_CODES) }

    LaunchedEffect(openAiTabToken) {
        if (openAiTabToken > 0) {
            activeSection = DiagnosticsSection.AI_ENGINEER
        }
    }

    val isLinkActive = connectionState is ConnectionState.Connected || connectionState is ConnectionState.Simulation

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.diag_clear_title)) },
            text = { Text(stringResource(R.string.diag_clear_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearDtcs()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.dangerCrimson),
                    modifier = Modifier.testTag("confirm_clear_dtc_button"),
                ) {
                    Text(stringResource(R.string.diag_confirm_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.diag_cancel))
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = "DIAGNOSTICS",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Fault Scanner, AI Engine Reasoning & ELM327 Console",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        }

        if (connectionState is ConnectionState.Simulation) {
            item { SimulationSafetyBanner(onStopSimulation = onStopSimulation) }
        }

        // Section switcher: Fault Codes | AI Engineer
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeSection == DiagnosticsSection.FAULT_CODES,
                    onClick = { activeSection = DiagnosticsSection.FAULT_CODES },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("diag_tab_faults"),
                ) {
                    Text(stringResource(R.string.diag_tab_fault_codes), maxLines = 1)
                }
                SegmentedButton(
                    selected = activeSection == DiagnosticsSection.AI_ENGINEER,
                    onClick = { activeSection = DiagnosticsSection.AI_ENGINEER },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.testTag("diag_tab_ai"),
                ) {
                    val label = if (engineAlerts.isNotEmpty()) {
                        "${stringResource(R.string.diag_tab_ai_engineer)} (${engineAlerts.size})"
                    } else {
                        stringResource(R.string.diag_tab_ai_engineer)
                    }
                    Text(label, maxLines = 1)
                }
            }
        }

        if (activeSection == DiagnosticsSection.AI_ENGINEER) {
            item {
                AiEngineerPanel(
                    telemetry = telemetry,
                    history = history,
                    preferences = preferences,
                    alerts = engineAlerts,
                    assessmentState = aiAssessmentState,
                    chatMessages = aiChatMessages,
                    chatState = aiChatState,
                    onAnalyzeEngine = onAnalyzeEngine,
                    onSendQuestion = onSendAiQuestion,
                    onClearChat = onClearAiChat,
                )
            }
        } else {
        // Active anomaly quick banner
        if (engineAlerts.isNotEmpty()) {
            val topAlert = engineAlerts.first()
            val alertColor = if (topAlert.severity == AlertSeverity.CRITICAL) palette.dangerCrimson else palette.warningAmber
            item {
                CockpitCard(borderColor = alertColor.copy(alpha = 0.7f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = alertColor,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${topAlert.title} · ${topAlert.reading}",
                                style = MaterialTheme.typography.titleSmall,
                                color = alertColor,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = topAlert.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(
                            onClick = {
                                activeSection = DiagnosticsSection.AI_ENGINEER
                                onAnalyzeEngine(topAlert)
                            },
                            modifier = Modifier.testTag("diag_ask_ai_button"),
                        ) {
                            Text("ASK AI")
                        }
                    }
                }
            }
        }

        // MIL / Check Engine status card
        item {
            val milColor = if (telemetry.milOn || dtcCodes.isNotEmpty()) palette.dangerCrimson else palette.okEmerald
            CockpitCard(borderColor = milColor.copy(alpha = 0.65f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(milColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (telemetry.milOn || dtcCodes.isNotEmpty()) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = milColor,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (telemetry.milOn || dtcCodes.isNotEmpty()) {
                                stringResource(R.string.diag_mil_on)
                            } else {
                                stringResource(R.string.diag_mil_off)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = milColor,
                            fontWeight = FontWeight.Bold,
                        )
                        val countSummary = when {
                            dtcCodes.isNotEmpty() -> "${dtcCodes.size} active code(s) read from ECU"
                            telemetry.dtcCount > 0 -> "${telemetry.dtcCount} stored code(s) reported by Mode 01"
                            !isLinkActive -> "Connect an OBD2 scanner to query fault codes"
                            else -> "All monitored systems report OK"
                        }
                        Text(
                            text = countSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        // Read / Clear action buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onReadDtcs,
                    enabled = isLinkActive && !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("read_dtc_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.diag_read_codes), style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    enabled = isLinkActive && !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("clear_dtc_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.dangerCrimson.copy(alpha = if (isLinkActive) 0.7f else 0.3f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.dangerCrimson),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.diag_clear_codes), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.bezelSurface,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }

        // DTC code list or empty state
        if (dtcCodes.isEmpty()) {
            item {
                CockpitCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = palette.accentCyan.copy(alpha = 0.75f),
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = stringResource(R.string.diag_no_codes_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = stringResource(R.string.diag_no_codes_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        } else {
            items(dtcCodes, key = { it.code }) { dtc ->
                DtcCard(dtc)
            }
        }

        // Collapsible raw ELM327 diagnostic console
        item {
            CockpitCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { terminalExpanded = !terminalExpanded }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("toggle_elm_terminal"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = palette.accentCyan,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.diag_raw_terminal).uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary,
                            )
                        }
                        Icon(
                            imageVector = if (terminalExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = palette.textSecondary,
                        )
                    }

                    AnimatedVisibility(visible = terminalExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Command input
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = commandInput,
                                    onValueChange = { commandInput = it.uppercase() },
                                    singleLine = true,
                                    placeholder = { Text("e.g. ATRV, 010C, 0100") },
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Characters,
                                        imeAction = ImeAction.Send,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            if (commandInput.isNotBlank() && isLinkActive) {
                                                onSendCommand(commandInput)
                                                commandInput = ""
                                            }
                                        },
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("terminal_command_input"),
                                )
                                IconButton(
                                    onClick = {
                                        if (commandInput.isNotBlank() && isLinkActive) {
                                            onSendCommand(commandInput)
                                            commandInput = ""
                                        }
                                    },
                                    enabled = isLinkActive && commandInput.isNotBlank(),
                                    modifier = Modifier.testTag("terminal_send_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send command",
                                        tint = if (isLinkActive) palette.accentCyan else palette.textSecondary,
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.dialFace)
                                    .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                            ) {
                                if (terminalLog.isEmpty()) {
                                    Text(
                                        text = "> No commands exchanged yet.",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textSecondary,
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        terminalLog.takeLast(16).forEach { entry ->
                                            Text(
                                                text = "> ${entry.command}  →  ${entry.response}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (entry.isError) palette.dangerCrimson else palette.okEmerald,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            if (terminalLog.isNotEmpty()) {
                                TextButton(
                                    onClick = onClearTerminal,
                                    modifier = Modifier.align(Alignment.End),
                                ) {
                                    Text("CLEAR LOG")
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun DtcCard(dtc: DtcCode) {
    val palette = LocalCockpitColors.current
    val badgeColor = when (dtc.severity) {
        DtcSeverity.CRITICAL -> palette.dangerCrimson
        DtcSeverity.WARNING -> palette.warningAmber
        DtcSeverity.INFO -> palette.accentCyan
    }
    CockpitCard(borderColor = badgeColor.copy(alpha = 0.65f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .border(1.dp, badgeColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = dtc.code,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dtc.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
                Text(
                    text = dtc.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textPrimary,
                )
            }
        }
    }
}
