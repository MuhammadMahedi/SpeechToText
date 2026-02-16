package com.example.speechtotext

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var speechIntent: Intent

    private lateinit var btnStart: AppCompatButton
    private lateinit var btnStop: AppCompatButton
    private lateinit var tvResult: TextView
    private var isListening = false
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        private const val AUDIO_PERMISSION_CODE = 1001
        private const val TAG = "SpeechRecognizer"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        enableEdgeToEdge()

        btnStart = findViewById(R.id.btnStart)
        btnStop = findViewById(R.id.btnStop)
        tvResult = findViewById(R.id.tvResult)

        checkAudioPermission()
        setupSpeechRecognizer()

        btnStart.setOnClickListener {
            isListening = true
            tvResult.text = ""
            startListening()
        }

        btnStop.setOnClickListener {
            isListening = false
            stopListening()
        }
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)

        speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Add this to help with continuous recognition
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }

        speechRecognizer.setRecognitionListener(object : RecognitionListener {

            override fun onReadyForSpeech(params: Bundle?) {
                Log.d(TAG, "Ready for speech")
                if (tvResult.text.isEmpty()) {
                    tvResult.text = "শোনা হচ্ছে...\n"
                }
            }

            override fun onBeginningOfSpeech() {
                Log.d(TAG, "Beginning of speech")
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                Log.d(TAG, "End of speech")
            }

            override fun onError(error: Int) {
                val errorMessage = getErrorText(error)
                Log.e(TAG, "Error: $errorMessage ($error)")

                // Only restart on specific errors
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        // These are normal when there's silence - restart
                        if (isListening) {
                            restartListeningWithDelay(100)
                        }
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        // Recognizer is busy - wait a bit longer
                        if (isListening) {
                            restartListeningWithDelay(500)
                        }
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        tvResult.append("\n\nমাইক্রোফোন অনুমতি প্রয়োজন")
                        isListening = false
                    }
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        // Network issues - retry with delay
                        if (isListening) {
                            restartListeningWithDelay(1000)
                        }
                    }
                    else -> {
                        // For other errors, try to restart
                        if (isListening) {
                            restartListeningWithDelay(300)
                        }
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)

                if (!matches.isNullOrEmpty()) {
                    val recognizedText = matches[0]
                    Log.d(TAG, "Recognized: $recognizedText")
                    tvResult.append("$recognizedText।\n")
                }

                // Restart listening for continuous speech
                if (isListening) {
                    restartListeningWithDelay(100)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    val currentText = tvResult.text.toString()
                    val lastPermanentText = currentText.substringBeforeLast("\n", "")
                    tvResult.text = "$lastPermanentText\n${matches[0]}"
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            try {
                speechRecognizer.startListening(speechIntent)
                Log.d(TAG, "Started listening")
            } catch (e: Exception) {
                Log.e(TAG, "Error starting listener", e)
                tvResult.text = "শুরু করতে সমস্যা হয়েছে"
            }
        } else {
            tvResult.text = "এই ডিভাইসে স্পিচ রেকগনিশন সাপোর্ট নেই"
        }
    }

    private fun stopListening() {
        handler.removeCallbacksAndMessages(null) // Cancel any pending restarts
        speechRecognizer.stopListening()
        tvResult.append("\n\nবন্ধ করা হয়েছে")
        Log.d(TAG, "Stopped listening")
    }

    private fun restartListeningWithDelay(delayMillis: Long = 300) {
        handler.postDelayed({
            if (isListening) {
                try {
                    speechRecognizer.startListening(speechIntent)
                    Log.d(TAG, "Restarted listening after ${delayMillis}ms")
                } catch (e: Exception) {
                    Log.e(TAG, "Error restarting listener", e)
                }
            }
        }, delayMillis)
    }

    private fun getErrorText(errorCode: Int): String {
        return when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
            SpeechRecognizer.ERROR_CLIENT -> "Client side error"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
            SpeechRecognizer.ERROR_NETWORK -> "Network error"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
            SpeechRecognizer.ERROR_NO_MATCH -> "No match"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "RecognitionService busy"
            SpeechRecognizer.ERROR_SERVER -> "Server error"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input"
            else -> "Unknown error"
        }
    }

    private fun checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                AUDIO_PERMISSION_CODE
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        speechRecognizer.destroy()
    }
}