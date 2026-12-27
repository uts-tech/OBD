package com.example.data.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "EngineAiAssistant"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val ENGINE_ENGINEER_SYSTEM_PROMPT = """
You are ApexOBD AI Engineer, a concise automotive and two-wheeler engine diagnostics specialist embedded inside a live OBD2 dashboard.
Rules:
1. Always ground your reasoning in the exact telemetry numbers, trends, fuel type, vehicle category (car vs two-wheeler), and DTC codes provided in the prompt.
2. Explain cause-and-effect clearly (for example, how rising coolant temperature relates to low speed airflow, radiator fan, thermostat, low coolant, or sustained high load).
3. Always prioritize safety: if overheating, charging loss, or severe fault conditions appear on live data, advise pulling over safely before inspecting.
4. Keep responses crisp, structured, and easy to glance at.
5. If DATA SOURCE says SAFETY SIMULATION MODE, explicitly mention that the readings are synthetic bench data so the user never mistakes them for a real vehicle problem.
6. Never fabricate readings that say N/A or are not in the snapshot; state what additional check or PID would clarify it.
"""

data class EngineAiAssessment(
    val overallStatus: String,
    val headline: String,
    val reasoning: String,
    val likelyCauses: List<String>,
    val recommendedActions: List<String>,
    val urgency: String,
    val analyzedAtMs: Long = System.currentTimeMillis(),
)

data class AiChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
)

sealed interface AiAssessmentUiState {
    data object Idle : AiAssessmentUiState
    data object Loading : AiAssessmentUiState
    data class Success(val assessment: EngineAiAssessment) : AiAssessmentUiState
    data class Error(val message: String) : AiAssessmentUiState
}

sealed interface AiChatUiState {
    data object Idle : AiChatUiState
    data object Loading : AiChatUiState
    data object Streaming : AiChatUiState
    data class Error(val message: String) : AiChatUiState
}

class EngineAiAssistant {

    private val assessmentSchema = Schema.obj(
        properties = mapOf(
            "overallStatus" to Schema.enumeration(
                values = listOf("NORMAL", "WATCH", "WARNING", "CRITICAL"),
                description = "Overall engine health classification based on the telemetry.",
            ),
            "headline" to Schema.string(
                description = "Short 5-10 word diagnostic verdict.",
            ),
            "reasoning" to Schema.string(
                description = "Clear explanation connecting the live sensor readings, trends, vehicle type, and fuel.",
            ),
            "likelyCauses" to Schema.array(
                items = Schema.string(),
                description = "Top 2-4 plausible root causes ordered by likelihood.",
            ),
            "recommendedActions" to Schema.array(
                items = Schema.string(),
                description = "Top 2-4 concrete checks or driver actions ordered by safety priority.",
            ),
            "urgency" to Schema.string(
                description = "Short action guidance such as Safe to continue, Monitor closely, or Pull over safely.",
            ),
        ),
    )

    private val sharedSystemInstruction = content { text(ENGINE_ENGINEER_SYSTEM_PROMPT) }

    private fun analysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = assessmentSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = analysisConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction,
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = analysisConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction,
        )
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = chatConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction,
        )
    }

    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = chatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction,
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeTelemetry(
        telemetryContext: String,
        focusAlert: EngineAlert? = null,
    ): EngineAiAssessment {
        val focusInstruction = if (focusAlert != null) {
            "Focus your reasoning specifically on this triggered warning: [${focusAlert.severity.name}] ${focusAlert.title} (${focusAlert.reading}) — ${focusAlert.summary}. Cross-check it against all other parameters."
        } else {
            "Evaluate the overall health of the engine across all available live parameters and trends. Highlight any early warnings or abnormal correlations."
        }

        val prompt = """
            $telemetryContext

            TASK: $focusInstruction
        """.trimIndent()

        val jsonString = runWithFallback(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI Engineer returned an empty analysis.")
        }

        val json = JSONObject(jsonString)
        val causesArr = json.optJSONArray("likelyCauses")
        val actionsArr = json.optJSONArray("recommendedActions")
        val causes = buildList {
            if (causesArr != null) {
                for (i in 0 until causesArr.length()) {
                    add(causesArr.getString(i))
                }
            }
        }
        val actions = buildList {
            if (actionsArr != null) {
                for (i in 0 until actionsArr.length()) {
                    add(actionsArr.getString(i))
                }
            }
        }
        return EngineAiAssessment(
            overallStatus = json.optString("overallStatus", "NORMAL"),
            headline = json.optString("headline", "Telemetry Analysis Complete"),
            reasoning = json.optString("reasoning", ""),
            likelyCauses = causes,
            recommendedActions = actions,
            urgency = json.optString("urgency", "Monitor closely"),
        )
    }

    suspend fun sendChatMessageStream(
        history: List<Content>,
        telemetryContext: String,
        userQuestion: String,
        onDelta: (String) -> Unit,
    ): String {
        val contextualPrompt = """
            $telemetryContext

            USER QUESTION: $userQuestion
        """.trimIndent()

        return runWithFallback(
            primary = primaryChatModel,
            fallback = fallbackChatModel,
        ) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
    }
}
