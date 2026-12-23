package com.example.data.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.LanguagePreference
import com.example.data.model.VoiceGender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceEngineState(
    val isListening: Boolean = false,
    val isListeningStarting: Boolean = false,
    val isProcessingSpeech: Boolean = false,
    val isSpeaking: Boolean = false,
    val isTtsReady: Boolean = false,
    val isRecognizerAvailable: Boolean = true,
    val hasMicPermission: Boolean = false,
    val isLikelyEmulator: Boolean = false,
    val recognitionServiceInfo: String? = null,
    val partialTranscript: String = "",
    val rmsDbLevel: Float = 0f,
    val activeVoiceDescription: String = "System voice",
    val availabilityNotice: String? = null,
    val lastErrorCode: Int? = null,
    val errorMessage: String? = null
)

class VoiceManager(private val context: Context) {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var pendingSpeak: Triple<String, LanguagePreference, VoiceGender>? = null

    private val _state = MutableStateFlow(buildEnvironmentState(appContext))
    val state: StateFlow<VoiceEngineState> = _state.asStateFlow()

    init {
        refreshEnvironmentStatus()
        initTts()
    }

    fun refreshEnvironmentStatus() {
        val hasPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val isAvailable = checkSpeechRecognitionAvailable(appContext)
        val serviceLabel = resolveRecognitionServiceLabel(appContext)
        val isEmulator = detectLikelyEmulator()

        val notice = buildAvailabilityNotice(
            isAvailable = isAvailable,
            isEmulator = isEmulator,
            serviceLabel = serviceLabel
        )

        Log.d(
            TAG,
            "Voice environment: available=$isAvailable, micPerm=$hasPerm, emulator=$isEmulator, service=$serviceLabel"
        )

        _state.value = _state.value.copy(
            isRecognizerAvailable = isAvailable,
            hasMicPermission = hasPerm,
            isLikelyEmulator = isEmulator,
            recognitionServiceInfo = serviceLabel,
            availabilityNotice = notice,
            // Never report unavailability as a false microphone error.
            errorMessage = if (!isAvailable && _state.value.lastErrorCode == null) null else _state.value.errorMessage
        )
    }

