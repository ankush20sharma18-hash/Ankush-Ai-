package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.R
import com.example.data.model.LanguagePreference
import com.example.data.model.UserProfile
import com.example.data.model.VoiceGender
import com.example.data.voice.VoiceEngineState
import com.example.ui.components.AiTransparencyBadge
import com.example.ui.components.CompanionOrb
import com.example.ui.components.ErrorBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.InfoNoticeBanner
import com.example.ui.components.OfflineBanner
import com.example.ui.components.personalityColor
import com.example.ui.theme.AnkushGradients
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorRose
import com.example.ui.viewmodel.GenerationState

@Composable
fun VoiceChatScreen(
    profile: UserProfile,
    voiceState: VoiceEngineState,
    generationState: GenerationState,
    speakerMuted: Boolean,
    isOnline: Boolean,
    lastPrompt: String,
    lastReply: String,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onToggleSpeakerMute: () -> Unit,
    onSelectVoiceGender: (VoiceGender) -> Unit,
    onSelectLanguage: (LanguagePreference) -> Unit,
    onPreviewVoice: (VoiceGender, LanguagePreference) -> Unit,
    onRetryError: (String) -> Unit,
    onDismissError: () -> Unit,
    onClearVoiceError: () -> Unit = {},
    onClearVoiceNotice: () -> Unit = {},
    onRefreshVoiceStatus: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permissionError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        onRefreshVoiceStatus()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshVoiceStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshVoiceStatus()
        if (granted) {
            permissionError = null
            onStartListening()
        } else {
            val activity = context.findActivity()
            val showRationale = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.RECORD_AUDIO
            )
            permissionError = if (showRationale) {
                "Android Microphone permission (RECORD_AUDIO) is required for voice input. Tap Speak to allow it, or use Text Chat."
            } else {
                "Microphone permission (RECORD_AUDIO) is blocked. Enable it in Android Settings > Apps > ANKUSH AI > Permissions, or use Text Chat."
            }
        }
    }

    val isThinking = generationState is GenerationState.Thinking || generationState is GenerationState.Streaming
    val isMicActive = voiceState.isListening || voiceState.isListeningStarting
    val accentColor = personalityColor(profile.personalityEnum)

    val statusText = when {
        voiceState.isListeningStarting -> "Starting microphone..."
        voiceState.isListening -> "Listening (${profile.languageEnum.displayName})..."
        voiceState.isProcessingSpeech -> "Processing speech..."
        isThinking -> "ANKUSH AI is thinking..."
        voiceState.isSpeaking -> "Speaking with ${profile.voiceEnum.displayName}..."
        !voiceState.isRecognizerAvailable -> "Speech recognition unavailable on this device"
        !isOnline -> "Offline — Voice AI needs internet"
        else -> "Tap the mic to speak in ${profile.languageEnum.displayName}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Voice Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                AiTransparencyBadge(compact = true)
            }

            if (!isOnline) {
                OfflineBanner()
            }

            // Calm non-red banner for SpeechRecognizer unavailability or emulator audio notice.
            voiceState.availabilityNotice?.let { notice ->
                InfoNoticeBanner(
                    message = notice,
                    onDismiss = if (voiceState.isRecognizerAvailable) onClearVoiceNotice else null
                )
            }

            permissionError?.let {
                ErrorBanner(message = it, onDismiss = { permissionError = null })
            }
            voiceState.errorMessage?.let {
                ErrorBanner(message = it, onDismiss = onClearVoiceError)
            }
            if (generationState is GenerationState.Error) {
                ErrorBanner(
                    message = generationState.message,
                    onRetry = { onRetryError(generationState.failedPrompt) },
                    onDismiss = onDismissError
                )
            }

            // Language quick switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                LanguagePreference.entries.forEach { lang ->
                    FilterChip(
                        selected = profile.languageEnum == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang.displayName) },
                        modifier = Modifier.testTag("voice_lang_${lang.name.lowercase()}")
                    )
                }
            }

            if (profile.languageEnum == LanguagePreference.HINGLISH) {
                Text(
                    text = "Android SpeechRecognizer has no native Hinglish locale; it listens with en-IN & hi-IN preference.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("hinglish_locale_note")
                )
            }

            // Voice Gender Preference
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VoiceGender.entries.forEach { gender ->
                    val selected = profile.voiceEnum == gender
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                onSelectVoiceGender(gender)
                                onPreviewVoice(gender, profile.languageEnum)
                            }
                            .testTag("voice_gender_${gender.name.lowercase()}"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) ElectricViolet.copy(alpha = 0.24f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.5.dp,
                            if (selected) ElectricBlue else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = if (selected) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (gender == VoiceGender.FEMALE) "Female" else "Male",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Reactive Orb Centerpiece
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompanionOrb(
                size = 220.dp,
                isActive = isMicActive || voiceState.isProcessingSpeech || voiceState.isSpeaking || isThinking,
                audioLevel = voiceState.rmsDbLevel,
                accentColor = accentColor
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = if (isMicActive || voiceState.isProcessingSpeech) ElectricBlue else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("voice_status_text")
            )
            Text(
                text = "Voice uses Android SpeechRecognizer (${profile.languageEnum.localeTag}) & on-device TTS (${voiceState.activeVoiceDescription}).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // Live Transcript / AI Caption card
            val displayPrompt = if ((isMicActive || voiceState.isProcessingSpeech) && voiceState.partialTranscript.isNotBlank()) {
                voiceState.partialTranscript
            } else {
                lastPrompt
            }
            if (displayPrompt.isNotBlank() || lastReply.isNotBlank()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (displayPrompt.isNotBlank()) {
                            Column {
                                Text(
                                    text = "YOU",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlue
                                )
                                Text(
                                    text = displayPrompt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (lastReply.isNotBlank()) {
                            Column {
                                Text(
                                    text = "ANKUSH AI (${profile.personalityEnum.displayName})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor
                                )
                                Text(
                                    text = lastReply,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Controls: Speaker toggle, Primary Mic button, Stop speaking
        Row(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = if (speakerMuted) ErrorRose.copy(alpha = 0.22f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleSpeakerMute)
                        .testTag("voice_speaker_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (speakerMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.cd_speaker_toggle),
                            tint = if (speakerMuted) ErrorRose else ElectricBlue,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (speakerMuted) "Muted" else "Speaker",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isMicActive -> Brush.linearGradient(listOf(ErrorRose, Color(0xFFBE123C)))
                                !voiceState.isRecognizerAvailable -> Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    )
                                )
                                else -> AnkushGradients.PrimaryAccent
                            }
                        )
                        .clickable(enabled = !isThinking && !voiceState.isProcessingSpeech) {
                            if (isMicActive) {
                                onStopListening()
                            } else {
                                permissionError = null
                                onClearVoiceError()
                                onRefreshVoiceStatus()

                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED

                                if (!granted) {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    onStartListening()
                                }
                            }
                        }
                        .testTag("voice_mic_primary_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isMicActive) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (isMicActive) stringResource(R.string.cd_mic_stop)
                        else stringResource(R.string.cd_mic_start),
                        tint = if (!voiceState.isRecognizerAvailable && !isMicActive)
                            MaterialTheme.colorScheme.onSurfaceVariant
                        else Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        voiceState.isListeningStarting -> "Starting..."
                        voiceState.isListening -> "Tap to stop"
                        voiceState.isProcessingSpeech -> "Processing..."
                        !voiceState.isRecognizerAvailable -> "Check Voice"
                        else -> "Speak"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .clickable(enabled = voiceState.isSpeaking, onClick = onStopSpeaking)
                        .testTag("voice_stop_speech_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop AI voice playback",
                            tint = if (voiceState.isSpeaking) ElectricViolet
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Stop TTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
