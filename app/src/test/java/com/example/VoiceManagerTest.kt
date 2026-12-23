package com.example

import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.LanguagePreference
import com.example.data.model.UserProfile
import com.example.data.voice.VoiceEngineState
import com.example.data.voice.VoiceManager
import com.example.ui.screens.VoiceChatScreen
import com.example.ui.theme.AnkushAiTheme
import com.example.ui.viewmodel.GenerationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceManagerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `formatSpeechError includes real Android error constant and code for every case`() {
        val codes = listOf(
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT to "ERROR_NETWORK_TIMEOUT",
            SpeechRecognizer.ERROR_NETWORK to "ERROR_NETWORK",
            SpeechRecognizer.ERROR_AUDIO to "ERROR_AUDIO",
            SpeechRecognizer.ERROR_SERVER to "ERROR_SERVER",
            SpeechRecognizer.ERROR_CLIENT to "ERROR_CLIENT",
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT to "ERROR_SPEECH_TIMEOUT",
            SpeechRecognizer.ERROR_NO_MATCH to "ERROR_NO_MATCH",
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY to "ERROR_RECOGNIZER_BUSY",
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS to "ERROR_INSUFFICIENT_PERMISSIONS",
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS to "ERROR_TOO_MANY_REQUESTS",
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED to "ERROR_SERVER_DISCONNECTED",
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED to "ERROR_LANGUAGE_NOT_SUPPORTED",
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE to "ERROR_LANGUAGE_UNAVAILABLE"
        )

        codes.forEach { (code, name) ->
            val msg = VoiceManager.formatSpeechError(
                errorCode = code,
                language = LanguagePreference.HINDI,
                isEmulator = false
            )
            assertTrue("Expected $name in '$msg'", msg.contains(name))
            assertTrue("Expected code $code in '$msg'", msg.contains("code $code"))
        }
    }

    @Test
    fun `formatSpeechError distinguishes emulator silence from physical device audio`() {
        val emulatorMsg = VoiceManager.formatSpeechError(
            errorCode = SpeechRecognizer.ERROR_NO_MATCH,
            language = LanguagePreference.ENGLISH,
            isEmulator = true
        )
        assertTrue(emulatorMsg.contains("ERROR_NO_MATCH (code 7)"))
        assertTrue(emulatorMsg.contains("Emulator", ignoreCase = true))

        val deviceNoAudioMsg = VoiceManager.formatSpeechError(
            errorCode = SpeechRecognizer.ERROR_NO_MATCH,
            language = LanguagePreference.HINDI,
            isEmulator = false,
            heardAudio = false
        )
        assertTrue(deviceNoAudioMsg.contains("ERROR_NO_MATCH (code 7)"))
        assertTrue(deviceNoAudioMsg.contains("Hindi"))

        val deviceHeardAudioMsg = VoiceManager.formatSpeechError(
            errorCode = SpeechRecognizer.ERROR_NO_MATCH,
            language = LanguagePreference.HINDI,
            isEmulator = false,
            heardAudio = true
        )
        assertTrue(deviceHeardAudioMsg.contains("heard audio", ignoreCase = true))
    }

    @Test
    fun `buildRecognitionIntent configures Hindi, English, and Hinglish accurately`() {
        val hindiIntent = VoiceManager.buildRecognitionIntent(
            language = LanguagePreference.HINDI,
            packageName = "com.aistudio.ankushai.xkrvqz"
        )
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, hindiIntent.action)
        assertEquals("hi-IN", hindiIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals("hi-IN", hindiIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE))
        assertEquals(true, hindiIntent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))
        assertEquals(false, hindiIntent.getBooleanExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true))
        assertEquals("com.aistudio.ankushai.xkrvqz", hindiIntent.getStringExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE))
        assertEquals(3, hindiIntent.getIntExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 0))
        assertEquals(2500L, hindiIntent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 0L))

        val englishIntent = VoiceManager.buildRecognitionIntent(
            language = LanguagePreference.ENGLISH,
            packageName = "com.aistudio.ankushai.xkrvqz"
        )
        assertEquals("en-IN", englishIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))

        val hinglishIntent = VoiceManager.buildRecognitionIntent(
            language = LanguagePreference.HINGLISH,
            packageName = "com.aistudio.ankushai.xkrvqz"
        )
        assertEquals("en-IN", hinglishIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals(true, hinglishIntent.getBooleanExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, false))
        val allowed = hinglishIntent.getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES)
        assertEquals(arrayListOf("en-IN", "hi-IN"), allowed)
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, hinglishIntent.action)
    }

    @Test
    fun `buildAvailabilityNotice never reports false error on physical device when available`() {
        assertNull(
            VoiceManager.buildAvailabilityNotice(
                isAvailable = true,
                isEmulator = false,
                serviceLabel = "com.google.android.tts/RecognitionService"
            )
        )

        val emulatorNotice = VoiceManager.buildAvailabilityNotice(
            isAvailable = true,
            isEmulator = true,
            serviceLabel = "com.google.android.tts/RecognitionService"
        )
        assertNotNull(emulatorNotice)
        assertTrue(emulatorNotice!!.contains("Emulator"))

        val unavailableNotice = VoiceManager.buildAvailabilityNotice(
            isAvailable = false,
            isEmulator = true,
            serviceLabel = null
        )
        assertNotNull(unavailableNotice)
        assertTrue(unavailableNotice!!.contains("unavailable", ignoreCase = true))
    }

    @Test
    fun `VoiceChatScreen shows calm notice instead of red error when SpeechRecognizer is unavailable`() {
        val notice = "Android SpeechRecognizer is unavailable on this emulator image."
        composeRule.setContent {
            AnkushAiTheme {
                VoiceChatScreen(
                    profile = UserProfile(preferredLanguage = LanguagePreference.ENGLISH.name),
                    voiceState = VoiceEngineState(
                        isRecognizerAvailable = false,
                        availabilityNotice = notice,
                        errorMessage = null
                    ),
                    generationState = GenerationState.Idle,
                    speakerMuted = false,
                    isOnline = true,
                    lastPrompt = "",
                    lastReply = "",
                    onStartListening = {},
                    onStopListening = {},
                    onStopSpeaking = {},
                    onToggleSpeakerMute = {},
                    onSelectVoiceGender = {},
                    onSelectLanguage = {},
                    onPreviewVoice = { _, _ -> },
                    onRetryError = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNodeWithTag("info_notice_banner").assertIsDisplayed()
        composeRule.onNodeWithText(notice).assertIsDisplayed()
        composeRule.onNodeWithTag("error_banner").assertDoesNotExist()
        composeRule.onNodeWithText("Speech recognition unavailable on this device")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `VoiceChatScreen displays real error message, supports dismiss, and shows Hinglish note`() {
        var dismissed = false
        var stopped = false
        val actualError = VoiceManager.formatSpeechError(
            errorCode = SpeechRecognizer.ERROR_NO_MATCH,
            language = LanguagePreference.HINGLISH,
            isEmulator = true
        )

        composeRule.setContent {
            AnkushAiTheme {
                VoiceChatScreen(
                    profile = UserProfile(preferredLanguage = LanguagePreference.HINGLISH.name),
                    voiceState = VoiceEngineState(
                        isRecognizerAvailable = true,
                        isListening = true,
                        errorMessage = actualError
                    ),
                    generationState = GenerationState.Idle,
                    speakerMuted = false,
                    isOnline = true,
                    lastPrompt = "",
                    lastReply = "",
                    onStartListening = {},
                    onStopListening = { stopped = true },
                    onStopSpeaking = {},
                    onToggleSpeakerMute = {},
                    onSelectVoiceGender = {},
                    onSelectLanguage = {},
                    onPreviewVoice = { _, _ -> },
                    onRetryError = {},
                    onDismissError = {},
                    onClearVoiceError = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("error_banner").assertIsDisplayed()
        composeRule.onNodeWithText(actualError).assertIsDisplayed()
        composeRule.onNodeWithTag("hinglish_locale_note").assertIsDisplayed()
        composeRule.onNodeWithText("Listening (Hinglish)...")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Dismiss error")
            .performScrollTo()
            .performClick()
        assertTrue("Expected onClearVoiceError to be called", dismissed)

        composeRule.onNodeWithTag("voice_mic_primary_button")
            .performScrollTo()
            .performClick()
        assertTrue("Expected onStopListening to be called while listening", stopped)
    }
}
