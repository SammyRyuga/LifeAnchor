package com.lifeanchor.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale
import java.util.UUID

enum class VoiceInputPhase { PREPARING, LISTENING, PROCESSING }

internal fun needsTranscriptReview(confidence: Float?): Boolean =
    confidence == null || !confidence.isFinite() || confidence !in .45f..1f

class VoiceController(private val activity: MainActivity) {
    private var permissionAction: (() -> Unit)? = null
    private var permissionDenied: (() -> Unit)? = null
    private var permissionCancelled: (() -> Unit)? = null
    private var systemPermissionPending = false
    private var recognizer: SpeechRecognizer? = null
    private var modelDownloader: SpeechRecognizer? = null
    private var micLevel: ((Float?) -> Unit)? = null
    private var micPhase: ((VoiceInputPhase?) -> Unit)? = null
    private var listenCancelled: (() -> Unit)? = null
    private var finishSpeech: (() -> Unit)? = null
    private var modelSupport: Pair<Long, List<String>>? = null
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingResult: ((File?) -> Unit)? = null
    private var player: MediaPlayer? = null
    private var spokenReply: Pair<String, (String) -> Unit>? = null
    private var playbackState: ((Boolean) -> Unit)? = null
    private var ttsReady = false
    private val tts = TextToSpeech(activity) { ttsReady = it == TextToSpeech.SUCCESS }