    fun clearAvailabilityNotice() {
        _state.value = _state.value.copy(availabilityNotice = null)
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    val ready = status == TextToSpeech.SUCCESS
                    _state.value = _state.value.copy(
                        isTtsReady = ready,
                        errorMessage = when {
                            ready && _state.value.errorMessage?.contains("Text-to-Speech") == true -> null
                            ready -> _state.value.errorMessage
                            else -> "Text-to-Speech engine unavailable on this device."
                        }
                    )
                    if (ready) {
                        attachTtsListener()
                        pendingSpeak?.let { (text, lang, gender) ->
                            pendingSpeak = null
                            speak(text, lang, gender)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS initialization failed", e)
            _state.value = _state.value.copy(
                isTtsReady = false,
                errorMessage = "Could not initialize device voice output: ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
    }

    private fun attachTtsListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    _state.value = _state.value.copy(isSpeaking = true)
                }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    _state.value = _state.value.copy(isSpeaking = false)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    _state.value = _state.value.copy(
                        isSpeaking = false,
                        errorMessage = "Voice playback failed."
                    )
                }
            }
        })
    }

    fun startListening(
        language: LanguagePreference,
        onFinalResult: (String) -> Unit
    ) {
        mainHandler.post {
            stopSpeakingInternal()

            val hasPerm = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val isAvailable = checkSpeechRecognitionAvailable(appContext)
            val serviceLabel = resolveRecognitionServiceLabel(appContext)
            val isEmulator = detectLikelyEmulator()

            if (!hasPerm) {
                Log.w(TAG, "startListening blocked: RECORD_AUDIO permission not granted")
                _state.value = _state.value.copy(
                    hasMicPermission = false,
                    isRecognizerAvailable = isAvailable,
                    isLikelyEmulator = isEmulator,
                    recognitionServiceInfo = serviceLabel,
                    isListening = false,
                    isListeningStarting = false,
                    isProcessingSpeech = false,
                    rmsDbLevel = 0f,
                    lastErrorCode = SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                    errorMessage = formatSpeechError(
                        errorCode = SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                        language = language,
                        isEmulator = isEmulator
                    )
                )
                return@post
            }

            if (!isAvailable) {
                Log.i(TAG, "SpeechRecognizer unavailable on this device/emulator (service=$serviceLabel)")
                _state.value = _state.value.copy(
                    hasMicPermission = true,
                    isRecognizerAvailable = false,
                    isLikelyEmulator = isEmulator,
                    recognitionServiceInfo = serviceLabel,
                    isListening = false,
                    isListeningStarting = false,
                    isProcessingSpeech = false,
                    rmsDbLevel = 0f,
                    lastErrorCode = null,
                    errorMessage = null,
                    availabilityNotice = buildAvailabilityNotice(
                        isAvailable = false,
                        isEmulator = isEmulator,
                        serviceLabel = serviceLabel
                    )
                )
                return@post
            }

            destroyRecognizerOnly()

            _state.value = _state.value.copy(
                hasMicPermission = true,
                isRecognizerAvailable = true,
                isLikelyEmulator = isEmulator,
                recognitionServiceInfo = serviceLabel,
                isListening = false,
                isListeningStarting = true,
                isProcessingSpeech = false,
                partialTranscript = "",
                rmsDbLevel = 0f,
                lastErrorCode = null,
                errorMessage = null,
                availabilityNotice = buildAvailabilityNotice(
                    isAvailable = true,
                    isEmulator = isEmulator,
                    serviceLabel = serviceLabel
                )
            )

            val recognizer = try {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            } catch (e: Exception) {
                Log.e(TAG, "createSpeechRecognizer failed", e)
                _state.value = _state.value.copy(
                    isListening = false,
                    isListeningStarting = false,
                    isProcessingSpeech = false,
                    errorMessage = "Could not create Android SpeechRecognizer: ${e.localizedMessage ?: e.javaClass.simpleName}"
                )
                return@post
            }

            var speechStarted = false
            var maxRmsSeen = Float.NEGATIVE_INFINITY
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    Log.d(TAG, "onReadyForSpeech (lang=${language.localeTag}, service=$serviceLabel)")
                    _state.value = _state.value.copy(
                        isListening = true,
                        isListeningStarting = false,
                        isProcessingSpeech = false,
                        partialTranscript = "",
                        lastErrorCode = null,
                        errorMessage = null
                    )
                }

                override fun onBeginningOfSpeech() {
                    speechStarted = true
                    Log.d(TAG, "onBeginningOfSpeech")
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (rmsdB > maxRmsSeen) maxRmsSeen = rmsdB
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _state.value = _state.value.copy(rmsDbLevel = normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    Log.d(TAG, "onEndOfSpeech (speechStarted=$speechStarted, maxRms=$maxRmsSeen)")
                    _state.value = _state.value.copy(
                        isListening = false,
                        isListeningStarting = false,
                        isProcessingSpeech = true,
                        rmsDbLevel = 0f
                    )
                }

                override fun onError(error: Int) {
                    val msg = formatSpeechError(
                        errorCode = error,
                        language = language,
                        isEmulator = isEmulator,
                        heardAudio = speechStarted || maxRmsSeen > 2.5f
                    )
                    Log.w(
                        TAG,
                        "onError: ${errorCodeName(error)} ($error) | emulator=$isEmulator | speechStarted=$speechStarted | maxRms=$maxRmsSeen | msg=$msg"
                    )
                    _state.value = _state.value.copy(
                        isListening = false,
                        isListeningStarting = false,
                        isProcessingSpeech = false,
                        rmsDbLevel = 0f,
                        lastErrorCode = error,
                        errorMessage = msg
                    )
                }

                override fun onResults(results: Bundle?) {
                    val candidates = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    val spoken = candidates.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
                    Log.d(TAG, "onResults: count=${candidates.size}, nonBlank=${spoken.isNotBlank()}")
                    _state.value = _state.value.copy(
                        isListening = false,
                        isListeningStarting = false,
                        isProcessingSpeech = false,
                        rmsDbLevel = 0f,
                        partialTranscript = spoken
                    )
                    if (spoken.isNotBlank()) {
                        onFinalResult(spoken)
                    } else {
                        _state.value = _state.value.copy(
                            lastErrorCode = SpeechRecognizer.ERROR_NO_MATCH,
                            errorMessage = formatSpeechError(
                                errorCode = SpeechRecognizer.ERROR_NO_MATCH,
                                language = language,
                                isEmulator = isEmulator,
                                heardAudio = speechStarted || maxRmsSeen > 2.5f
                            )
                        )
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { !it.isNullOrBlank() }
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        _state.value = _state.value.copy(partialTranscript = partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = buildRecognitionIntent(
                language = language,
                packageName = appContext.packageName
            )
            try {
                Log.d(TAG, "Calling recognizer.startListening (lang=${language.localeTag}, mode=${language.name})")
                recognizer.startListening(intent)
            } catch (e: SecurityException) {
                Log.e(TAG, "SecurityException starting SpeechRecognizer", e)
                _state.value = _state.value.copy(
                    isListening = false,
                    isListeningStarting = false,
                    isProcessingSpeech = false,
                    hasMicPermission = false,
                    lastErrorCode = SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                    errorMessage = "Microphone permission blocked by system (${e.localizedMessage ?: "SecurityException"}). Grant RECORD_AUDIO permission and try again."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                _state.value = _state.value.copy(
                    isListening = false,
                    isListeningStarting = false,
                    isProcessingSpeech = false,
                    errorMessage = "Unable to start microphone: ${e.localizedMessage ?: e.javaClass.simpleName}"
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "stopListening exception", e)
            }
            _state.value = _state.value.copy(
                isListening = false,
                isListeningStarting = false,
                isProcessingSpeech = false,
                rmsDbLevel = 0f
            )
        }
    }

    fun speak(
        text: String,
        language: LanguagePreference,
        voiceGender: VoiceGender
    ) {
        val cleanText = text
            .replace(Regex("[*_`#]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isBlank()) return

        mainHandler.post {
            val engine = tts
            if (engine == null || !_state.value.isTtsReady) {
                pendingSpeak = Triple(cleanText, language, voiceGender)
                return@post
            }

            val locale = Locale.forLanguageTag(language.localeTag)
            val langResult = engine.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale("en", "IN"))
            }

            val selectedVoice = pickVoiceForGender(engine, locale, voiceGender)
            if (selectedVoice != null) {
                engine.voice = selectedVoice
                // Gentle pitch tuning keeps voice natural without sounding cartoonish
                engine.setPitch(if (voiceGender == VoiceGender.MALE) 0.94f else 1.03f)
                _state.value = _state.value.copy(
                    activeVoiceDescription = "${voiceGender.displayName} (${selectedVoice.locale.displayLanguage})"
                )
            } else {
                engine.setPitch(voiceGender.fallbackPitch)
                _state.value = _state.value.copy(
                    activeVoiceDescription = "${voiceGender.displayName} (pitch-tuned device voice)"
                )
            }
            engine.setSpeechRate(0.98f)

            val utteranceId = UUID.randomUUID().toString()
            engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
    }

    private fun pickVoiceForGender(
        engine: TextToSpeech,
        targetLocale: Locale,
        gender: VoiceGender
    ): Voice? {
        val voices = try {
            engine.voices.orEmpty()
        } catch (_: Exception) {
            return null
        }
        val localeMatches = voices.filter {
            it.locale.language.equals(targetLocale.language, ignoreCase = true)
        }
        val pool = if (localeMatches.isNotEmpty()) {
            localeMatches.sortedByDescending {
                (if (it.locale.country.equals("IN", ignoreCase = true)) 2 else 0) +
                    (if (!it.isNetworkConnectionRequired) 1 else 0)
            }
        } else {
            voices.filter { it.locale.language.equals("en", ignoreCase = true) }
        }
        if (pool.isEmpty()) return null

        val genderTokens = when (gender) {
            VoiceGender.FEMALE -> listOf("female", "hia", "hie", "enf", "f00", "f01", "sfg", "ene", "end")
            VoiceGender.MALE -> listOf("male", "hib", "hid", "enm", "m00", "m01", "iom", "iob", "ena")
        }
        return pool.firstOrNull { voice ->
            val lowerName = voice.name.lowercase()
            genderTokens.any { token -> lowerName.contains(token) }
        } ?: pool.firstOrNull()
    }

    private fun stopSpeakingInternal() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _state.value = _state.value.copy(isSpeaking = false)
    }

    fun stopSpeaking() {
        mainHandler.post {
            stopSpeakingInternal()
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null, lastErrorCode = null)
    }

    private fun destroyRecognizerOnly() {
        speechRecognizer?.let { existing ->
            try {
                existing.cancel()
            } catch (_: Exception) {
            }
            try {
                existing.destroy()
            } catch (_: Exception) {
            }
        }
        speechRecognizer = null
    }

    fun release() {
        mainHandler.post {
            destroyRecognizerOnly()
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Exception) {
            }
            tts = null
        }
    }

    companion object {
        private const val TAG = "VoiceManager"

        fun errorCodeName(errorCode: Int): String = when (errorCode) {
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT"
            SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK"
            SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO"
            SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER"
            SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ERROR_SPEECH_TIMEOUT"
            SpeechRecognizer.ERROR_NO_MATCH -> "ERROR_NO_MATCH"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ERROR_INSUFFICIENT_PERMISSIONS"
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "ERROR_TOO_MANY_REQUESTS"
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "ERROR_SERVER_DISCONNECTED"
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "ERROR_LANGUAGE_NOT_SUPPORTED"
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "ERROR_LANGUAGE_UNAVAILABLE"
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> "ERROR_CANNOT_CHECK_SUPPORT"
            SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS -> "ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS"
            else -> "ERROR_UNKNOWN"
        }

        fun formatSpeechError(
            errorCode: Int,
            language: LanguagePreference,
            isEmulator: Boolean,
            heardAudio: Boolean = false
        ): String {
            val codeTag = "${errorCodeName(errorCode)} (code $errorCode)"
            return when (errorCode) {
                SpeechRecognizer.ERROR_NO_MATCH -> {
                    when {
                        isEmulator -> "$codeTag: Android SpeechRecognizer received no recognizable speech. In the Android Emulator or browser preview, microphone audio often isn't forwarded properly even when browser permissions are allowed. Test on a physical Android phone or use Text Chat."
                        !heardAudio -> "$codeTag: No clear audio reached SpeechRecognizer for ${language.displayName}. Speak right after tapping Speak and check that no other app is using the mic."
                        else -> "$codeTag: Android SpeechRecognizer heard audio but couldn't match it in ${language.displayName}. Try speaking closer to the mic or switching language."
                    }
                }
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (isEmulator) {
                        "$codeTag: Timed out waiting for speech input. The Android Emulator / browser preview often does not forward live mic audio. Test on a physical phone or use Text Chat."
                    } else {
                        "$codeTag: No speech detected before timeout. Tap Speak and talk naturally."
                    }
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "$codeTag: Android RECORD_AUDIO permission is required for voice input. Allow Microphone in App Settings."
                SpeechRecognizer.ERROR_AUDIO ->
                    if (isEmulator) {
                        "$codeTag: Emulator virtual microphone failed to record audio. Test voice input on a physical Android phone or use Text Chat."
                    } else {
                        "$codeTag: Audio recording error. Check that your microphone isn't muted or held by another app."
                    }
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "$codeTag: Network issue during speech recognition. Check your connection or download offline ${language.displayName} speech packs."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                    "$codeTag: SpeechRecognizer is busy. Wait a moment and tap Speak again."
                SpeechRecognizer.ERROR_SERVER ->
                    "$codeTag: Speech recognition server error. Try again or use Text Chat."
                SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                    "$codeTag: Speech recognition service disconnected. Try tapping Speak again."
                SpeechRecognizer.ERROR_CLIENT ->
                    "$codeTag: Android SpeechRecognizer client error. Tap Speak to restart listening."
                SpeechRecognizer.ERROR_TOO_MANY_REQUESTS ->
                    "$codeTag: Too many voice recognition requests. Pause a few seconds before trying again."
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
                    "$codeTag: ${language.displayName} (${language.localeTag}) is not supported by your current SpeechRecognizer service. Switch language or install Google Speech Services."
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    "$codeTag: ${language.displayName} (${language.localeTag}) language pack is currently unavailable. Connect to the internet or download it in Google Speech settings."
                SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT ->
                    "$codeTag: Speech service could not check support for ${language.displayName}."
                SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS ->
                    "$codeTag: Speech model download listener unavailable on this device."
                else -> "$codeTag: Speech recognition stopped unexpectedly. Try again or use Text Chat."
            }
        }

        fun detectLikelyEmulator(): Boolean {
            val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
            val model = Build.MODEL.orEmpty().lowercase()
            val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
            val brand = Build.BRAND.orEmpty().lowercase()
            val device = Build.DEVICE.orEmpty().lowercase()
            val product = Build.PRODUCT.orEmpty().lowercase()
            val hardware = Build.HARDWARE.orEmpty().lowercase()

            return fingerprint.startsWith("generic") ||
                fingerprint.startsWith("unknown") ||
                fingerprint.contains("emulator") ||
                model.contains("google_sdk") ||
                model.contains("emulator") ||
                model.contains("android sdk built for") ||
                manufacturer.contains("genymotion") ||
                (brand.startsWith("generic") && device.startsWith("generic")) ||
                product.contains("sdk_gphone") ||
                product.contains("emulator") ||
                product.contains("simulator") ||
                hardware.contains("goldfish") ||
                hardware.contains("ranchu")
        }

        fun resolveRecognitionServiceLabel(context: Context): String? {
            return try {
                val intent = Intent(RecognitionService.SERVICE_INTERFACE)
                @Suppress("DEPRECATION")
                val services = context.packageManager.queryIntentServices(intent, 0)
                val first = services.firstOrNull()?.serviceInfo ?: return null
                "${first.packageName}/${first.name.substringAfterLast('.')}"
            } catch (e: Exception) {
                Log.w(TAG, "Unable to query RecognitionService", e)
                null
            }
        }

        fun checkSpeechRecognitionAvailable(context: Context): Boolean {
            return try {
                SpeechRecognizer.isRecognitionAvailable(context)
            } catch (e: Exception) {
                Log.w(TAG, "isRecognitionAvailable threw", e)
                false
            }
        }

        fun buildAvailabilityNotice(
            isAvailable: Boolean,
            isEmulator: Boolean,
            serviceLabel: String?
        ): String? = when {
            !isAvailable && isEmulator ->
                "Android SpeechRecognizer is unavailable on this emulator image. Browser mic permissions alone don't enable Android voice services — use Text Chat here, or install/test on a physical Android phone with Google Speech Services."
            !isAvailable ->
                "Android SpeechRecognizer is unavailable on this device. Install or enable Speech Recognition & Synthesis from Google to use voice input, or continue with Text Chat."
            isEmulator ->
                "Running on an Android Emulator${if (serviceLabel != null) " ($serviceLabel)" else ""}. Live microphone audio may not pass cleanly through the browser preview; for reliable Hindi/English/Hinglish recognition, test on a physical Android phone."
            else -> null
        }

        fun buildEnvironmentState(context: Context): VoiceEngineState {
            val isAvailable = checkSpeechRecognitionAvailable(context)
            val isEmulator = detectLikelyEmulator()
            val serviceLabel = resolveRecognitionServiceLabel(context)
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            return VoiceEngineState(
                isRecognizerAvailable = isAvailable,
                hasMicPermission = hasPerm,
                isLikelyEmulator = isEmulator,
                recognitionServiceInfo = serviceLabel,
                availabilityNotice = buildAvailabilityNotice(isAvailable, isEmulator, serviceLabel)
            )
        }

        fun buildRecognitionIntent(
            language: LanguagePreference,
            packageName: String
        ): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)

            if (language == LanguagePreference.HINGLISH && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    arrayListOf("en-IN", "hi-IN")
                )
            }
        }
    }
}
