package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.firebase.ensureAndReadAppCheckDebugToken
import com.example.data.firebase.getAppCheckDebugToken
import com.example.data.model.LanguagePreference
import com.example.data.model.PersonalityMode
import com.example.data.model.UserProfile
import com.example.data.model.VoiceGender
import com.example.ui.components.ConsentNoticeRow
import com.example.ui.components.GlassCard
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ErrorRose

@Composable
fun SettingsScreen(
    profile: UserProfile,
    userEmail: String?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onUpdateName: (String) -> Unit,
    onUpdateLanguage: (LanguagePreference) -> Unit,
    onUpdateVoiceGender: (VoiceGender) -> Unit,
    onUpdatePersonality: (PersonalityMode) -> Unit,
    onUpdateAutoSpeak: (Boolean) -> Unit,
    onUpdateMemoryConsent: (Boolean) -> Unit,
    onPreviewVoice: (VoiceGender, LanguagePreference) -> Unit,
    onClearAllChats: () -> Unit,
    onClearAllMemories: () -> Unit,
    onDeleteAccountData: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)

    var nameInput by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var confirmClearChats by remember { mutableStateOf(false) }
    var confirmClearMemories by remember { mutableStateOf(false) }
    var confirmDeleteAccount by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                Text(
                    text = "Settings & Privacy",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Profile card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Profile", style = MaterialTheme.typography.titleMedium)
                    if (!userEmail.isNullOrBlank()) {
                        Text(
                            text = "Signed in as $userEmail",
                            style = MaterialTheme.typography.bodySmall,
                            color = ElectricBlue
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it.take(60) },
                            label = { Text("Display name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_name_input")
                        )
                        Button(
                            onClick = { onUpdateName(nameInput) },
                            enabled = nameInput.trim().isNotEmpty() && nameInput.trim() != profile.displayName
                        ) {
                            Text("Save")
                        }
                    }
                }
            }

            // Language & Personality
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Language & Personality", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LanguagePreference.entries) { lang ->
                            FilterChip(
                                selected = profile.languageEnum == lang,
                                onClick = { onUpdateLanguage(lang) },
                                label = { Text("${lang.displayName} (${lang.nativeLabel})") }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PersonalityMode.entries) { mode ->
                            FilterChip(
                                selected = profile.personalityEnum == mode,
                                onClick = { onUpdatePersonality(mode) },
                                label = { Text(mode.displayName) }
                            )
                        }
                    }
                }
            }

            // Voice settings
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Voice Output (TTS)", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { onPreviewVoice(profile.voiceEnum, profile.languageEnum) }) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceGender.entries.forEach { gender ->
                            FilterChip(
                                selected = profile.voiceEnum == gender,
                                onClick = { onUpdateVoiceGender(gender) },
                                label = { Text(gender.displayName) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Auto-speak replies in chat", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = profile.autoSpeakReplies,
                            onCheckedChange = onUpdateAutoSpeak
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Psychology, contentDescription = null, tint = ElectricBlue)
                            Spacer(Modifier.width(8.dp))
                            Text("Long-term memory consent", style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(
                            checked = profile.memoryConsentGranted,
                            onCheckedChange = onUpdateMemoryConsent
                        )
                    }
                }
            }

            // Privacy & Data Controls
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Data & Account Controls", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(
                        onClick = { confirmClearChats = true },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_chats_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Clear All Chat History")
                    }
                    OutlinedButton(
                        onClick = { confirmClearMemories = true },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_memories_button")
                    ) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Clear All Saved Memories")
                    }
                    Button(
                        onClick = { confirmDeleteAccount = true },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ErrorRose.copy(alpha = 0.2f), contentColor = ErrorRose),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_delete_account_data_button")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Delete All Account Data & Sign Out")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            }

            // Transparency & Architecture Note
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = ElectricBlue)
                        Text("About ANKUSH AI", style = MaterialTheme.typography.titleMedium)
                    }
                    ConsentNoticeRow(
                        title = "Transparent AI Companion",
                        subtitle = "ANKUSH AI is an artificial intelligence system — not a real human. It never replaces real relationships or professional support."
                    )
                    ConsentNoticeRow(
                        title = "Keyless Free-Tier Gemini Backend",
                        subtitle = "Powered by Firebase AI Logic (gemini-4-hydrogen with gemini-3.5-flash-lite fallback) protected by Firebase App Check. Zero hardcoded API keys."
                    )
                    ConsentNoticeRow(
                        title = "Private Cloud Persistence",
                        subtitle = "Conversations and consented memories are stored in Firestore under your Google UID with strict per-user security rules."
                    )
                }
            }
            if (BuildConfig.DEBUG) {
                AppCheckDebugTokenCard()
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (confirmClearChats) {
        AlertDialog(
            onDismissRequest = { confirmClearChats = false },
            title = { Text("Clear all chats?") },
            text = { Text("All saved conversations and messages will be permanently deleted.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearChats = false
                        onClearAllChats()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorRose)
                ) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClearChats = false }) { Text("Cancel") } }
        )
    }

    if (confirmClearMemories) {
        AlertDialog(
            onDismissRequest = { confirmClearMemories = false },
            title = { Text("Clear all memories?") },
            text = { Text("All consented long-term memory entries will be permanently removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearMemories = false
                        onClearAllMemories()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorRose)
                ) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClearMemories = false }) { Text("Cancel") } }
        )
    }

    if (confirmDeleteAccount) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAccount = false },
            title = { Text("Delete all account data?") },
            text = { Text("This permanently deletes your profile, all conversations, all messages, and all memories from Firestore, then signs you out.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteAccount = false
                        onDeleteAccountData()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorRose)
                ) { Text("Delete Everything") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAccount = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AppCheckDebugTokenCard() {
    val context = LocalContext.current
    var debugToken by remember(context) { mutableStateOf(getAppCheckDebugToken(context)) }
    var isLoading by remember { mutableStateOf(debugToken.isNullOrBlank()) }
    var revealed by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        if (debugToken.isNullOrBlank()) {
            isLoading = true
            ensureAndReadAppCheckDebugToken(context) { token ->
                debugToken = token
                isLoading = false
            }
        }
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BugReport,
                    contentDescription = null,
                    tint = ElectricBlue
                )
                Text(
                    text = "App Check Debug Token (Debug Only)",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                text = "Reads the real token created by Firebase DebugAppCheckProvider on this phone. Register it in Firebase Console → App Check → Apps → Manage debug tokens. Hidden in release builds.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isLoading) {
                Text(
                    text = "Reading token from Firebase App Check...",
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricBlue
                )
            } else if (debugToken.isNullOrBlank()) {
                Text(
                    text = "No token stored yet. Send one message in Chat (even if it returns HTTP 403), then tap Refresh.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorRose
                )
                OutlinedButton(
                    onClick = {
                        isLoading = true
                        copied = false
                        ensureAndReadAppCheckDebugToken(context) { token ->
                            debugToken = token
                            isLoading = false
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_refresh_debug_token_button")
                ) {
                    Text("Refresh Token")
                }
            } else {
                val tokenValue = debugToken!!
                SelectionContainer {
                    Text(
                        text = if (revealed) tokenValue else "••••••••-••••-••••-••••-••••••••••••",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("settings_debug_token_value")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { revealed = !revealed },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_toggle_debug_token_button")
                    ) {
                        Icon(
                            imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (revealed) "Hide" else "Show")
                    }
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("App Check Debug Token", tokenValue)
                            )
                            copied = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_copy_debug_token_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (copied) "Copied!" else "Copy Token")
                    }
                }
            }
        }
    }
}
