package com.example.aurex.engine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

class WakeWordEngine(
    private val context: Context,
    private val onWake: () -> Unit,
    private val onStatusUpdate: (String) -> Unit
) {
    private var speechRecognizer: SpeechRecognizer? = null
    private var recognizerIntent: Intent? = null
    private var isListening = false
    private var isStoppedManually = false

    init {
        initializeRecognizer()
    }

    private fun initializeRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        onStatusUpdate("Ready & Listening for 'Hello Aurex'...")
                    }

                    override fun onBeginningOfSpeech() {
                        onStatusUpdate("Aurex hearing sound...")
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // Can be used for dynamic audio waveforms
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        onStatusUpdate("Processing sound...")
                    }

                    override fun onError(error: Int) {
                        val message = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                            SpeechRecognizer.ERROR_CLIENT -> "Client-side error"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissions missing"
                            SpeechRecognizer.ERROR_NETWORK -> "Network connection error"
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                            SpeechRecognizer.ERROR_NO_MATCH -> "No phrase match"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech service busy"
                            SpeechRecognizer.ERROR_SERVER -> "Server error"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech input silent"
                            else -> "Unknown recognizer error ($error)"
                        }
                        Log.d("WakeWordEngine", "Recognizer error: $message")
                        
                        // Restart listening automatically if not manually stopped
                        if (!isStoppedManually && isListening) {
                            restartListening()
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            for (match in matches) {
                                Log.d("WakeWordEngine", "Heard phrase: $match")
                                if (match.contains("hello aurex", ignoreCase = true) || 
                                    match.contains("aurex", ignoreCase = true) ||
                                    match.contains("arex", ignoreCase = true) ||
                                    match.contains("hello rex", ignoreCase = true)) {
                                    Log.d("WakeWordEngine", "Wake-word 'Hello Aurex' detected!")
                                    onWake()
                                    break
                                }
                            }
                        }
                        // Continuous listening: Restart unless stopped
                        if (!isStoppedManually && isListening) {
                            restartListening()
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            for (match in matches) {
                                if (match.contains("hello aurex", ignoreCase = true) || 
                                    match.contains("aurex", ignoreCase = true) ||
                                    match.contains("arex", ignoreCase = true)) {
                                    Log.d("WakeWordEngine", "Wake-word 'Hello Aurex' detected in partials!")
                                    onWake()
                                    break
                                }
                            }
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
        } else {
            Log.e("WakeWordEngine", "Speech Recognition is not available on this device.")
            onStatusUpdate("Speech recognition not available on device.")
        }
    }

    fun start() {
        if (speechRecognizer == null) {
            initializeRecognizer()
        }
        isListening = true
        isStoppedManually = false
        try {
            speechRecognizer?.startListening(recognizerIntent)
        } catch (e: Exception) {
            Log.e("WakeWordEngine", "Error starting listening: ", e)
        }
    }

    fun stop() {
        isListening = false
        isStoppedManually = true
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            Log.e("WakeWordEngine", "Error stopping: ", e)
        }
    }

    private fun restartListening() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.startListening(recognizerIntent)
        } catch (e: Exception) {
            Log.e("WakeWordEngine", "Error restarting: ", e)
        }
    }

    fun destroy() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (e: Exception) {
            Log.e("WakeWordEngine", "Error destroying: ", e)
        }
    }
}
