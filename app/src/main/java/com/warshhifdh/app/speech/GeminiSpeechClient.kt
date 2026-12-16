package com.warshhifdh.app.speech

import com.warshhifdh.app.domain.model.HifdhWordItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

data class GeminiRecitationAnalysis(
    val transcript: String,
    val lastEvaluatedIndex: Int,
    val errorsByIndex: Map<Int, String>,
    val feedbackAr: String
)

sealed class GeminiCallResult<out T> {
    data class Success<T>(val data: T) : GeminiCallResult<T>()
    data class Failure(val message: String) : GeminiCallResult<Nothing>()
}

@Singleton
class GeminiSpeechClient @Inject constructor() {

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val MAX_INLINE_WAV_BYTES = 14 * 1024 * 1024 // 14 Mo (~7 min à 16 kHz mono)
        private val LIVE_MODELS = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-3.5-flash"
        )
        private val ANALYSIS_MODELS = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-3.5-flash"
        )

        fun pcmFloatToWavBytes(samples: FloatArray, sampleRate: Int = 16_000): ByteArray {
            val pcmByteCount = samples.size * 2
            val out = ByteArrayOutputStream(44 + pcmByteCount)
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(36 + pcmByteCount)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1)
            header.putShort(1)
            header.putInt(sampleRate)
            header.putInt(sampleRate * 2)
            header.putShort(2)
            header.putShort(16)
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(pcmByteCount)
            out.write(header.array())

            val pcmBuf = ByteBuffer.allocate(pcmByteCount).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                val clamped = s.coerceIn(-1.0f, 1.0f)
                pcmBuf.putShort((clamped * 32767.0f).toInt().toShort())
            }
            out.write(pcmBuf.array())
            return out.toByteArray()
        }

        fun encodeBase64(bytes: ByteArray): String {
            if (bytes.isEmpty()) return ""
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            val sb = StringBuilder(((bytes.size + 2) / 3) * 4)
            var i = 0
            while (i < bytes.size) {
                val b0 = bytes[i].toInt() and 0xFF
                val hasB1 = i + 1 < bytes.size
                val hasB2 = i + 2 < bytes.size
                val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
                val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0

                val triple = (b0 shl 16) or (b1 shl 8) or b2
                sb.append(alphabet[(triple ushr 18) and 0x3F])
                sb.append(alphabet[(triple ushr 12) and 0x3F])
                sb.append(if (hasB1) alphabet[(triple ushr 6) and 0x3F] else '=')
                sb.append(if (hasB2) alphabet[triple and 0x3F] else '=')
                i += 3
            }
            return sb.toString()
        }

        fun buildAnalysisPrompt(
            expectedWords: List<HifdhWordItem>,
            precisionPct: Int
        ): String {
            val indexedWords = expectedWords.mapIndexed { idx, w -> "$idx:${w.textWarsh}" }.joinToString(" ")
            return """
                أنت محفظ ومصحح قرآن كريم متخصص في رواية ورش عن نافع من طريق الأزرق.
                استمع للتلاوة في الملف الصوتي المرفق وقارنها كلمة بكلمة مع قائمة الكلمات المتوقعة المرقمة (من 0 إلى ${expectedWords.size - 1}).
                مستوى الدقة المطلوب: $precisionPct% (عند 80-90% كن صارماً في الحركات والنطق والمدود؛ وعند 60-70% تساهل مع أخطاء النطق الطفيفة).
                قواعد مهمة:
                1. التلاوة قد تكون جزئية (قد يتوقف القارئ قبل نهاية القائمة): حدد lastEvaluatedIndex ليكون رقم آخر كلمة وصل إليها القارئ فعلياً. الكلمات بعد lastEvaluatedIndex لم تُقرأ بعد ولا تعتبر أخطاء.
                2. في الحقل errors أدرج فقط الكلمات التي أخطأ فيها القارئ أو تركها أو بدّلها بين 0 و lastEvaluatedIndex، مع سبب مختصر بالعربية لكل كلمة في reason.
                3. أعد النتيجة بصيغة JSON صالحة فقط مطابقة لهذا الشكل:
                {"transcript":"النص المسموع","lastEvaluatedIndex":0,"errors":[{"idx":0,"reason":"سبب مختصر"}],"feedbackAr":"ملاحظة توجيهية قصيرة بالعربية"}
                
                الكلمات المتوقعة:
                $indexedWords
            """.trimIndent()
        }

        fun parseAnalysisJson(rawText: String, wordCount: Int): GeminiRecitationAnalysis? {
            if (rawText.isBlank() || wordCount <= 0) return null
            val cleaned = rawText
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            return runCatching {
                val obj = JSONObject(cleaned)
                val transcript = obj.optString("transcript", "").trim()
                val rawLastIdx = obj.optInt("lastEvaluatedIndex", -1)
                val lastIdx = rawLastIdx.coerceIn(-1, wordCount - 1)
                val feedback = obj.optString("feedbackAr", "").trim()
                val errorsMap = mutableMapOf<Int, String>()
                val errorsArray = obj.optJSONArray("errors")
                if (errorsArray != null) {
                    for (k in 0 until errorsArray.length()) {
                        val errObj = errorsArray.optJSONObject(k) ?: continue
                        val idx = errObj.optInt("idx", -1)
                        if (idx in 0 until wordCount) {
                            val reason = errObj.optString("reason", "").trim()
                                .ifBlank { "خطأ أو نسيان في التلاوة" }
                            errorsMap[idx] = reason
                        }
                    }
                }
                GeminiRecitationAnalysis(
                    transcript = transcript,
                    lastEvaluatedIndex = lastIdx,
                    errorsByIndex = errorsMap,
                    feedbackAr = feedback
                )
            }.getOrNull()
        }
    }

    suspend fun transcribeChunk(
        samples: FloatArray,
        apiKey: String,
        contextPrompt: String = ""
    ): String = withContext(Dispatchers.IO) {
        // [LLM API COMMENTED - LOCAL ONLY]
        return@withContext ""
        /*
        if (samples.isEmpty() || apiKey.isBlank()) return@withContext ""
        val wavBytes = pcmFloatToWavBytes(samples)
        val audioB64 = encodeBase64(wavBytes)

        val prompt = buildString {
            append("انسخ فقط الكلمات العربية القرآنية المسموعة في هذا المقطع الصوتي بدقة، بدون أي شرح أو علامات ترقيم. ")
            append("إذا كان المقطع صمتاً أو ضوضاء فقط فأرجع نصاً فارغاً.")
            if (contextPrompt.isNotBlank()) {
                append(" السياق السابق: ").append(contextPrompt.takeLast(120))
            }
        }

        val payload = buildAudioGeneratePayload(
            prompt = prompt,
            audioBase64 = audioB64,
            jsonMode = false,
            maxOutputTokens = 256
        )

        for (model in LIVE_MODELS) {
            when (val res = callGenerateContent(model, apiKey, payload, timeoutMs = 15_000)) {
                is GeminiCallResult.Success -> return@withContext res.data.trim()
                is GeminiCallResult.Failure -> continue
            }
        }
        ""
        */
    }

    suspend fun analyzeFullRecitation(
        wavFile: File,
        expectedWords: List<HifdhWordItem>,
        precisionPct: Int,
        apiKey: String
    ): GeminiCallResult<GeminiRecitationAnalysis> = withContext(Dispatchers.IO) {
        // [LLM API COMMENTED - LOCAL ONLY]
        return@withContext GeminiCallResult.Failure("الوضع المحلي فقط مفعّل (تم تعطيل Gemini API)")
        /*
        if (apiKey.isBlank()) {
            return@withContext GeminiCallResult.Failure("مفتاح Gemini API غير موجود")
        }
        if (!wavFile.exists() || wavFile.length() <= 44L) {
            return@withContext GeminiCallResult.Failure("ملف التسجيل فارغ")
        }
        if (wavFile.length() > MAX_INLINE_WAV_BYTES) {
            return@withContext GeminiCallResult.Failure("التسجيل طويل جداً للإرسال المباشر، سيتم استخدام التحليل المحلي السريع")
        }
        if (expectedWords.isEmpty()) {
            return@withContext GeminiCallResult.Failure("لا توجد كلمات متوقعة")
        }

        val audioBytes = wavFile.readBytes()
        val audioB64 = encodeBase64(audioBytes)
        val prompt = buildAnalysisPrompt(expectedWords, precisionPct)

        val payload = buildAudioGeneratePayload(
            prompt = prompt,
            audioBase64 = audioB64,
            jsonMode = true,
            maxOutputTokens = 2048
        )

        var lastError = "تعذر الاتصال بخدمة Gemini"
        for (model in ANALYSIS_MODELS) {
            when (val res = callGenerateContent(model, apiKey, payload, timeoutMs = 20_000)) {
                is GeminiCallResult.Success -> {
                    val parsed = parseAnalysisJson(res.data, expectedWords.size)
                    if (parsed != null) {
                        return@withContext GeminiCallResult.Success(parsed)
                    }
                    lastError = "تنسيق استجابة غير صالح من النموذج"
                }
                is GeminiCallResult.Failure -> {
                    lastError = res.message
                }
            }
        }
        GeminiCallResult.Failure(lastError)
        */
    }

    private fun buildAudioGeneratePayload(
        prompt: String,
        audioBase64: String,
        jsonMode: Boolean,
        maxOutputTokens: Int
    ): String {
        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "audio/wav")
                        .put("data", audioBase64)
                )
            )
        }
        val content = JSONObject()
            .put("role", "user")
            .put("parts", parts)

        val genConfig = JSONObject()
            .put("temperature", 0.0)
            .put("maxOutputTokens", maxOutputTokens)
        if (jsonMode) {
            genConfig.put("responseMimeType", "application/json")
        }

        return JSONObject()
            .put("contents", JSONArray().put(content))
            .put("generationConfig", genConfig)
            .toString()
    }

    private fun callGenerateContent(
        model: String,
        apiKey: String,
        payloadJson: String,
        timeoutMs: Int
    ): GeminiCallResult<String> {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$BASE_URL/$model:generateContent")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", apiKey.trim())
            }
            conn.outputStream.use { os ->
                os.write(payloadJson.toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val errMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                return GeminiCallResult.Failure("HTTP $code: ${errMsg.ifBlank { body.take(160) }}")
            }

            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates")
            val firstCandidate = candidates?.optJSONObject(0)
            val parts = firstCandidate?.optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val txt = parts.optJSONObject(i)?.optString("text").orEmpty()
                    if (txt.isNotBlank()) {
                        if (sb.isNotEmpty()) sb.append(' ')
                        sb.append(txt)
                    }
                }
            }
            GeminiCallResult.Success(sb.toString())
        } catch (e: Exception) {
            GeminiCallResult.Failure(e.message ?: "خطأ في الشبكة")
        } finally {
            conn?.disconnect()
        }
    }
}
