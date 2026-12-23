package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.CompanionRepository
import com.example.data.firebase.performSignOut
import com.example.data.model.UserProfile
import com.example.data.util.NetworkMonitor
import com.example.data.voice.VoiceManager
import com.example.ui.components.CosmicBackdrop
import com.example.ui.components.ErrorBanner
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceChatScreen
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.viewmodel.CompanionViewModel
import com.example.ui.viewmodel.ProfileUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

enum class AnkushTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CHAT("chat", "Chat", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    VOICE("voice", "Voice", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    HISTORY("history", "History", Icons.Rounded.History, Icons.Outlined.History),
    MEMORY("memory", "Memory", Icons.Rounded.Psychology, Icons.Outlined.Psychology)
}

@Composable
fun AnkushAppRoot() {
    var initError by remember { mutableStateOf<String?>(null) }
    val firebaseAuth = remember {
        try {
            Firebase.auth
        } catch (e: Exception) {
            initError = e.localizedMessage ?: "Firebase Authentication failed to initialize."
            null
        }
    }

    if (firebaseAuth == null) {
        CosmicBackdrop {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                ErrorBanner(message = initError ?: "Unable to initialize ANKUSH AI.")
            }
        }
        return
    }

    var currentUser by remember { mutableStateOf(firebaseAuth.currentUser) }

    DisposableEffect(firebaseAuth) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = firebaseAuth.currentUser })
    } else {
        val user = currentUser!!
        key(user.uid) {
            AuthenticatedCompanionShell(
                userId = user.uid,
                userEmail = user.email,
                googleDisplayName = user.displayName.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedCompanionShell(
    userId: String,
    userEmail: String?,
    googleDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val voiceManager = remember { VoiceManager(context) }
    val networkMonitor = remember { NetworkMonitor(context) }
    DisposableEffect(Unit) {
        onDispose {
            voiceManager.release()
            networkMonitor.release()
        }
    }

    val repository = remember { CompanionRepository(context) }
    val viewModel: CompanionViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                CompanionViewModel(
                    userId = userId,
                    repository = repository,
                    voiceManager = voiceManager,
                    networkMonitor = networkMonitor
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val speakerMuted by viewModel.speakerMuted.collectAsStateWithLifecycle()
    val pendingSuggestion by viewModel.pendingMemorySuggestion.collectAsStateWithLifecycle()
    val bannerError by viewModel.bannerError.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusyAction.collectAsStateWithLifecycle()
    val lastVoicePrompt by viewModel.lastVoicePrompt.collectAsStateWithLifecycle()
    val lastVoiceReply by viewModel.lastVoiceReply.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusToast) {
        statusToast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusToast()
        }
    }

    var selectedTab by rememberSaveable { mutableStateOf(AnkushTab.CHAT) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    CosmicBackdrop {
        when (val pState = profileState) {
            ProfileUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = ElectricBlue)
                        Text(
                            text = "Preparing ANKUSH AI...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                }
            }

            is ProfileUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ErrorBanner(message = pState.message)
                }
            }

            is ProfileUiState.Ready -> {
                val profile = pState.profile
                if (profile == null || !profile.onboardingCompleted) {
                    OnboardingScreen(
                        initialName = googleDisplayName.substringBefore(" "),
                        isSaving = isBusy,
                        onPreviewVoice = { gender, lang -> viewModel.previewVoice(gender, lang) },
                        onFinish = { name, lang, voice, personality, autoSpeak, consent ->
                            viewModel.completeOnboarding(name, lang, voice, personality, autoSpeak, consent)
                        }
                    )
                } else if (showSettings) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.safeDrawing
                    ) { innerPadding ->
                        Box(modifier = Modifier.padding(innerPadding)) {
                            SettingsScreen(
                                profile = profile,
                                userEmail = userEmail,
                                isBusy = isBusy,
                                onBack = { showSettings = false },
                                onUpdateName = viewModel::updateDisplayName,
                                onUpdateLanguage = viewModel::updateLanguage,
                                onUpdateVoiceGender = viewModel::updateVoiceGender,
                                onUpdatePersonality = viewModel::updatePersonality,
                                onUpdateAutoSpeak = viewModel::updateAutoSpeak,
                                onUpdateMemoryConsent = viewModel::updateMemoryConsent,
                                onPreviewVoice = viewModel::previewVoice,
                                onClearAllChats = viewModel::clearAllConversations,
                                onClearAllMemories = viewModel::clearAllMemories,
                                onDeleteAccountData = {
                                    viewModel.deleteAccountData {
                                        showSettings = false
                                        performSignOut(credentialManager, scope)
                                    }
                                },
                                onSignOut = {
                                    showSettings = false
                                    performSignOut(credentialManager, scope)
                                }
                            )
                        }
                    }
                } else {
                    MainAdaptiveScaffold(
                        profile = profile,
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                        bannerError = bannerError,
                        onDismissBannerError = viewModel::clearBannerError,
                        snackbarHostState = snackbarHostState
                    ) {
                        when (selectedTab) {
                            AnkushTab.CHAT -> ChatScreen(
                                profile = profile,
                                messages = messages,
                                generationState = generationState,
                                voiceState = voiceState,
                                speakerMuted = speakerMuted,
                                isOnline = isOnline,
                                memorySuggestion = pendingSuggestion,
                                onSendMessage = { viewModel.sendMessage(it, fromVoiceMode = false) },
                                onNewChat = viewModel::startNewChat,
                                onSelectPersonality = viewModel::updatePersonality,
                                onOpenVoiceMode = { selectedTab = AnkushTab.VOICE },
                                onOpenSettings = { showSettings = true },
                                onSpeakMessage = viewModel::speakMessage,
                                onToggleSpeakerMute = viewModel::toggleSpeakerMuted,
                                onStartDictation = viewModel::startVoiceTurn,
                                onStopDictation = viewModel::stopVoiceListening,
                                onClearVoiceError = viewModel::clearVoiceError,
                                onAcceptMemory = viewModel::acceptMemorySuggestion,
                                onDismissMemory = viewModel::dismissMemorySuggestion,
                                onRetryError = { viewModel.sendMessage(it, fromVoiceMode = false) },
                                onDismissError = viewModel::clearGenerationError
                            )

                            AnkushTab.VOICE -> VoiceChatScreen(
                                profile = profile,
                                voiceState = voiceState,
                                generationState = generationState,
                                speakerMuted = speakerMuted,
                                isOnline = isOnline,
                                lastPrompt = lastVoicePrompt,
                                lastReply = lastVoiceReply,
                                onStartListening = viewModel::startVoiceTurn,
                                onStopListening = viewModel::stopVoiceListening,
                                onClearVoiceError = viewModel::clearVoiceError,
                                onClearVoiceNotice = viewModel::clearVoiceNotice,
                                onRefreshVoiceStatus = viewModel::refreshVoiceStatus,
                                onStopSpeaking = viewModel::stopSpeaking,
                                onToggleSpeakerMute = viewModel::toggleSpeakerMuted,
                                onSelectVoiceGender = viewModel::updateVoiceGender,
                                onSelectLanguage = viewModel::updateLanguage,
                                onPreviewVoice = viewModel::previewVoice,
                                onRetryError = { viewModel.sendMessage(it, fromVoiceMode = true) },
                                onDismissError = viewModel::clearGenerationError
                            )

                            AnkushTab.HISTORY -> HistoryScreen(
                                conversations = conversations,
                                activeConversationId = activeConversationId,
                                onOpenConversation = { id ->
                                    viewModel.selectConversation(id)
                                    selectedTab = AnkushTab.CHAT
                                },
                                onNewChat = {
                                    viewModel.startNewChat()
                                    selectedTab = AnkushTab.CHAT
                                },
                                onDeleteConversation = viewModel::deleteConversation,
                                onClearAll = viewModel::clearAllConversations
                            )

                            AnkushTab.MEMORY -> MemoryScreen(
                                profile = profile,
                                memories = memories,
                                onToggleConsent = viewModel::updateMemoryConsent,
                                onAddMemory = viewModel::addManualMemory,
                                onEditMemory = viewModel::editMemory,
                                onDeleteMemory = viewModel::deleteMemory,
                                onClearAllMemories = viewModel::clearAllMemories
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainAdaptiveScaffold(
    profile: UserProfile,
    selectedTab: AnkushTab,
    onSelectTab: (AnkushTab) -> Unit,
    bannerError: String?,
    onDismissBannerError: () -> Unit,
    snackbarHostState: SnackbarHostState,
    content: @Composable () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    AnkushTab.entries.forEach { tab ->
                        val selected = tab == selectedTab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onSelectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("nav_${tab.route}")
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    bannerError?.let {
                        ErrorBanner(message = it, onDismiss = onDismissBannerError)
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        content()
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        AnkushTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricBlue,
                                    selectedTextColor = ElectricBlue,
                                    indicatorColor = ElectricViolet.copy(alpha = 0.24f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    bannerError?.let {
                        ErrorBanner(message = it, onDismiss = onDismissBannerError)
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        content()
                    }
                }
            }
        }
    }
}
