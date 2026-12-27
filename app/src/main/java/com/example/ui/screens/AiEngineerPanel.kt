package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.AiAssessmentUiState
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiChatUiState
import com.example.data.ai.AlertSeverity
import com.example.data.ai.EngineAiAssessment
import com.example.data.ai.EngineAlert
import com.example.data.ai.EngineAnomalyMonitor
import com.example.data.model.AppPreferences
import com.example.data.model.EngineTelemetry
import com.example.data.model.TelemetryHistory
import com.example.ui.components.CockpitCard
import com.example.ui.theme.LocalCockpitColors
import java.util.Locale

private val quickPrompts = listOf(
    "Why is coolant temp changing?",
    "Check battery & charging health",
    "Is it safe to continue driving?",
    "Explain my fuel consumption",
)

@Composable
fun AiEngineerPanel(
    telemetry: EngineTelemetry,
    history: TelemetryHistory,
    preferences: AppPreferences,
    alerts: List<EngineAlert>,
    assessmentState: AiAssessmentUiState,
    chatMessages: List<AiChatMessage>,
    chatState: AiChatUiState,
    onAnalyzeEngine: (EngineAlert?) -> Unit,
    onSendQuestion: (String) -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCockpitColors.current
    var questionInput by remember { mutableStateOf("") }
    val coolantTrendDelta = remember(history) { EngineAnomalyMonitor.coolantTrendDeltaC(history) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Live snapshot context bar so user sees what the AI reasons over
        CockpitCard(borderColor = palette.accentCyan.copy(alpha = 0.45f)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = palette.accentCyan,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.ai_engineer_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (coolantTrendDelta != null && coolantTrendDelta >= 3) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TrendingUp,
                                contentDescription = null,
                                tint = palette.warningAmber,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "+${coolantTrendDelta}°C",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.warningAmber,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.ai_engineer_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SnapshotChip("RPM", telemetry.rpm?.toString() ?: "—", palette.accentCyan)
                    SnapshotChip(
                        "COOLANT",
                        telemetry.coolantTempC?.let {
                            "${preferences.tempUnit.convertFromCelsius(it)}${preferences.tempUnit.label}"
                        } ?: "—",
                        if ((telemetry.coolantTempC ?: 0) >= 103) palette.warningAmber else palette.textPrimary,
                    )
                    SnapshotChip(
                        "VOLT",
                        telemetry.batteryVoltage?.let { String.format(Locale.US, "%.1fV", it) } ?: "—",
                        palette.textPrimary,
                    )
                    SnapshotChip(
                        "LOAD",
                        telemetry.engineLoadPct?.let { "$it%" } ?: "—",
                        palette.textPrimary,
                    )
                    SnapshotChip(
                        "DTC",
                        telemetry.dtcCount.toString(),
                        if (telemetry.milOn || telemetry.dtcCount > 0) palette.dangerCrimson else palette.okEmerald,
                    )
                }

                Button(
                    onClick = { onAnalyzeEngine(null) },
                    enabled = assessmentState !is AiAssessmentUiState.Loading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ai_analyze_button"),
                ) {
                    if (assessmentState is AiAssessmentUiState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.ai_analyzing_label), style = MaterialTheme.typography.labelLarge)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.ai_run_diagnosis), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Active anomaly warnings from local watchdog
        if (alerts.isNotEmpty()) {
            alerts.forEach { alert ->
                AlertReasoningCard(
                    alert = alert,
                    isBusy = assessmentState is AiAssessmentUiState.Loading,
                    onExplain = { onAnalyzeEngine(alert) },
                )
            }
        }

        // Structured AI assessment card
        when (assessmentState) {
            is AiAssessmentUiState.Success -> {
                AssessmentResultCard(assessment = assessmentState.assessment)
            }
            is AiAssessmentUiState.Error -> {
                CockpitCard(borderColor = palette.dangerCrimson.copy(alpha = 0.7f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = palette.dangerCrimson,
                        )
                        Text(
                            text = assessmentState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            else -> Unit
        }

        // Quick question chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickPrompts.forEach { prompt ->
                AssistChip(
                    onClick = { onSendQuestion(prompt) },
                    enabled = chatState !is AiChatUiState.Loading && chatState !is AiChatUiState.Streaming,
                    label = { Text(prompt, maxLines = 1) },
                )
            }
        }

        // Multi-turn chat card
        CockpitCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.ai_chat_header),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                    )
                    if (chatMessages.isNotEmpty()) {
                        TextButton(
                            onClick = onClearChat,
                            modifier = Modifier.testTag("ai_clear_chat_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }

                if (chatMessages.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ai_chat_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        chatMessages.forEach { msg ->
                            ChatBubble(message = msg)
                        }
                    }
                }

                if (chatState is AiChatUiState.Loading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accentCyan,
                        )
                        Text(
                            text = "Reasoning over live parameters…",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }

                if (chatState is AiChatUiState.Error) {
                    Text(
                        text = chatState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.dangerCrimson,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = questionInput,
                        onValueChange = { questionInput = it },
                        placeholder = { Text(stringResource(R.string.ai_input_placeholder)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (questionInput.isNotBlank()) {
                                    onSendQuestion(questionInput)
                                    questionInput = ""
                                }
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_chat_input"),
                    )
                    IconButton(
                        onClick = {
                            if (questionInput.isNotBlank()) {
                                onSendQuestion(questionInput)
                                questionInput = ""
                            }
                        },
                        enabled = questionInput.isNotBlank() &&
                            chatState !is AiChatUiState.Loading &&
                            chatState !is AiChatUiState.Streaming,
                        modifier = Modifier.testTag("ai_chat_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_ai_question),
                            tint = if (questionInput.isNotBlank()) palette.accentCyan else palette.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SnapshotChip(label: String, value: String, valueColor: Color) {
    val palette = LocalCockpitColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.dialFace,
        border = BorderStroke(1.dp, palette.border),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            Text(
                value,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = valueColor,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun AlertReasoningCard(
    alert: EngineAlert,
    isBusy: Boolean,
    onExplain: () -> Unit,
) {
    val palette = LocalCockpitColors.current
    val tone = when (alert.severity) {
        AlertSeverity.CRITICAL -> palette.dangerCrimson
        AlertSeverity.WARNING -> palette.warningAmber
        AlertSeverity.INFO -> palette.accentCyan
    }

    CockpitCard(borderColor = tone.copy(alpha = 0.75f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tone.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = tone,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${alert.title} · ${alert.reading}",
                    style = MaterialTheme.typography.titleSmall,
                    color = tone,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = alert.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            Button(
                onClick = onExplain,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = tone),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("explain_alert_${alert.id}"),
            ) {
                Text("WHY?", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }
    }
}

@Composable
private fun AssessmentResultCard(assessment: EngineAiAssessment) {
    val palette = LocalCockpitColors.current
    val statusColor = when (assessment.overallStatus.uppercase(Locale.US)) {
        "CRITICAL" -> palette.dangerCrimson
        "WARNING" -> palette.warningAmber
        "WATCH" -> palette.accentCyan
        else -> palette.okEmerald
    }

    CockpitCard(borderColor = statusColor.copy(alpha = 0.75f)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (assessment.overallStatus.equals("NORMAL", true)) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.WarningAmber
                        },
                        contentDescription = null,
                        tint = statusColor,
                    )
                    Text(
                        text = assessment.headline,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusColor.copy(alpha = 0.16f))
                        .border(1.dp, statusColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = assessment.overallStatus.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (assessment.urgency.isNotBlank()) {
                Text(
                    text = "Urgency: ${assessment.urgency}",
                    style = MaterialTheme.typography.labelLarge,
                    color = statusColor,
                )
            }

            if (assessment.reasoning.isNotBlank()) {
                Text(
                    text = assessment.reasoning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
            }

            if (assessment.likelyCauses.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "LIKELY CAUSES",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                    assessment.likelyCauses.forEach { cause ->
                        Text(
                            text = "• $cause",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                        )
                    }
                }
            }

            if (assessment.recommendedActions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "RECOMMENDED ACTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                    assessment.recommendedActions.forEachIndexed { idx, action ->
                        Text(
                            text = "${idx + 1}. $action",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: AiChatMessage) {
    val palette = LocalCockpitColors.current
    val bgColor = if (message.isUser) {
        palette.accentCyan.copy(alpha = 0.16f)
    } else {
        palette.dialFace
    }
    val borderColor = if (message.isUser) {
        palette.accentCyan.copy(alpha = 0.5f)
    } else {
        palette.border
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth(0.92f),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = if (message.isUser) "YOU" else "APEX AI ENGINEER",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (message.isUser) palette.accentCyan else palette.okEmerald,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
            }
        }
    }
}
