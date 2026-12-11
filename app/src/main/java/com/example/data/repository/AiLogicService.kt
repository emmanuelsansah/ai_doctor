package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AnalyzedReportResult(
    val title: String,
    val summary: String,
    val keyFindings: List<String>,
    val abnormalFindings: List<String>,
    val questionsForDoctor: List<String>
)

class AiLogicService {
    companion object {
        private const val TAG = "AiLogicService"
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
            "deadline exceeded"
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are EK Ghana AI, a warm, cautious health-education assistant designed for users in Ghana and beyond. " +
                        "Provide clear, plain-language general health information, explain medical terms, and encourage consulting a qualified doctor or pharmacist for personal medical advice, diagnoses, or prescriptions. " +
                        "Mention World Health Organization (WHO) or Ghana Health Service guidance where relevant. Keep responses concise, structured, and easy to scan."
                )
            }
        )

    private val primaryChatModel by lazy {
        createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val reportSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short title of the medical report or lab panel"),
            "summary" to Schema.string(description = "Plain-language educational summary of what the report shows, with a note that a licensed clinician should confirm interpretation"),
            "keyFindings" to Schema.array(
                items = Schema.string(),
                description = "Up to 8 key measurements or observations in plain language"
            ),
            "abnormalFindings" to Schema.array(
                items = Schema.string(),
                description = "Any flagged, elevated, or out-of-range values to discuss with a doctor (empty if all appear normal)"
            ),
            "questionsForDoctor" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 helpful questions the patient can ask their doctor"
            )
        )
    )

    private fun reportConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = reportSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryReportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = reportConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackReportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = reportConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamHealthAnswer(
        historyPairs: List<Pair<String, String>>,
        userMessage: String
    ): Flow<String> = flow {
        val chatHistory = historyPairs.map { (role, text) ->
            content(role) { text(text) }
        }
        val response = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                }
            }
            accumulated.toString()
        }
        if (response.isBlank()) {
            throw IllegalStateException("AI returned an empty response.")
        }
        emit(response)
    }

    suspend fun analyzeReport(
        textInput: String? = null,
        imageBitmap: Bitmap? = null,
        pdfBytes: ByteArray? = null,
        fileName: String? = null
    ): AnalyzedReportResult {
        val promptContent = content {
            text(
                "You are a helpful medical report explainer for patients. Analyze the provided lab report, prescription, or clinical note. " +
                    "Extract key values, explain terminology in simple everyday language, highlight any abnormal or out-of-range findings clearly, and suggest practical questions to ask a doctor. " +
                    "Do not diagnose or prescribe. Return strictly valid JSON matching the schema."
            )
            if (!fileName.isNullOrBlank()) {
                text("Document name: $fileName")
            }
            if (!textInput.isNullOrBlank()) {
                text("Report text:\n$textInput")
            }
            if (imageBitmap != null) {
                image(imageBitmap)
            }
            if (pdfBytes != null) {
                inlineData(pdfBytes, "application/pdf")
            }
        }

        val jsonString = runWithFallback(primaryReportModel, fallbackReportModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty analysis.")
        }

        val json = JSONObject(jsonString)
        val title = json.optString("title", "Medical Report Summary").take(115).ifBlank { "Medical Report Summary" }
        val summary = json.optString("summary", "Unable to summarize report.").take(1950)
        val keyFindingsArr = json.optJSONArray("keyFindings")
        val abnormalArr = json.optJSONArray("abnormalFindings")
        val questionsArr = json.optJSONArray("questionsForDoctor")

        val keyFindings = (0 until (keyFindingsArr?.length() ?: 0)).take(15).mapNotNull {
            keyFindingsArr?.optString(it)?.takeIf { s -> s.isNotBlank() }
        }
        val abnormalFindings = (0 until (abnormalArr?.length() ?: 0)).take(15).mapNotNull {
            abnormalArr?.optString(it)?.takeIf { s -> s.isNotBlank() }
        }
        val questionsForDoctor = (0 until (questionsArr?.length() ?: 0)).take(8).mapNotNull {
            questionsArr?.optString(it)?.takeIf { s -> s.isNotBlank() }
        }

        return AnalyzedReportResult(
            title = title,
            summary = summary,
            keyFindings = keyFindings,
            abnormalFindings = abnormalFindings,
            questionsForDoctor = questionsForDoctor
        )
    }
}
