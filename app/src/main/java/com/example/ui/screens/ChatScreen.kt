package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.LanguagePreference
import com.example.data.model.MemorySuggestion
import com.example.data.model.MessageRole
import com.example.data.model.PersonalityMode
import com.example.data.model.UserProfile
import com.example.data.voice.VoiceEngineState
import com.example.ui.components.AiTransparencyBadge
import com.example.ui.components.CompanionOrb
import com.example.ui.components.ErrorBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.OfflineBanner
import com.example.ui.components.personalityColor
import com.example.ui.theme.AnkushGradients
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.GlassStroke
import com.example.ui.viewmodel.GenerationState

@Composable
fun ChatScreen(
    profile: UserProfile,
    messages: List<ChatMessage>,
    generationState: GenerationState,
    voiceState: VoiceEngineState,
    speakerMuted: Boolean,
    isOnline: Boolean,
    memorySuggestion: MemorySuggestion?,
    onSendMessage: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectPersonality: (PersonalityMode) -> Unit,
    onOpenVoiceMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onSpeakMessage: (String) -> Unit,
    onToggleSpeakerMute: () -> Unit,
    onStartDictation: () -> Unit,
    onStopDictation: () -> Unit,
    onClearVoiceError: () -> Unit = {},
    onAcceptMemory: () -> Unit,
    onDismissMemory: () -> Unit,
    onRetryError: (String) -> Unit,
    onDismissError: () -> Unit
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var micPermissionNotice by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionNotice = null
            onStartDictation()
        } else {
            micPermissionNotice = "Microphone permission denied. You can still type in Hindi or English."
        }
    }

    val isGenerating = generationState is GenerationState.Thinking || generationState is GenerationState.Streaming
    val streamingText = (generationState as? GenerationState.Streaming)?.partialText

    LaunchedEffect(messages.size, streamingText) {
        val total = messages.size + (if (isGenerating) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Top header bar
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompanionOrb(
                        size = 44.dp,
                        isActive = isGenerating || voiceState.isSpeaking,
                        accentColor = personalityColor(profile.personalityEnum)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "ANKUSH AI",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            AiTransparencyBadge(compact = true)
                        }
                        Text(
                            text = "${profile.personalityEnum.displayName} • ${profile.languageEnum.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = personalityColor(profile.personalityEnum)
                        )
                    }
                    IconButton(
                        onClick = onToggleSpeakerMute,
                        modifier = Modifier.testTag("chat_speaker_button")
                    ) {
                        Icon(
                            imageVector = if (speakerMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.cd_speaker_toggle),
                            tint = if (speakerMuted) MaterialTheme.colorScheme.onSurfaceVariant else ElectricBlue
                        )
                    }
                    IconButton(
                        onClick = onNewChat,
                        modifier = Modifier.testTag("chat_new_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddComment,
                            contentDescription = stringResource(R.string.cd_new_chat)
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("chat_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_settings)
                        )
                    }
                }

                // Quick personality mode switcher
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(PersonalityMode.entries) { mode ->
                        val selected = mode == profile.personalityEnum
                        val accent = personalityColor(mode)
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPersonality(mode) },
                            label = { Text(mode.displayName, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.22f),
                                selectedLabelColor = accent
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outline,
                                selectedBorderColor = accent
                            ),
                            modifier = Modifier.testTag("chat_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (!isOnline) {
            OfflineBanner()
        }

        micPermissionNotice?.let { notice ->
            ErrorBanner(message = notice, onDismiss = { micPermissionNotice = null })
        }

        voiceState.errorMessage?.let { vErr ->
            ErrorBanner(message = vErr, onDismiss = onClearVoiceError)
        }

        // Messages area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty() && !isGenerating) {
                EmptyChatState(
                    profile = profile,
                    onStarterClick = onSendMessage,
                    onOpenVoiceMode = onOpenVoiceMode
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages, key = { it.id.ifBlank { it.hashCode().toString() } }) { message ->
                        ChatBubble(
                            message = message,
                            accentColor = personalityColor(message.personalityEnum),
                            onSpeak = { onSpeakMessage(message.text) }
                        )
                    }
                    if (isGenerating) {
                        item(key = "streaming_turn") {
                            StreamingBubble(
                                partialText = streamingText,
                                accentColor = personalityColor(profile.personalityEnum)
                            )
                        }
                    }
                }
            }
        }

        // Error state banner for failed AI turn
        if (generationState is GenerationState.Error) {
            ErrorBanner(
                message = generationState.message,
                onRetry = { onRetryError(generationState.failedPrompt) },
                onDismiss = onDismissError
            )
        }

        // Explicit memory consent suggestion card
        AnimatedVisibility(visible = memorySuggestion != null) {
            memorySuggestion?.let { suggestion ->
                MemorySuggestionBanner(
                    suggestion = suggestion,
                    onSave = onAcceptMemory,
                    onDismiss = onDismissMemory
                )
            }
        }

        // Composer bar
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onOpenVoiceMode,
                    modifier = Modifier.testTag("chat_open_voice_mode_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Open voice chat studio",
                        tint = ElectricBlue
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it.take(4000) },
                    placeholder = {
                        Text(
                            text = when (profile.languageEnum) {
                                LanguagePreference.HINDI -> "अपना संदेश लिखें..."
                                LanguagePreference.HINGLISH -> "Apna message likho..."
                                LanguagePreference.ENGLISH -> "Message ANKUSH AI..."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                val showSend = inputText.isNotBlank()
                if (showSend) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(AnkushGradients.PrimaryAccent)
                            .clickable(enabled = !isGenerating) {
                                val text = inputText.trim()
                                if (text.isNotEmpty()) {
                                    inputText = ""
                                    onSendMessage(text)
                                }
                            }
                            .testTag("chat_send_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    val listening = voiceState.isListening || voiceState.isListeningStarting
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (listening) MaterialTheme.colorScheme.error
                                else ElectricViolet
                            )
                            .clickable {
                                if (listening) {
                                    onStopDictation()
                                } else {
                                    micPermissionNotice = null
                                    onClearVoiceError()
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        onStartDictation()
                                    } else {
                                        audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            }
                            .testTag("chat_mic_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (listening) stringResource(R.string.cd_mic_stop)
                            else stringResource(R.string.cd_mic_start),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatState(
    profile: UserProfile,
    onStarterClick: (String) -> Unit,
    onOpenVoiceMode: () -> Unit
) {
    val starters = when (profile.languageEnum) {
        LanguagePreference.HINDI -> listOf(
            "आज मेरा दिन थोड़ा थकाने वाला रहा, थोड़ी बात करते हैं",
            "मुझे एक हल्का-फुल्का मज़ेदार चुटकुला सुनाओ",
            "मैं अपने करियर को लेकर सलाह चाहता हूँ"
        )
        LanguagePreference.HINGLISH -> listOf(
            "Aaj thoda stress feel ho raha hai, baat karte hain",
            "Koi mast funny joke sunao na!",
            "Mere daily routine ko better banane ke ideas do"
        )
        LanguagePreference.ENGLISH -> listOf(
            "I've had a long day, can we talk for a bit?",
            "Make me laugh with something lighthearted",
            "Help me plan a calm and productive evening"
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            CompanionOrb(
                size = 132.dp,
                isActive = true,
                accentColor = personalityColor(profile.personalityEnum)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Hey ${profile.displayName}!",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "I'm ANKUSH AI — your ${profile.personalityEnum.displayName.lowercase()} AI companion. Always here to listen, never pretending to be human.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        items(starters) { prompt ->
            Surface(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .clickable { onStarterClick(prompt) },
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.8f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, GlassStroke)
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = onOpenVoiceMode,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ElectricBlue)
                Spacer(Modifier.width(8.dp))
                Text("Try Hands-Free Voice Chat")
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    accentColor: Color,
    onSpeak: () -> Unit
) {
    val isUser = message.roleEnum == MessageRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (isUser) {
            Box(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                    .background(AnkushGradients.UserBubble)
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White
                )
            }
        } else {
            Surface(
                modifier = Modifier.widthIn(max = 320.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp)) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "ANKUSH AI • ${message.personalityEnum.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor
                        )
                        IconButton(onClick = onSpeak) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.cd_speak_message),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingBubble(
    partialText: String?,
    accentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 320.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
        ) {
            if (partialText.isNullOrBlank()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                    Text(
                        text = "ANKUSH AI is thinking...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = partialText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun MemorySuggestionBanner(
    suggestion: MemorySuggestion,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("memory_suggestion_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = ElectricViolet,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Save to long-term memory?",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "\"${suggestion.content}\" (${suggestion.category.displayName})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("memory_suggestion_dismiss")
                ) {
                    Text("Not now")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onSave,
                    modifier = Modifier.testTag("memory_suggestion_save")
                ) {
                    Text("Save")
                }
            }
        }
    }
}
