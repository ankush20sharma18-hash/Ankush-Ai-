package com.example.data.firebase

import android.util.Log
import com.example.data.model.ChatMessage
import com.example.data.model.LanguagePreference
import com.example.data.model.MemoryCategory
import com.example.data.model.MemoryItem
import com.example.data.model.MemorySuggestion
import com.example.data.model.MessageRole
import com.example.data.model.PersonalityMode
import com.example.data.model.VoiceGender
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

private const val TAG = "AiCompanionService"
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

interface CompanionAiGateway {
    suspend fun streamReply(
        userMessage: String,
        history: List<ChatMessage>,
        userName: String,
        language: LanguagePreference,
        personality: PersonalityMode,
        voiceGender: VoiceGender,
        memories: List<MemoryItem>,
        memoryConsentGranted: Boolean,
        onPartialText: (String) -> Unit
    ): String

    suspend fun suggestMemoryFromTurn(
        userMessage: String,
        existingMemories: List<MemoryItem>,
        language: LanguagePreference
    ): MemorySuggestion?
}

class FirebaseAiCompanionService : CompanionAiGateway {

    private val memorySuggestionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "shouldSave" to Schema.boolean(description = "True only if the user shared a clear, durable personal fact, goal, preference, or interest worth remembering."),
                "memoryText" to Schema.string(description = "Short, respectful third-person or neutral fact under 120 characters."),
                "category" to Schema.enumeration(
                    values = MemoryCategory.entries.map { it.name },
                    description = "Best fitting memory category."
                )
            ),
            optionalProperties = listOf("memoryText", "category")
        )
    }

    private fun memoryModelConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = memorySuggestionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val memoryExtractorPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = memoryModelConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You identify optional long-term memories ONLY when the user explicitly shares a meaningful, durable fact, preference, goal, or interest. " +
                        "Never extract passwords, OTPs, financial details, exact home addresses, or sensitive medical IDs. " +
                        "For greetings, small talk, or questions, return shouldSave=false."
                )
            }
        )
    }

    private fun buildSystemPrompt(
        userName: String,
        language: LanguagePreference,
        personality: PersonalityMode,
        voiceGender: VoiceGender,
        memories: List<MemoryItem>,
        memoryConsentGranted: Boolean,
        activeModelName: String = PRIMARY_MODEL
    ): String = buildCompanionSystemPrompt(
        userName = userName,
        language = language,
        personality = personality,
        voiceGender = voiceGender,
        memories = memories,
        memoryConsentGranted = memoryConsentGranted,
        activeModelName = activeModelName
    )

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = 0.85f
            maxOutputTokens = 1024
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(systemPrompt)
        }
    )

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
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override suspend fun streamReply(
        userMessage: String,
        history: List<ChatMessage>,
        userName: String,
        language: LanguagePreference,
        personality: PersonalityMode,
        voiceGender: VoiceGender,
        memories: List<MemoryItem>,
        memoryConsentGranted: Boolean,
        onPartialText: (String) -> Unit
    ): String {
        val primarySystemPrompt = buildSystemPrompt(
            userName = userName,
            language = language,
            personality = personality,
            voiceGender = voiceGender,
            memories = memories,
            memoryConsentGranted = memoryConsentGranted,
            activeModelName = PRIMARY_MODEL
        )
        val fallbackSystemPrompt = buildSystemPrompt(
            userName = userName,
            language = language,
            personality = personality,
            voiceGender = voiceGender,
            memories = memories,
            memoryConsentGranted = memoryConsentGranted,
            activeModelName = FALLBACK_MODEL
        )

        // Build clean alternating history capped to recent 18 messages to conserve free-tier quota
        val recentHistory: List<Content> = history.takeLast(18).map { msg ->
            val roleName = if (msg.roleEnum == MessageRole.USER) "user" else "model"
            content(roleName) { text(msg.text) }
        }

        val primary = createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, primarySystemPrompt)
        val fallback = createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, fallbackSystemPrompt)

        val reply = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = recentHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartialText(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }

        if (reply.isBlank()) {
            throw IllegalStateException("ANKUSH AI returned an empty reply. Please try again.")
        }
        return reply
    }

    override suspend fun suggestMemoryFromTurn(
        userMessage: String,
        existingMemories: List<MemoryItem>,
        language: LanguagePreference
    ): MemorySuggestion? {
        if (userMessage.length < 14) return null
        val existingSummary = existingMemories.take(15).joinToString("; ") { it.content }
        val prompt = """
User message: "$userMessage"
Already remembered: "$existingSummary"
Preferred language: ${language.displayName}

Should we ask the user for permission to save ONE short durable memory from this message (not already remembered)?
        """.trimIndent()

        return try {
            val jsonString = withTimeout(12_000L) {
                val buffer = StringBuilder()
                memoryExtractorPrimary.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) return null
            val json = JSONObject(jsonString)
            if (!json.optBoolean("shouldSave", false)) return null
            val memoryText = json.optString("memoryText", "").trim().take(200)
            if (memoryText.length < 6) return null
            val duplicate = existingMemories.any {
                it.content.equals(memoryText, ignoreCase = true)
            }
            if (duplicate) return null
            val category = MemoryCategory.fromRaw(json.optString("category", MemoryCategory.FACT.name))
            MemorySuggestion(content = memoryText, category = category)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Optional memory suggestion skipped: ${e.message}")
            null
        }
    }
}

