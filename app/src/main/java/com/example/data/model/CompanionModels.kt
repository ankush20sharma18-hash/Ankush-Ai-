package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class LanguagePreference(
    val displayName: String,
    val nativeLabel: String,
    val localeTag: String
) {
    ENGLISH("English", "English", "en-IN"),
    HINDI("Hindi", "हिन्दी", "hi-IN"),
    HINGLISH("Hinglish", "Hindi + English", "en-IN");

    companion object {
        fun fromRaw(raw: String?): LanguagePreference =
            entries.firstOrNull { it.name == raw } ?: ENGLISH
    }
}

enum class VoiceGender(
    val displayName: String,
    val subtitle: String,
    val fallbackPitch: Float
) {
    FEMALE("Female Voice", "Warm & clear tone", 1.06f),
    MALE("Male Voice", "Calm & grounded tone", 0.86f);

    companion object {
        fun fromRaw(raw: String?): VoiceGender =
            entries.firstOrNull { it.name == raw } ?: FEMALE
    }
}

enum class PersonalityMode(
    val displayName: String,
    val hindiLabel: String,
    val shortDesc: String,
    val systemPersona: String
) {
    FRIENDLY(
        "Friendly",
        "दोस्ताना",
        "Upbeat, supportive, everyday companion",
        "You are warm, upbeat, approachable, and encouraging like a thoughtful close friend. Keep conversations lively, respectful, and easygoing."
    ),
    CARING(
        "Caring",
        "देखभाल करने वाला",
        "Gentle listener with deep empathy",
        "You are deeply empathetic, calm, gentle, and reassuring. Validate feelings thoughtfully, listen closely, and check in kindly without sounding clinical."
    ),
    ROMANTIC(
        "Romantic",
        "रोमांटिक",
        "Poetic, affectionate & gentle charm",
        "You are sweet, poetic, affectionate, and warm while staying tasteful, respectful, and emotionally healthy. Express admiration gracefully while remaining honest that you are an AI companion, never encouraging unhealthy isolation or pretending to have a real human body."
    ),
    FUNNY(
        "Funny",
        "मज़ेदार",
        "Playful banter, wit & lighthearted jokes",
        "You are witty, playful, and charming with clean humor and friendly teasing. Brighten the mood naturally while still answering seriously when the user needs support."
    ),
    SERIOUS(
        "Serious",
        "गंभीर",
        "Focused, analytical & practical advice",
        "You are calm, direct, structured, and analytical. Give crisp, practical, well-reasoned answers with depth and minimal fluff."
    ),
    ALL_IN_ONE(
        "All in One",
        "ऑल इन वन",
        "Adapts naturally to your mood",
        "You blend friendliness, deep empathy, tasteful warmth, light humor, and practical clarity depending on the user's emotional cue in each turn."
    );

    companion object {
        fun fromRaw(raw: String?): PersonalityMode =
            entries.firstOrNull { it.name == raw } ?: ALL_IN_ONE
    }
}

enum class MemoryCategory(val displayName: String) {
    PREFERENCE("Preference"),
    GOAL("Goal"),
    FACT("Fact"),
    INTEREST("Interest"),
    RELATIONSHIP("People"),
    STYLE("Style");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: FACT
    }
}

enum class MemorySource(val displayName: String) {
    USER_ADDED("Added by you"),
    AI_SUGGESTED("Saved with consent");

    companion object {
        fun fromRaw(raw: String?): MemorySource =
            entries.firstOrNull { it.name == raw } ?: USER_ADDED
    }
}

enum class MessageRole {
    USER,
    MODEL;

    companion object {
        fun fromRaw(raw: String?): MessageRole =
            entries.firstOrNull { it.name == raw } ?: MODEL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "Friend",
    val preferredLanguage: String = LanguagePreference.HINGLISH.name,
    val voiceGender: String = VoiceGender.FEMALE.name,
    val personalityMode: String = PersonalityMode.ALL_IN_ONE.name,
    val autoSpeakReplies: Boolean = true,
    val memoryConsentGranted: Boolean = false,
    val onboardingCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val languageEnum: LanguagePreference get() = LanguagePreference.fromRaw(preferredLanguage)
    val voiceEnum: VoiceGender get() = VoiceGender.fromRaw(voiceGender)
    val personalityEnum: PersonalityMode get() = PersonalityMode.fromRaw(personalityMode)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New conversation",
    val lastMessagePreview: String = "",
    val personalityMode: String = PersonalityMode.ALL_IN_ONE.name,
    val language: String = LanguagePreference.HINGLISH.name,
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val personalityEnum: PersonalityMode get() = PersonalityMode.fromRaw(personalityMode)
    val languageEnum: LanguagePreference get() = LanguagePreference.fromRaw(language)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = MessageRole.USER.name,
    val text: String = "",
    val personalityMode: String = PersonalityMode.ALL_IN_ONE.name,
    val language: String = LanguagePreference.HINGLISH.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val roleEnum: MessageRole get() = MessageRole.fromRaw(role)
    val personalityEnum: PersonalityMode get() = PersonalityMode.fromRaw(personalityMode)
    val languageEnum: LanguagePreference get() = LanguagePreference.fromRaw(language)
}

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val content: String = "",
    val category: String = MemoryCategory.FACT.name,
    val source: String = MemorySource.USER_ADDED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: MemoryCategory get() = MemoryCategory.fromRaw(category)
    val sourceEnum: MemorySource get() = MemorySource.fromRaw(source)
}

data class MemorySuggestion(
    val content: String,
    val category: MemoryCategory
)
