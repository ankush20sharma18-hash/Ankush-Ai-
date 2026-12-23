package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.LanguagePreference
import com.example.data.model.PersonalityMode
import com.example.data.model.VoiceGender
import com.example.ui.components.AiTransparencyBadge
import com.example.ui.components.CompanionOrb
import com.example.ui.components.ConsentNoticeRow
import com.example.ui.components.GlassCard
import com.example.ui.components.personalityColor
import com.example.ui.theme.AnkushGradients
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet

@Composable
fun OnboardingScreen(
    initialName: String,
    isSaving: Boolean,
    onPreviewVoice: (VoiceGender, LanguagePreference) -> Unit,
    onFinish: (
        displayName: String,
        language: LanguagePreference,
        voiceGender: VoiceGender,
        personality: PersonalityMode,
        autoSpeak: Boolean,
        memoryConsent: Boolean
    ) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(initialName.ifBlank { "" }) }
    var selectedLanguage by remember { mutableStateOf(LanguagePreference.HINGLISH) }
    var selectedVoice by remember { mutableStateOf(VoiceGender.FEMALE) }
    var selectedPersonality by remember { mutableStateOf(PersonalityMode.ALL_IN_ONE) }
    var autoSpeak by remember { mutableStateOf(true) }
    var memoryConsent by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with step dots
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step > 0) {
                    IconButton(
                        onClick = { step -= 1 },
                        modifier = Modifier.testTag("onboarding_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Previous step"
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { idx ->
                        val active = idx == step
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 28.dp else 10.dp)
                                .background(
                                    color = if (active) ElectricBlue else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                        )
                    }
                }

                AiTransparencyBadge(compact = true)
            }

            Spacer(modifier = Modifier.height(12.dp))
            CompanionOrb(
                size = 112.dp,
                isActive = step == 1,
                accentColor = personalityColor(selectedPersonality)
            )
            Spacer(modifier = Modifier.height(14.dp))

            AnimatedContent(targetState = step, label = "onboardingStep") { current ->
                when (current) {
                    0 -> StepIdentityLanguage(
                        name = name,
                        onNameChange = { name = it.take(60) },
                        selectedLanguage = selectedLanguage,
                        onSelectLanguage = { selectedLanguage = it }
                    )
                    1 -> StepPersonalityVoice(
                        selectedPersonality = selectedPersonality,
                        onSelectPersonality = { selectedPersonality = it },
                        selectedVoice = selectedVoice,
                        onSelectVoice = { selectedVoice = it },
                        autoSpeak = autoSpeak,
                        onAutoSpeakChange = { autoSpeak = it },
                        onPreview = { onPreviewVoice(selectedVoice, selectedLanguage) }
                    )
                    else -> StepConsentTransparency(
                        memoryConsent = memoryConsent,
                        onMemoryConsentChange = { memoryConsent = it }
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        // Bottom CTA
        Button(
            onClick = {
                if (step < 2) {
                    step += 1
                } else {
                    onFinish(
                        name.trim().ifBlank { "Friend" },
                        selectedLanguage,
                        selectedVoice,
                        selectedPersonality,
                        autoSpeak,
                        memoryConsent
                    )
                }
            },
            enabled = !isSaving,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = Color.White,
                disabledContainerColor = Color.Transparent
            ),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .height(54.dp)
                .background(AnkushGradients.PrimaryAccent, RoundedCornerShape(18.dp))
                .testTag(if (step < 2) "onboarding_next_button" else "onboarding_finish_button")
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("Setting up...")
            } else if (step < 2) {
                Text("Continue", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
            } else {
                Icon(Icons.Rounded.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Start Chatting", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun StepIdentityLanguage(
    name: String,
    onNameChange: (String) -> Unit,
    selectedLanguage: LanguagePreference,
    onSelectLanguage: (LanguagePreference) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Namaste, I'm ANKUSH AI",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "What should I call you, and which language feels most natural?",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("Your preferred name") },
            placeholder = { Text("e.g., Ankush, Priya, Aarav") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricBlue,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_name_input")
        )

        Text(
            text = "Conversation Language",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LanguagePreference.entries.forEach { lang ->
                val selected = lang == selectedLanguage
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectLanguage(lang) }
                        .testTag("lang_option_${lang.name.lowercase()}"),
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) ElectricViolet.copy(alpha = 0.22f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.5.dp,
                        if (selected) ElectricBlue else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = lang.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = lang.nativeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = ElectricBlue
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepPersonalityVoice(
    selectedPersonality: PersonalityMode,
    onSelectPersonality: (PersonalityMode) -> Unit,
    selectedVoice: VoiceGender,
    onSelectVoice: (VoiceGender) -> Unit,
    autoSpeak: Boolean,
    onAutoSpeakChange: (Boolean) -> Unit,
    onPreview: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Choose vibe & voice",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Switch modes anytime right from chat.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PersonalityMode.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { mode ->
                        val selected = mode == selectedPersonality
                        val accent = personalityColor(mode)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectPersonality(mode) }
                                .testTag("personality_option_${mode.name.lowercase()}"),
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) accent.copy(alpha = 0.2f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.5.dp,
                                if (selected) accent else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = mode.hindiLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Voice Preference (On-device TTS)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(
                onClick = onPreview,
                modifier = Modifier.testTag("preview_voice_button")
            ) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Test")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VoiceGender.entries.forEach { voice ->
                val selected = voice == selectedVoice
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectVoice(voice) }
                        .testTag("voice_option_${voice.name.lowercase()}"),
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) ElectricBlue.copy(alpha = 0.2f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.5.dp,
                        if (selected) ElectricBlue else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = if (selected) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = voice.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = voice.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-speak AI replies",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Read replies aloud automatically",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoSpeak,
                    onCheckedChange = onAutoSpeakChange,
                    modifier = Modifier.testTag("auto_speak_switch")
                )
            }
        }
    }
}

@Composable
private fun StepConsentTransparency(
    memoryConsent: Boolean,
    onMemoryConsentChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Transparency & Memory Consent",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ConsentNoticeRow(
                    title = "I am an AI, not a human",
                    subtitle = "ANKUSH AI is warm, empathetic, and conversational, but always honest that it is an AI companion—not a real person."
                )
                ConsentNoticeRow(
                    title = "Free-tier backend security",
                    subtitle = "Replies run via Firebase AI Logic with App Check. No API keys are hardcoded inside this Android app."
                )
                ConsentNoticeRow(
                    title = "Full control of your data",
                    subtitle = "You can edit/delete any memory, clear chat history, or wipe all cloud data anytime in Settings."
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = ElectricViolet,
                    modifier = Modifier.size(28.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Optional Long-Term Memory",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "When ON, ANKUSH AI asks your permission before saving helpful preferences to your private Firestore account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = memoryConsent,
                    onCheckedChange = onMemoryConsentChange,
                    modifier = Modifier.testTag("memory_consent_switch")
                )
            }
        }

        Text(
            text = if (memoryConsent)
                "Memory is ON — you can review, edit, or delete every saved item."
            else
                "Memory is OFF — ANKUSH AI will only remember the current conversation.",
            style = MaterialTheme.typography.bodySmall,
            color = if (memoryConsent) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
