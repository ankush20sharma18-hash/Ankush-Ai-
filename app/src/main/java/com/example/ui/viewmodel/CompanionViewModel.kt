package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CompanionAiGateway
import com.example.data.firebase.CompanionRepository
import com.example.data.firebase.FirebaseAiCompanionService
import com.example.data.firebase.mapAiErrorToUserMessage
import com.example.data.firebase.userFriendlyFirestoreMessage
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.LanguagePreference
import com.example.data.model.MemoryCategory
import com.example.data.model.MemoryItem
import com.example.data.model.MemorySource
import com.example.data.model.MemorySuggestion
import com.example.data.model.MessageRole
import com.example.data.model.PersonalityMode
import com.example.data.model.UserProfile
import com.example.data.model.VoiceGender
import com.example.data.util.NetworkMonitor
import com.example.data.voice.VoiceEngineState
import com.example.data.voice.VoiceManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ProfileUiState {
    data object Loading : ProfileUiState
    data class Ready(val profile: UserProfile?) : ProfileUiState
    data class Error(val message: String) : ProfileUiState
}

sealed interface GenerationState {
    data object Idle : GenerationState
    data object Thinking : GenerationState
    data class Streaming(val partialText: String) : GenerationState
    data class Error(val message: String, val failedPrompt: String) : GenerationState
}