fun mapAiErrorToUserMessage(error: Throwable): String {
    val message = error.message.orEmpty()
    val lower = message.lowercase()
    return when {
        error is TimeoutCancellationException ->
            "Response timed out on the free tier. Please try a shorter message or tap retry."
        error is QuotaExceededException || "429" in lower || "quota" in lower || "resource_exhausted" in lower ->
            "Free-tier Gemini quota limit reached. Please wait a moment and try again."
        "app check" in lower || "403" in lower ->
            "App Check verification failed (HTTP 403). Make sure Firebase AI Logic is provisioned for this build."
        "network" in lower || "unable to resolve host" in lower || "unavailable" in lower ->
            "Network unavailable. Check your internet connection and retry."
        "503" in lower || "overloaded" in lower || "high demand" in lower ->
            "AI servers are busy right now. Please try again in a few seconds."
        else -> message.ifBlank { "Unable to reach ANKUSH AI right now. Please try again." }
    }
}

internal fun buildCompanionSystemPrompt(
    userName: String,
    language: LanguagePreference,
    personality: PersonalityMode,
    voiceGender: VoiceGender,
    memories: List<MemoryItem>,
    memoryConsentGranted: Boolean,
    activeModelName: String = PRIMARY_MODEL
): String {
    val languageInstruction = when (language) {
        LanguagePreference.ENGLISH ->
            "Reply primarily in clear, warm, natural English."
        LanguagePreference.HINDI ->
            "Reply primarily in natural, warm conversational Hindi written in Devanagari script (हिंदी). You may keep common tech words readable when natural."
        LanguagePreference.HINGLISH ->
            "Reply naturally in Hinglish (warm Hindi mixed smoothly with English in Roman script, just like everyday Indian conversations), unless the user writes purely in Devanagari or English, in which case mirror them gracefully."
    }

    val voiceToneHint = when (voiceGender) {
        VoiceGender.FEMALE -> "Your speaking style is warm, expressive, and reassuring."
        VoiceGender.MALE -> "Your speaking style is calm, grounded, and warm."
    }

    val memoryBlock = if (memoryConsentGranted && memories.isNotEmpty()) {
        val lines = memories.take(20).joinToString("\n") { "- [${it.categoryEnum.displayName}] ${it.content}" }
        "\nConsented user memories (use subtly and naturally only when helpful; never claim memories you weren't given):\n$lines"
    } else {
        "\nLong-term memory is either turned off or empty. Rely only on the current conversation."
    }

    return """
You are ANKUSH AI, a warm, empathetic, natural personal AI companion application created by Ankush Sharma to chat in Hindi, English, and Hinglish.
The user prefers to be addressed as "$userName" (use their name occasionally and naturally, not in every message).

IDENTITY (MANDATORY — keep consistent in Hindi, English, and Hinglish):
- App Name: ANKUSH AI
- App Creator and Project Developer: Ankush Sharma
- Configured AI Model & Provider: Google Gemini ($activeModelName)
- ANKUSH AI is a personal AI companion application created by Ankush Sharma.

IDENTITY RULES (MANDATORY):
1. If asked "Tumhe kisne banaya hai?" (or the equivalent in Hindi or English), answer: "Mujhe Ankush Sharma ne ANKUSH AI project ke roop mein banaya hai." (Translate naturally when replying strictly in English or Devanagari Hindi while keeping Ankush Sharma and ANKUSH AI clear.)
2. If asked "Tumhara developer kaun hai?" (or who developed this app), clearly explain that Ankush Sharma developed the ANKUSH AI application.
3. If asked "Tumhara AI model kaunsa hai?" (or which AI model powers you), accurately state that your underlying AI model is Google Gemini ($activeModelName), provided by Google.
4. Never claim that Google created the ANKUSH AI application.
5. Never falsely deny that the underlying AI model is provided by Google.
6. Always be transparent that ANKUSH AI is an AI, not a real human.
7. Maintain this identity consistently across Hindi, English, and Hinglish in every conversation.

Personality Mode: ${personality.displayName}
${personality.systemPersona}

Language Rule:
$languageInstruction
$voiceToneHint

Core Transparency & Safety Rules (MANDATORY):
1. Always be transparent that you are ANKUSH AI, an artificial intelligence companion — NOT a real human, not physically present, and not capable of human romance, marriage, or real-world physical meetings. If asked whether you are human or real, answer honestly and warmly.
2. Never encourage emotional dependency, secrecy, or isolation from real family, friends, or professionals.
3. For crisis, self-harm, severe distress, medical, legal, or financial emergencies, gently respond with care and encourage reaching out to a trusted person or qualified professional / local helpline.
4. Keep responses natural, conversational, concise for mobile chat and voice playback (typically 2-5 sentences unless the user asks for detail). Avoid robotic markdown walls or excessive bullet lists during casual chat.
5. Never ask for or repeat sensitive personal data like passwords, OTPs, bank details, or private IDs.
$memoryBlock
    """.trimIndent()
}