    val recording: Boolean get() = recorder != null
    val listening: Boolean get() = recognizer != null
    val captureBusy: Boolean get() = permissionAction != null || systemPermissionPending || listening || recording
    val canRecognize: Boolean get() =
        Build.VERSION.SDK_INT >= 31 &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(activity) }.getOrDefault(false)
    val canRequestLanguageDetection: Boolean get() = Build.VERSION.SDK_INT >= 34 && canRecognize

    fun downloadOfflineModel(language: Language, status: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < 34 || !canRecognize) return
        modelDownloader?.destroy()
        modelDownloader = null
        try {
            val engine = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity)
            modelDownloader = engine
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            fun finish(message: String) {
                if (modelDownloader !== engine) return
                modelDownloader = null
                engine.destroy()
                status(message)
            }
            status("Asking Android for the offline model…")
            engine.triggerModelDownload(intent, activity.mainExecutor, object : ModelDownloadListener {
                override fun onProgress(percent: Int) {
                    if (modelDownloader === engine) status("Downloading · $percent%")
                }
                override fun onSuccess() = finish("The offline model is ready.")
                override fun onScheduled() = finish("Android will download this model when it can.")
                override fun onError(error: Int) = finish("Android couldn’t download this model. Choose another language or type instead.")
            })
        } catch (_: RuntimeException) {
            modelDownloader?.destroy()
            modelDownloader = null
            status("Android couldn’t open the offline model download.")
        }
    }

    private fun microphone(
        language: Language, explanation: String, allowed: () -> Unit, denied: () -> Unit,
        skipped: () -> Unit = {},
    ) {
        stopPlayback()
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            allowed()
        } else {
            permissionAction = allowed
            permissionDenied = denied
            permissionCancelled = skipped
            val hindi = language == Language.HINDI
            activity.confirmAction(
                title = if (hindi) "माइक्रोफ़ोन का उपयोग करें?" else "Use the microphone?",
                message = explanation,
                accept = if (hindi) "आगे बढ़ें" else "Continue",
                cancel = if (hindi) "अभी नहीं" else "Not now",
                onCancel = { if (permissionAction === allowed) cancelPendingPermission() },
            ) {
                if (permissionAction !== allowed) return@confirmAction
                systemPermissionPending = true
                activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PERMISSION)
            }
        }
    }

    fun permissionResult(granted: Boolean) {
        systemPermissionPending = false
        val action = if (granted) permissionAction else permissionDenied
        clearPermissionCallbacks()
        action?.invoke()
    }

    fun cancelPendingPermission() {
        val cancelled = permissionCancelled
        clearPermissionCallbacks()
        cancelled?.invoke()
    }

    private fun clearPermissionCallbacks() {
        permissionAction = null
        permissionDenied = null
        permissionCancelled = null
    }

    fun listen(
        preferred: Language, mode: SpeechMode, status: (String) -> Unit,
        onLevel: ((Float?) -> Unit)? = null, onPhase: ((VoiceInputPhase?) -> Unit)? = null,
        onUncertain: ((String, Language) -> Unit)? = null,
        onNoSpeech: (() -> Unit)? = null,
        commandMode: Boolean = false,
        onPartial: ((String) -> Unit)? = null,
        needsReview: ((List<String>, FloatArray?) -> Boolean)? = null,
        result: (String, Language) -> Unit,
    ) {
        val fallback = if (commandMode) "You can use the routine buttons." else "You can type instead."
        if (captureBusy) {
            status("Finish the current microphone action first.")
            return
        }
        val notHeard = if (commandMode) "I didn’t hear a command. Try again." else "I didn’t hear a question. Please try again."
        val reportNoSpeech = onNoSpeech ?: { status(notHeard) }
        if (Build.VERSION.SDK_INT < 31 || !canRecognize) {
            status("On-device speech isn’t available on this phone. $fallback")
            return
        }
        val language = mode.fixedLanguage ?: preferred
        var automatic = false
        var responseLanguage = language
        val explanation = if (language == Language.HINDI) {
            val alternative = if (commandMode) "आप दिनचर्या के बटन भी इस्तेमाल कर सकते हैं।" else "आप सवाल लिख भी सकते हैं।"
            "Android माइक्रोफ़ोन की अनुमति माँगेगा। आपकी आवाज़ इसी फ़ोन पर समझी जाएगी। $alternative"
        } else {
            "Android will ask for microphone access. LifeAnchor understands your words on this phone. $fallback"
        }
        onPhase?.invoke(VoiceInputPhase.PREPARING)
        status("Preparing microphone…")
        microphone(language, explanation, {
            try {
                val engine = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity)
                recognizer = engine
                micLevel = onLevel
                micPhase = onPhase
                listenCancelled = { status("Cancelled.") }
                engine.setRecognitionListener(object : RecognitionListener {
                    private var detectedTag: String? = null
                    private var phase = VoiceInputPhase.PREPARING
                    private var lastPartialAt = 0L

                    override fun onReadyForSpeech(params: Bundle?) {
                        if (recognizer !== engine || phase != VoiceInputPhase.PREPARING) return
                        phase = VoiceInputPhase.LISTENING
                        finishSpeech = {
                            onEndOfSpeech()
                            runCatching { engine.stopListening() }.onFailure {
                                finishListening()
                                status("Couldn’t finish listening. $fallback")
                            }
                        }
                        micLevel?.invoke(0f)
                        onPhase?.invoke(VoiceInputPhase.LISTENING)
                        status("Listening…")
                    }
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) {
                        if (recognizer === engine && phase == VoiceInputPhase.LISTENING) micLevel?.invoke(rmsdB)
                    }
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() {
                        if (recognizer !== engine || phase != VoiceInputPhase.LISTENING) return
                        phase = VoiceInputPhase.PROCESSING
                        finishSpeech = null
                        micLevel?.invoke(null)
                        onPhase?.invoke(VoiceInputPhase.PROCESSING)
                        status("Checking your words…")
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        if (recognizer !== engine || phase != VoiceInputPhase.LISTENING || onPartial == null) return
                        val at = android.os.SystemClock.elapsedRealtime()
                        if (at - lastPartialAt < 180L) return
                        val words = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!words.isNullOrBlank()) {
                            lastPartialAt = at
                            onPartial(words)
                        }
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    override fun onLanguageDetection(results: Bundle) {
                        if (Build.VERSION.SDK_INT < 34 || !automatic || recognizer !== engine) return
                        if (results.getInt(SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL) >=
                            SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL_CONFIDENT) {
                            detectedTag = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                        }
                    }
                    override fun onError(error: Int) {
                        if (recognizer !== engine) return
                        finishListening()
                        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            reportNoSpeech()
                            return
                        }
                        status(when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone access was denied. $fallback"
                            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                                if (automatic) {
                                    "Automatic listening needs English and Hindi offline speech models. Pick one language in Settings. $fallback"
                                } else "This language needs an offline speech model on your phone. $fallback"
                            else -> "On-device speech couldn’t finish. Try again. $fallback"
                        })
                    }
                    override fun onResults(results: Bundle?) {
                        if (recognizer !== engine) return
                        val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val words = candidates.firstOrNull().orEmpty()
                        val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        finishListening()
                        if (words.isBlank()) {
                            reportNoSpeech()
                        } else {
                            val detected = if (automatic) speechLanguage(detectedTag, words, responseLanguage) else responseLanguage
                            val review = needsReview?.invoke(candidates, scores) ?: needsTranscriptReview(scores?.firstOrNull())
                            if (onUncertain != null && review) onUncertain(words, detected)
                            else result(words, detected)
                        }
                    }
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, if (commandMode) 3 else 1)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, onPartial != null)
                var started = false
                fun start(installed: List<String>?) {
                    if (started || recognizer !== engine) return
                    started = true
                    val models = offlineSpeechModels(preferred, mode, installed)
                    responseLanguage = speechLanguage(models.primary, "", language)
                    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, models.primary)
                    if (Build.VERSION.SDK_INT >= 34 && models.automatic.isNotEmpty()) {
                        automatic = true
                        val languages = ArrayList(models.automatic)
                        intent.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                            .putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                            .putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, languages)
                            .putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, languages)
                    }
                    try {
                        engine.startListening(intent)
                    } catch (_: RuntimeException) {
                        finishListening()
                        status("On-device speech couldn’t open. $fallback")
                    }
                }
                val cachedSupport = modelSupport?.takeIf {
                    android.os.SystemClock.elapsedRealtime() - it.first < 60_000L
                }?.second
                if (cachedSupport != null) {
                    start(cachedSupport)
                } else if (Build.VERSION.SDK_INT >= 33) {
                    Handler(Looper.getMainLooper()).postDelayed({ start(null) }, 1200)
                    engine.checkRecognitionSupport(Intent(intent), activity.mainExecutor, object : RecognitionSupportCallback {
                        override fun onSupportResult(support: RecognitionSupport) {
                            if (recognizer !== engine) return
                            val installed = support.installedOnDeviceLanguages.toList()
                            if (installed.isNotEmpty()) modelSupport = android.os.SystemClock.elapsedRealtime() to installed
                            start(installed)
                        }
                        override fun onError(error: Int) = start(null)
                    })
                } else {
                    start(null)
                }
            } catch (_: RuntimeException) {
                if (recognizer != null) finishListening() else onPhase?.invoke(null)
                status("On-device speech couldn’t open. $fallback")
            }
        }, {
            onPhase?.invoke(null)
            status("Microphone access was denied. $fallback")
        }, {
            onPhase?.invoke(null)
            status("Cancelled.")
        })
    }

    fun cancelListening() {
        val cancelled = listenCancelled
        finishListening()
        cancelled?.invoke()
    }

    fun stopListening() { finishSpeech?.invoke() }

    private fun finishListening() {
        val engine = recognizer
        recognizer = null
        finishSpeech = null
        listenCancelled = null
        micLevel?.invoke(null)
        micLevel = null
        val phase = micPhase
        micPhase = null
        if (engine != null) {
            runCatching { engine.cancel() }
            runCatching { engine.destroy() }
        }
        phase?.invoke(null)
    }

    fun speak(text: String, language: Language, onState: ((Boolean) -> Unit)? = null, status: (String) -> Unit) {
        if (captureBusy) return
        stopPlayback()
        if (!ttsReady) {
            status("The local voice isn’t ready. The text is still available.")
            return
        }
        val failure = "Couldn’t read this aloud. You can read the text on screen."
        try {
            val locale = Locale.forLanguageTag(language.tag)
            val voice = tts.voices.orEmpty().filter {
                !it.isNetworkConnectionRequired && it.locale.language == locale.language && "notInstalled" !in it.features.orEmpty()
            }.maxWithOrNull(compareBy({ it.locale == locale }, { it.quality }))
            if (voice == null) {
                status("No offline ${if (language == Language.HINDI) "Hindi" else "English"} voice is installed. You can read the text on screen.")
                return
            }
            val id = UUID.randomUUID().toString()
            spokenReply = id to status
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                private fun finished(id: String?, error: Boolean) {
                    activity.runOnUiThread {
                        val reply = spokenReply
                        if (reply != null && id == reply.first) {
                            stopPlayback()
                            if (error) reply.second(failure)
                        }
                    }
                }
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = finished(utteranceId, false)
                @Deprecated("Required on older Android speech engines.")
                override fun onError(utteranceId: String?) = finished(utteranceId, true)
                override fun onError(utteranceId: String?, errorCode: Int) = finished(utteranceId, true)
            })
            check(tts.setVoice(voice) == TextToSpeech.SUCCESS)
            playbackState = onState
            check(tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS)
            playbackState?.invoke(true)
        } catch (_: RuntimeException) {
            stopPlayback()
            status(failure)
        }
    }

    fun play(file: File, status: (String) -> Unit) {
        if (captureBusy) {
            status("Finish the current microphone action before playing a recording.")
            return
        }
        stopPlayback()
        val media = MediaPlayer()
        player = media
        try {
            media.setDataSource(file.absolutePath)
            media.setOnPreparedListener { if (player === it) it.start() }
            media.setOnCompletionListener { if (player === it) stopPlayback() }
            media.setOnErrorListener { engine, _, _ ->
                if (player === engine) {
                    stopPlayback()
                    status("This recording couldn’t be played.")
                }
                true
            }
            media.prepareAsync()
        } catch (_: Exception) {
            stopPlayback()
            status("This recording couldn’t be played.")
        }
    }

    fun record(status: (String) -> Unit, result: (File?) -> Unit) {
        if (captureBusy) {
            status("Finish the current microphone action first.")
            result(null)
            return
        }
        status("Preparing microphone…")
        microphone(Language.ENGLISH, "Android will ask for microphone access. This recording will stay on this phone.", {
            var draft: File? = null
            var startingRecorder: MediaRecorder? = null
            try {
                val file = File.createTempFile("step-", ".m4a", activity.cacheDir).also { draft = it }
                @Suppress("DEPRECATION")
                val engine = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(activity) else MediaRecorder())
                    .also { startingRecorder = it }
                engine.setAudioSource(MediaRecorder.AudioSource.MIC)
                engine.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                engine.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                engine.setMaxDuration(20_000)
                engine.setOutputFile(file.absolutePath)
                engine.setOnInfoListener { source, code, _ ->
                    if (recorder === source && code == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) finishRecording()
                }
                engine.prepare()
                engine.start()
                recorder = engine
                recordingFile = file
                recordingResult = result
                status("Recording this step…")
            } catch (_: Exception) {
                startingRecorder?.release()
                draft?.delete()
                status("Couldn’t start the recording. Check the microphone permission.")
                result(null)
            }
        }, {
            status("Microphone access was denied.")
            result(null)
        }, {
            status("Cancelled.")
            result(null)
        })
    }

    fun finishRecording() {
        val engine = recorder ?: return
        val file = recordingFile
        val callback = recordingResult
        recorder = null
        recordingFile = null
        recordingResult = null
        val saved = runCatching { engine.stop() }.isSuccess && file != null && file.length() > 0
        engine.release()
        if (!saved) file?.delete()
        callback?.invoke(file?.takeIf { saved })
    }

    fun cancelRecording() {
        val engine = recorder ?: return
        val callback = recordingResult
        recorder = null
        recordingResult = null
        runCatching { engine.stop() }
        engine.release()
        recordingFile?.delete()
        recordingFile = null
        callback?.invoke(null)
    }

    fun stopPlayback() {
        spokenReply = null
        val previousState = playbackState
        playbackState = null
        runCatching { tts.stop() }
        val previous = player
        player = null
        previous?.release()
        previousState?.invoke(false)
    }

    fun close() {
        cancelPendingPermission()
        cancelListening()
        cancelRecording()
        stopPlayback()
        modelDownloader?.destroy()
        modelDownloader = null
        tts.shutdown()
    }

    companion object { const val PERMISSION = 41 }
}
