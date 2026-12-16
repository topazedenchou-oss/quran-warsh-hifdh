package com.warshhifdh.app.speech

import com.warshhifdh.app.domain.model.HifdhWordItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class OpenRouterChunkResult(
    val transcript: String,
    val paymentRequired: Boolean = false
)

sealed class OpenRouterAnalysisResult {
    data class Success(val data: GeminiRecitationAnalysis) : OpenRouterAnalysisResult()
    data class PaymentRequired(val message: String) : OpenRouterAnalysisResult()
    data class Failure(val message: String) : OpenRouterAnalysisResult()
}

@Singleton
class OpenRouterSpeechClient @Inject constructor() {

    companion object {
        private const val ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
        private const val MAX_INLINE_WAV_BYTES = 14 * 1024 * 1024
        private val AUDIO_MODELS = listOf(
            "google/gemini-2.5-flash-lite",
            "google/gemini-3.5-flash-lite",
            "google/gemini-3-flash-preview"
        )
        val FREE_TEXT_MODELS = listOf(
            "nvidia/nemotron-3.5-lightning:free",
            "google/gemma-4-26b-a4b-it:free",
            "google/gemma-4-31b-it:free",
            "openrouter/free",
            "meta/muse-ember-1.1:free"
        )

        fun buildAudioChatPayload(
            model: String,
            prompt: String,
            audioBase64: String,
            maxTokens: Int
        ): String {
            val contentArray = JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", prompt))
                put(
                    JSONObject()
                        .put("type", "input_audio")
                        .put(
                            "input_audio",
                            JSONObject()
                                .put("data", audioBase64)
                                .put("format", "wav")
                        )
                )
            }
            val msg = JSONObject()
                .put("role", "user")
                .put("content", contentArray)

            return JSONObject()
                .put("model", model)
                .put("temperature", 0.0)
                .put("max_tokens", maxTokens)
                .put("messages", JSONArray().put(msg))
                .toString()
        }

        fun buildTextChatPayload(
            model: String,
            prompt: String,
            maxTokens: Int,
            disableReasoning: Boolean = true
        ): String {
            val msg = JSONObject()
                .put("role", "user")
                .put("content", prompt)

            val root = JSONObject()
                .put("model", model)
                .put("temperature", 0.0)
                .put("max_tokens", maxTokens)
                .put("messages", JSONArray().put(msg))
            if (disableReasoning) {
                root.put("reasoning", JSONObject().put("enabled", false))
            }
            return root.toString()
        }

