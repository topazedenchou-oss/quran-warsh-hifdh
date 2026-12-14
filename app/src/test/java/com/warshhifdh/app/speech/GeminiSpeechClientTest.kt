package com.warshhifdh.app.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GeminiSpeechClientTest {

    @Test
    fun pcmFloatToWavBytesWritesValidRiffHeaderAndExpectedLength() {
        val samples = floatArrayOf(0.0f, 0.5f, -0.5f, 1.0f)
        val wav = GeminiSpeechClient.pcmFloatToWavBytes(samples, sampleRate = 16_000)

        assertEquals(44 + samples.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
    }

    @Test
    fun encodeBase64MatchesRfc4648Vectors() {
        assertEquals("", GeminiSpeechClient.encodeBase64(byteArrayOf()))
        assertEquals("Zg==", GeminiSpeechClient.encodeBase64("f".toByteArray()))
        assertEquals("Zm8=", GeminiSpeechClient.encodeBase64("fo".toByteArray()))
        assertEquals("Zm9v", GeminiSpeechClient.encodeBase64("foo".toByteArray()))
    }

    @Test
    fun parseAnalysisJsonHandlesMarkdownFencesAndPartialRecitation() {
        val raw = """
            ```json
            {
              "transcript": "الحمد لله رب العالمين",
              "lastEvaluatedIndex": 3,
              "errors": [
                { "idx": 2, "reason": "تشكيل غير دقيق على حرف الباء" }
              ],
              "feedbackAr": "أحسنت، انتبه لكسر الباء في كلمة رب."
            }
            ```
        """.trimIndent()

        val parsed = GeminiSpeechClient.parseAnalysisJson(raw, wordCount = 10)
        assertNotNull(parsed)
        assertEquals("الحمد لله رب العالمين", parsed!!.transcript)
        assertEquals(3, parsed.lastEvaluatedIndex)
        assertEquals(1, parsed.errorsByIndex.size)
        assertEquals("تشكيل غير دقيق على حرف الباء", parsed.errorsByIndex[2])
        assertTrue(parsed.feedbackAr.contains("أحسنت"))
    }

    @Test
    fun parseAnalysisJsonReturnsNullForInvalidJson() {
        assertNull(GeminiSpeechClient.parseAnalysisJson("not json at all", wordCount = 5))
        assertNull(GeminiSpeechClient.parseAnalysisJson("{}", wordCount = 0))
    }
}