@OptIn(ExperimentalCoroutinesApi::class)
class CompanionViewModel(
    private val userId: String,
    private val repository: CompanionRepository,
    private val aiGateway: CompanionAiGateway = FirebaseAiCompanionService(),
    val voiceManager: VoiceManager? = null,
    networkMonitor: NetworkMonitor? = null
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = networkMonitor?.isOnline
        ?: MutableStateFlow(true).asStateFlow()

    val voiceState: StateFlow<VoiceEngineState> = voiceManager?.state
        ?: MutableStateFlow(VoiceEngineState(isRecognizerAvailable = false)).asStateFlow()

    val profileState: StateFlow<ProfileUiState> = repository.observeProfile(userId)
        .map<UserProfile?, ProfileUiState> { ProfileUiState.Ready(it) }
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            emit(ProfileUiState.Error(userFriendlyFirestoreMessage(firestoreError ?: error, "Could not load your profile.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ProfileUiState.Loading
        )

    val conversations: StateFlow<List<Conversation>> = repository.observeConversations(userId)
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            _bannerError.value = userFriendlyFirestoreMessage(firestoreError ?: error, "Unable to sync conversation history.")
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val memories: StateFlow<List<MemoryItem>> = repository.observeMemories(userId)
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            _bannerError.value = userFriendlyFirestoreMessage(firestoreError ?: error, "Unable to sync memories.")
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val activeMessages: StateFlow<List<ChatMessage>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(userId, convId)
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    _bannerError.value = userFriendlyFirestoreMessage(firestoreError ?: error, "Could not load messages.")
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _pendingMemorySuggestion = MutableStateFlow<MemorySuggestion?>(null)
    val pendingMemorySuggestion: StateFlow<MemorySuggestion?> = _pendingMemorySuggestion.asStateFlow()

    private val _bannerError = MutableStateFlow<String?>(null)
    val bannerError: StateFlow<String?> = _bannerError.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _isBusyAction = MutableStateFlow(false)
    val isBusyAction: StateFlow<Boolean> = _isBusyAction.asStateFlow()

    private val _speakerMuted = MutableStateFlow(false)
    val speakerMuted: StateFlow<Boolean> = _speakerMuted.asStateFlow()

    private val _lastVoiceReply = MutableStateFlow("")
    val lastVoiceReply: StateFlow<String> = _lastVoiceReply.asStateFlow()

    private val _lastVoicePrompt = MutableStateFlow("")
    val lastVoicePrompt: StateFlow<String> = _lastVoicePrompt.asStateFlow()

    private fun currentProfile(): UserProfile =
        (profileState.value as? ProfileUiState.Ready)?.profile ?: UserProfile(userId = userId)

    fun clearBannerError() {
        _bannerError.value = null
    }

    fun clearStatusToast() {
        _statusToast.value = null
    }

    fun clearGenerationError() {
        if (_generationState.value is GenerationState.Error) {
            _generationState.value = GenerationState.Idle
        }
    }

    fun toggleSpeakerMuted() {
        val next = !_speakerMuted.value
        _speakerMuted.value = next
        if (next) voiceManager?.stopSpeaking()
    }

    fun completeOnboarding(
        displayName: String,
        language: LanguagePreference,
        voiceGender: VoiceGender,
        personality: PersonalityMode,
        autoSpeak: Boolean,
        memoryConsent: Boolean
    ) {
        viewModelScope.launch {
            _isBusyAction.value = true
            val result = repository.saveInitialProfile(
                displayName = displayName,
                preferredLanguage = language,
                voiceGender = voiceGender,
                personalityMode = personality,
                autoSpeakReplies = autoSpeak,
                memoryConsentGranted = memoryConsent,
                onboardingCompleted = true
            )
            _isBusyAction.value = false
            result.onFailure {
                _bannerError.value = userFriendlyFirestoreMessage(it, "Could not save onboarding preferences.")
            }
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            repository.updateProfilePreferences(mapOf("displayName" to name))
                .onSuccess { _statusToast.value = "Name updated" }
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to update name.") }
        }
    }

    fun updateLanguage(language: LanguagePreference) {
        viewModelScope.launch {
            repository.updateProfilePreferences(mapOf("preferredLanguage" to language.name))
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to update language.") }
        }
    }

    fun updateVoiceGender(gender: VoiceGender) {
        viewModelScope.launch {
            repository.updateProfilePreferences(mapOf("voiceGender" to gender.name))
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to update voice preference.") }
        }
    }

    fun updatePersonality(mode: PersonalityMode) {
        viewModelScope.launch {
            repository.updateProfilePreferences(mapOf("personalityMode" to mode.name))
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to switch personality mode.") }
        }
    }

    fun updateAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateProfilePreferences(mapOf("autoSpeakReplies" to enabled))
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to update voice playback setting.") }
        }
    }

    fun updateMemoryConsent(granted: Boolean) {
        viewModelScope.launch {
            repository.updateProfilePreferences(mapOf("memoryConsentGranted" to granted))
                .onSuccess {
                    if (!granted) _pendingMemorySuggestion.value = null
                    _statusToast.value = if (granted) "Long-term memory enabled" else "Long-term memory paused"
                }
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to update consent setting.") }
        }
    }

    fun selectConversation(conversationId: String) {
        _activeConversationId.value = conversationId
        _generationState.value = GenerationState.Idle
        _pendingMemorySuggestion.value = null
    }

    fun startNewChat() {
        _activeConversationId.value = null
        _generationState.value = GenerationState.Idle
        _pendingMemorySuggestion.value = null
        _lastVoicePrompt.value = ""
        _lastVoiceReply.value = ""
        voiceManager?.stopSpeaking()
    }

    fun sendMessage(rawText: String, fromVoiceMode: Boolean = false) {
        val text = rawText.trim()
        if (text.isEmpty() || _generationState.value is GenerationState.Thinking || _generationState.value is GenerationState.Streaming) {
            return
        }
        if (!isOnline.value) {
            _generationState.value = GenerationState.Error(
                message = "You're offline. Connect to the internet to chat with ANKUSH AI.",
                failedPrompt = text
            )
            return
        }

        val profile = currentProfile()
        val language = profile.languageEnum
        val personality = profile.personalityEnum
        val voiceGender = profile.voiceEnum
        val priorHistory = activeMessages.value
        val activeMemories = memories.value

        if (fromVoiceMode) {
            _lastVoicePrompt.value = text
            _lastVoiceReply.value = ""
        }

        viewModelScope.launch {
            _generationState.value = GenerationState.Thinking
            _pendingMemorySuggestion.value = null

            val convId = _activeConversationId.value ?: run {
                val created = repository.createConversation(
                    firstMessagePreview = text,
                    personalityMode = personality,
                    language = language
                )
                created.getOrElse { error ->
                    _generationState.value = GenerationState.Error(
                        message = userFriendlyFirestoreMessage(error, "Could not start chat thread."),
                        failedPrompt = text
                    )
                    return@launch
                }.also { _activeConversationId.value = it }
            }

            val isFirstMessage = priorHistory.isEmpty()
            val savedUser = repository.addMessage(
                conversationId = convId,
                role = MessageRole.USER,
                text = text,
                personalityMode = personality,
                language = language,
                updateTitleIfFirst = isFirstMessage
            )
            if (savedUser.isFailure) {
                _generationState.value = GenerationState.Error(
                    message = userFriendlyFirestoreMessage(
                        savedUser.exceptionOrNull() ?: IllegalStateException("Save failed"),
                        "Failed to save your message."
                    ),
                    failedPrompt = text
                )
                return@launch
            }

            try {
                val reply = aiGateway.streamReply(
                    userMessage = text,
                    history = priorHistory,
                    userName = profile.displayName,
                    language = language,
                    personality = personality,
                    voiceGender = voiceGender,
                    memories = activeMemories,
                    memoryConsentGranted = profile.memoryConsentGranted,
                    onPartialText = { partial ->
                        _generationState.value = GenerationState.Streaming(partial)
                        if (fromVoiceMode) {
                            _lastVoiceReply.value = partial
                        }
                    }
                )

                repository.addMessage(
                    conversationId = convId,
                    role = MessageRole.MODEL,
                    text = reply,
                    personalityMode = personality,
                    language = language
                )

                _generationState.value = GenerationState.Idle
                if (fromVoiceMode) {
                    _lastVoiceReply.value = reply
                }

                if ((fromVoiceMode || profile.autoSpeakReplies) && !_speakerMuted.value) {
                    voiceManager?.speak(reply, language, voiceGender)
                }

                // Suggest saving memory ONLY when explicit consent is granted
                if (profile.memoryConsentGranted) {
                    launch {
                        val suggestion = aiGateway.suggestMemoryFromTurn(
                            userMessage = text,
                            existingMemories = activeMemories,
                            language = language
                        )
                        if (suggestion != null && currentProfile().memoryConsentGranted) {
                            _pendingMemorySuggestion.value = suggestion
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CompanionViewModel", "AI reply generation failed", e)
                _generationState.value = GenerationState.Error(
                    message = mapAiErrorToUserMessage(e),
                    failedPrompt = text
                )
            }
        }
    }

    fun startVoiceTurn() {
        val profile = currentProfile()
        voiceManager?.startListening(profile.languageEnum) { spokenText ->
            sendMessage(spokenText, fromVoiceMode = true)
        }
    }

    fun stopVoiceListening() {
        voiceManager?.stopListening()
    }

    fun clearVoiceError() {
        voiceManager?.clearError()
    }

    fun clearVoiceNotice() {
        voiceManager?.clearAvailabilityNotice()
    }

    fun refreshVoiceStatus() {
        voiceManager?.refreshEnvironmentStatus()
    }

    fun speakMessage(text: String) {
        if (_speakerMuted.value) {
            _speakerMuted.value = false
        }
        val profile = currentProfile()
        voiceManager?.speak(text, profile.languageEnum, profile.voiceEnum)
    }

    fun previewVoice(gender: VoiceGender, language: LanguagePreference) {
        val sample = when (language) {
            LanguagePreference.HINDI -> "नमस्ते, मैं अंकुश एआई हूँ। मैं एक एआई साथी हूँ, आपसे बात करके अच्छा लगा।"
            LanguagePreference.HINGLISH -> "Namaste! Main ANKUSH AI hoon, aapka AI companion. Batao, aaj aapka din kaisa raha?"
            LanguagePreference.ENGLISH -> "Hello! I'm ANKUSH AI, your AI companion. How are you feeling today?"
        }
        voiceManager?.speak(sample, language, gender)
    }

    fun stopSpeaking() {
        voiceManager?.stopSpeaking()
    }

    fun acceptMemorySuggestion() {
        val suggestion = _pendingMemorySuggestion.value ?: return
        _pendingMemorySuggestion.value = null
        viewModelScope.launch {
            repository.addMemory(
                content = suggestion.content,
                category = suggestion.category,
                source = MemorySource.AI_SUGGESTED
            ).onSuccess {
                _statusToast.value = "Saved to your memory"
            }.onFailure {
                _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to save memory.")
            }
        }
    }

    fun dismissMemorySuggestion() {
        _pendingMemorySuggestion.value = null
    }

    fun addManualMemory(content: String, category: MemoryCategory) {
        viewModelScope.launch {
            repository.addMemory(content, category, MemorySource.USER_ADDED)
                .onSuccess { _statusToast.value = "Memory added" }
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to add memory.") }
        }
    }

    fun editMemory(memoryId: String, content: String, category: MemoryCategory) {
        viewModelScope.launch {
            repository.updateMemory(memoryId, content, category)
                .onSuccess { _statusToast.value = "Memory updated" }
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to update memory.") }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            repository.deleteMemory(memoryId)
                .onSuccess { _statusToast.value = "Memory deleted" }
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to delete memory.") }
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            _isBusyAction.value = true
            repository.clearAllMemories()
                .onSuccess { _statusToast.value = "All memories cleared" }
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to clear memories.") }
            _isBusyAction.value = false
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == conversationId) {
                startNewChat()
            }
            repository.deleteConversation(conversationId)
                .onSuccess { _statusToast.value = "Conversation deleted" }
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to delete conversation.") }
        }
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            _isBusyAction.value = true
            startNewChat()
            repository.clearAllConversations()
                .onSuccess { _statusToast.value = "All chat history cleared" }
                .onFailure { _bannerError.value = userFriendlyFirestoreMessage(it, "Failed to clear chat history.") }
            _isBusyAction.value = false
        }
    }

    fun deleteAccountData(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isBusyAction.value = true
            voiceManager?.stopSpeaking()
            voiceManager?.stopListening()
            startNewChat()
            val result = repository.deleteAllUserData()
            _isBusyAction.value = false
            result.onSuccess {
                onDeleted()
            }.onFailure {
                _bannerError.value = userFriendlyFirestoreMessage(it, "Could not delete all cloud data. Please retry.")
            }
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
