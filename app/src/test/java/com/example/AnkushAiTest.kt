package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.buildAlternatingChatHistory
import com.example.data.firebase.buildCompanionSystemPrompt
import com.example.data.firebase.getAppCheckDebugToken
import com.example.data.firebase.mapAiErrorToUserMessage
import com.example.data.model.ChatMessage
import com.example.data.model.LanguagePreference
import com.example.data.model.MemoryCategory
import com.example.data.model.MemorySource
import com.example.data.model.MessageRole
import com.example.data.model.PersonalityMode
import com.example.data.model.VoiceGender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnkushAiTest {

    @Test
    fun `app metadata strings are properly configured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("ANKUSH AI", context.getString(R.string.app_name))
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue("Expected named firestore_database_id", dbId.isNotBlank() && dbId != "(default)")
    }

    @Test
    fun `enum parsers safely fall back on unknown server values`() {
        assertEquals(LanguagePreference.HINDI, LanguagePreference.fromRaw("HINDI"))
        assertEquals(LanguagePreference.ENGLISH, LanguagePreference.fromRaw("UNKNOWN_LANG"))
        assertEquals(VoiceGender.MALE, VoiceGender.fromRaw("MALE"))
        assertEquals(VoiceGender.FEMALE, VoiceGender.fromRaw(null))
        assertEquals(PersonalityMode.ROMANTIC, PersonalityMode.fromRaw("ROMANTIC"))
        assertEquals(PersonalityMode.ALL_IN_ONE, PersonalityMode.fromRaw("LEGACY_MODE"))
        assertEquals(MemoryCategory.GOAL, MemoryCategory.fromRaw("GOAL"))
        assertEquals(MemoryCategory.FACT, MemoryCategory.fromRaw("OTHER"))
        assertEquals(MemorySource.AI_SUGGESTED, MemorySource.fromRaw("AI_SUGGESTED"))
        assertEquals(MessageRole.USER, MessageRole.fromRaw("USER"))
        assertEquals(MessageRole.MODEL, MessageRole.fromRaw("INVALID"))
    }

    @Test
    fun `AI error mapper surfaces quota, app check, and network messages clearly`() {
        val quotaMsg = mapAiErrorToUserMessage(RuntimeException("HTTP 429 RESOURCE_EXHAUSTED quota"))
        assertTrue(quotaMsg.contains("quota", ignoreCase = true))

        val appCheckMsg = mapAiErrorToUserMessage(RuntimeException("HTTP 403 App Check token invalid"))
        assertTrue(appCheckMsg.contains("App Check", ignoreCase = true))

        val networkMsg = mapAiErrorToUserMessage(RuntimeException("Unable to resolve host firebase"))
        assertTrue(networkMsg.contains("Network", ignoreCase = true))

        val busyMsg = mapAiErrorToUserMessage(RuntimeException("503 Service overloaded"))
        assertTrue(busyMsg.contains("busy", ignoreCase = true))
    }

    @Test
    fun `system prompt enforces ANKUSH AI creator, developer, and Google Gemini model identity`() {
        val primaryPrompt = buildCompanionSystemPrompt(
            userName = "Riya",
            language = LanguagePreference.HINGLISH,
            personality = PersonalityMode.ALL_IN_ONE,
            voiceGender = VoiceGender.FEMALE,
            memories = emptyList(),
            memoryConsentGranted = false,
            activeModelName = "gemini-4-hydrogen"
        )

        assertTrue(primaryPrompt.contains("App Name: ANKUSH AI"))
        assertTrue(primaryPrompt.contains("App Creator and Project Developer: Ankush Sharma"))
        assertTrue(primaryPrompt.contains("Google Gemini (gemini-4-hydrogen)"))
        assertTrue(primaryPrompt.contains("Mujhe Ankush Sharma ne ANKUSH AI project ke roop mein banaya hai."))
        assertTrue(primaryPrompt.contains("Tumhara developer kaun hai?"))
        assertTrue(primaryPrompt.contains("Tumhara AI model kaunsa hai?"))
        assertTrue(primaryPrompt.contains("Never claim that Google created the ANKUSH AI application."))
        assertTrue(primaryPrompt.contains("Never falsely deny that the underlying AI model is provided by Google."))
        assertTrue(primaryPrompt.contains("not a real human", ignoreCase = true))
        assertTrue(primaryPrompt.contains("Hindi, English, and Hinglish"))

        val fallbackPrompt = buildCompanionSystemPrompt(
            userName = "Riya",
            language = LanguagePreference.HINDI,
            personality = PersonalityMode.FRIENDLY,
            voiceGender = VoiceGender.MALE,
            memories = emptyList(),
            memoryConsentGranted = false,
            activeModelName = "gemini-3.5-flash-lite"
        )
        assertTrue(fallbackPrompt.contains("Google Gemini (gemini-3.5-flash-lite)"))
    }

    @Test
    fun `chat history sanitizer drops leading model, merges consecutive roles, and strips trailing user turn`() {
        val raw = listOf(
            ChatMessage(id = "1", role = MessageRole.MODEL.name, text = "stale model reply"),
            ChatMessage(id = "2", role = MessageRole.USER.name, text = "first user"),
            ChatMessage(id = "3", role = MessageRole.USER.name, text = "second user after failure"),
            ChatMessage(id = "4", role = MessageRole.MODEL.name, text = "   "),
            ChatMessage(id = "5", role = MessageRole.MODEL.name, text = "valid reply"),
            ChatMessage(id = "6", role = MessageRole.USER.name, text = "pending user turn")
        )

        val cleaned = buildAlternatingChatHistory(raw)
        assertEquals(listOf("user", "model"), cleaned.map { it.role })
    }

    @Test
    fun `app check debug token reader is strictly read only and returns null when absent`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(null, getAppCheckDebugToken(context))
    }
}
