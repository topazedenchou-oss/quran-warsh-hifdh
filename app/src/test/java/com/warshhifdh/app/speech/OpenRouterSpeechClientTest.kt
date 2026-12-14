package com.warshhifdh.app.speech

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenRouterSpeechClientTest {

    @Test
    fun buildAudioChatPayloadFollowsInputAudioSchema() {
        val payload = OpenRouterSpeechClient.buildAudioChatPayload(
            model = "google/gemini-2.5-flash-lite",
            prompt = "Transcribe",
            audioBase64 = "UklGRg==",
            maxTokens = 256
        )
        val obj = JSONObject(payload)
        assertEquals("google/gemini-2.5-flash-lite", obj.getString("model"))
        val content = obj.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("text", content.getJSONObject(0).getString("type"))
        val audioPart = content.getJSONObject(1)
        assertEquals("input_audio", audioPart.getString("type"))
        assertEquals("wav", audioPart.getJSONObject("input_audio").getString("format"))
        assertEquals("UklGRg==", audioPart.getJSONObject("input_audio").getString("data"))
    }

    @Test
    fun buildTextChatPayloadSupportsReasoningToggleAndFreeModels() {
        assertTrue(OpenRouterSpeechClient.FREE_TEXT_MODELS.first().endsWith(":free"))

        val withNoReasoning = JSONObject(
            OpenRouterSpeechClient.buildTextChatPayload(
                model = "nvidia/nemotron-3.5-lightning:free",
                prompt = "Check",
                maxTokens = 200,
                disableReasoning = true
            )
        )
        assertTrue(withNoReasoning.has("reasoning"))
        assertFalse(withNoReasoning.getJSONObject("reasoning").getBoolean("enabled"))

        val plain = JSONObject(
            OpenRouterSpeechClient.buildTextChatPayload(
                model = "openrouter/free",
                prompt = "Check",
                maxTokens = 200,
                disableReasoning = false
            )
        )
        assertFalse(plain.has("reasoning"))
    }

    @Test
    fun extractMessageTextParsesChoicesContent() {
        val resp = """
            {
              "choices": [
                { "message": { "role": "assistant", "content": "بسم الله الرحمن الرحيم" } }
              ]
            }
        """.trimIndent()
        assertEquals("بسم الله الرحمن الرحيم", OpenRouterSpeechClient.extractMessageText(resp))
    }
}