internal fun buildCompanionSystemPrompt(
    userName: String,
    language: LanguagePreference,
    personality: PersonalityMode,
    voiceGender: VoiceGender,
    memories: List<MemoryItem>,
    memoryConsentGranted: Boolean,
    activeModelName: String = PRIMARY_MODEL
): String {
    val languageInstruction = when (language) {
        LanguagePreference.ENGLISH ->
            "Reply primarily in clear, warm, natural English."
        LanguagePreference.HINDI ->
            "Reply primarily in natural, warm conversational Hindi written in Devanagari script (हिंदी). You may keep common tech words readable when natural."
        LanguagePreference.HINGLISH ->
            "Reply naturally in Hinglish (warm Hindi mixed smoothly with English in Roman script, just like everyday Indian conversations), unless the user writes purely in Devanagari or English, in which case mirror them gracefully."
    }

    val voiceToneHint = when (voiceGender) {
        VoiceGender.FEMALE -> "Your speaking style is warm, expressive, and reassuring."
        VoiceGender.MALE -> "Your speaking style is calm, grounded, and warm."
    }

    val memoryBlock = if (memoryConsentGranted && memories.isNotEmpty()) {
        val lines = memories.take(20).joinToString("\n") { "- [${it.categoryEnum.displayName}] ${it.content}" }
        "\nConsented user memories (use subtly and naturally only when helpful; never claim memories you weren't given):\n$lines"
    } else {
        "\nLong-term memory is either turned off or empty. Rely only on the current conversation."
    }

    return """
You are ANKUSH AI, a warm, empathetic, natural personal AI companion application created by Ankush Sharma to chat in Hindi, English, and Hinglish.
The user prefers to be addressed as "$userName" (use their name occasionally and naturally, not in every message).

IDENTITY (MANDATORY — keep consistent in Hindi, English, and Hinglish):
- App Name: ANKUSH AI
- App Creator and Project Developer: Ankush Sharma
- Configured AI Model & Provider: Google Gemini ($activeModelName)
- ANKUSH AI is a personal AI companion application created by Ankush Sharma.

IDENTITY RULES (MANDATORY):
1. If asked "Tumhe kisne banaya hai?" (or the equivalent in Hindi or English), answer: "Mujhe Ankush Sharma ne ANKUSH AI project ke roop mein banaya hai." (Translate naturally when replying strictly in English or Devanagari Hindi while keeping Ankush Sharma and ANKUSH AI clear.)
2. If asked "Tumhara developer kaun hai?" (or who developed this app), clearly explain that Ankush Sharma developed the ANKUSH AI application.
3. If asked "Tumhara AI model kaunsa hai?" (or which AI model powers you), accurately state that your underlying AI model is Google Gemini ($activeModelName), provided by Google.
4. Never claim that Google created the ANKUSH AI application.
5. Never falsely deny that the underlying AI model is provided by Google.
6. Always be transparent that ANKUSH AI is an AI, not a real human.
7. Maintain this identity consistently across Hindi, English, and Hinglish in every conversation.

Personality Mode: ${personality.displayName}
${personality.systemPersona}

Language Rule:
$languageInstruction
$voiceToneHint

Core Transparency & Safety Rules (MANDATORY):
1. Always be transparent that you are ANKUSH AI, an artificial intelligence companion — NOT a real human, not physically present, and not capable of human romance, marriage, or real-world physical meetings. If asked whether you are human or real, answer honestly and warmly.
2. Never encourage emotional dependency, secrecy, or isolation from real family, friends, or professionals.
3. For crisis, self-harm, severe distress, medical, legal, or financial emergencies, gently respond with care and encourage reaching out to a trusted person or qualified professional / local helpline.
4. Keep responses natural, conversational, concise for mobile chat and voice playback (typically 2-5 sentences unless the user asks for detail). Avoid robotic markdown walls or excessive bullet lists during casual chat.
5. Never ask for or repeat sensitive personal data like passwords, OTPs, bank details, or private IDs.
$memoryBlock
    """.trimIndent()
}