        fun extractMessageText(responseJson: String): String {
            return runCatching {
                val root = JSONObject(responseJson)
                val choices = root.optJSONArray("choices") ?: return ""
                val msg = choices.optJSONObject(0)?.optJSONObject("message") ?: return ""
                msg.optString("content", "").trim()
            }.getOrDefault("")
        }
    }

    suspend fun transcribeChunk(
        samples: FloatArray,
        apiKey: String,
        contextPrompt: String = ""
    ): OpenRouterChunkResult = withContext(Dispatchers.IO) {
        // [LLM API COMMENTED - LOCAL ONLY]
        return@withContext OpenRouterChunkResult("")
        /*
        if (samples.isEmpty() || apiKey.isBlank()) {
            return@withContext OpenRouterChunkResult("")
        }
        val wavBytes = GeminiSpeechClient.pcmFloatToWavBytes(samples)
        val audioB64 = GeminiSpeechClient.encodeBase64(wavBytes)

        val prompt = buildString {
            append("انسخ فقط الكلمات العربية القرآنية المسموعة في هذا المقطع الصوتي بدون شرح أو ترقيم. ")
            append("إذا كان صمتاً فقط فأعد نصاً فارغاً.")
            if (contextPrompt.isNotBlank()) {
                append(" السياق السابق: ").append(contextPrompt.takeLast(120))
            }
        }

        for (model in AUDIO_MODELS) {
            val payload = buildAudioChatPayload(model, prompt, audioB64, maxTokens = 256)
            val resp = callChatCompletions(apiKey, payload, timeoutMs = 15_000)
            if (resp.httpCode == 402) {
                return@withContext OpenRouterChunkResult("", paymentRequired = true)
            }
            if (resp.httpCode in 200..299 && resp.bodyText.isNotBlank()) {
                return@withContext OpenRouterChunkResult(resp.bodyText.trim())
            }
        }
        OpenRouterChunkResult("")
        */
    }

    suspend fun analyzeFullRecitation(
        wavFile: File,
        expectedWords: List<HifdhWordItem>,
        precisionPct: Int,
        apiKey: String
    ): OpenRouterAnalysisResult = withContext(Dispatchers.IO) {
        // [LLM API COMMENTED - LOCAL ONLY]
        return@withContext OpenRouterAnalysisResult.Failure("الوضع المحلي فقط مفعّل (تم تعطيل OpenRouter API)")
        /*
        if (apiKey.isBlank()) {
            return@withContext OpenRouterAnalysisResult.Failure("مفتاح OpenRouter غير موجود")
        }
        if (!wavFile.exists() || wavFile.length() <= 44L) {
            return@withContext OpenRouterAnalysisResult.Failure("ملف التسجيل فارغ")
        }
        if (wavFile.length() > MAX_INLINE_WAV_BYTES) {
            return@withContext OpenRouterAnalysisResult.Failure("التسجيل طويل جداً للإرسال المباشر")
        }
        if (expectedWords.isEmpty()) {
            return@withContext OpenRouterAnalysisResult.Failure("لا توجد كلمات متوقعة")
        }

        val audioB64 = GeminiSpeechClient.encodeBase64(wavFile.readBytes())
        val prompt = GeminiSpeechClient.buildAnalysisPrompt(expectedWords, precisionPct)

        var lastError = "تعذر الاتصال بـ OpenRouter"
        for (model in AUDIO_MODELS) {
            val payload = buildAudioChatPayload(model, prompt, audioB64, maxTokens = 2048)
            val resp = callChatCompletions(apiKey, payload, timeoutMs = 20_000)
            if (resp.httpCode == 402) {
                return@withContext OpenRouterAnalysisResult.PaymentRequired(resp.errorMessage)
            }
            if (resp.httpCode in 200..299) {
                val parsed = GeminiSpeechClient.parseAnalysisJson(resp.bodyText, expectedWords.size)
                if (parsed != null) {
                    return@withContext OpenRouterAnalysisResult.Success(parsed)
                }
                lastError = "تنسيق استجابة غير صالح"
            } else {
                lastError = resp.errorMessage.ifBlank { "HTTP ${resp.httpCode}" }
            }
        }
        OpenRouterAnalysisResult.Failure(lastError)
        */
    }

    suspend fun evaluateTranscriptFeedback(
        transcript: String,
        expectedWords: List<HifdhWordItem>,
        lastEvaluatedIndex: Int,
        missedWords: List<HifdhWordItem>,
        apiKey: String
    ): String = withContext(Dispatchers.IO) {
        // [LLM API COMMENTED - LOCAL ONLY]
        return@withContext ""
        /*
        if (transcript.isBlank() || apiKey.isBlank() || lastEvaluatedIndex < 0) return@withContext ""
        val snippet = expectedWords.take((lastEvaluatedIndex + 1).coerceAtMost(120))
            .joinToString(" ") { it.textWarsh }
        val missedList = missedWords.take(12).joinToString("، ") { it.textWarsh }
        val prompt = """
            أنت محفظ قرآن كريم (رواية ورش). قدّم ملاحظة توجيهية قصيرة بالعربية فقط (جملة أو جملتين، بدون إنجليزية) بناءً على المقارنة:
            النص المتوقع: $snippet
            النص المسموع: $transcript
            الكلمات الناقصة أو المخطوء فيها: ${missedList.ifBlank { "لا توجد" }}
        """.trimIndent()

        for (model in FREE_TEXT_MODELS) {
            val payload = buildTextChatPayload(model, prompt, maxTokens = 220, disableReasoning = true)
            var resp = callChatCompletions(apiKey, payload, timeoutMs = 12_000)
            if (resp.httpCode == 400) {
                val fallbackPayload = buildTextChatPayload(model, prompt, maxTokens = 220, disableReasoning = false)
                resp = callChatCompletions(apiKey, fallbackPayload, timeoutMs = 12_000)
            }
            if (resp.httpCode in 200..299 && resp.bodyText.isNotBlank()) {
                return@withContext resp.bodyText.trim()
            }
        }
        ""
        */
    }

    private data class HttpCallOutcome(
        val httpCode: Int,
        val bodyText: String = "",
        val errorMessage: String = ""
    )

    private fun callChatCompletions(
        apiKey: String,
        payloadJson: String,
        timeoutMs: Int
    ): HttpCallOutcome {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                setRequestProperty("HTTP-Referer", "https://github.com/topazedenchou-oss/quran-warsh-hifdh")
                setRequestProperty("X-Title", "Quran Warsh Hifdh")
            }
            conn.outputStream.use { os ->
                os.write(payloadJson.toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val rawBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                HttpCallOutcome(code, bodyText = extractMessageText(rawBody))
            } else {
                val errMsg = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                HttpCallOutcome(code, errorMessage = errMsg.ifBlank { rawBody.take(160) })
            }
        } catch (e: Exception) {
            HttpCallOutcome(-1, errorMessage = e.message ?: "خطأ في الشبكة")
        } finally {
            conn?.disconnect()
        }
    }
}
