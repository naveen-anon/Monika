package com.monika.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.monika.assistant.ai.MonikaApiClient
import com.monika.assistant.ui.MonikaHomeScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private val api = MonikaApiClient()

    private var listening by mutableStateOf(false)
    private var showChat by mutableStateOf(false)
    private var statusLine by mutableStateOf("Say Hey Moni or Monika, or tap the mic")
    private val messages = mutableStateListOf<ChatMessage>()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListeningForSpeech() else {
            Toast.makeText(this, "Mic permission is needed to talk to Monika", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this, this)

        setContent {
            MonikaHomeScreen(
                userName = "there",
                listening = listening,
                statusLine = statusLine,
                messages = messages,
                showChat = showChat,
                onTalk = { ensureMicAndListen() },
                onChat = { showChat = true },
                onBackFromChat = { showChat = false },
                onSendText = { text -> sendUserMessage(text) },
                onTools = { },
                onProfile = { }
            )
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts?.language = Locale.getDefault()
        }
    }

    private fun ensureMicAndListen() {
        val ok = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (ok) startListeningForSpeech() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startListeningForSpeech() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition isn't available on this device", Toast.LENGTH_SHORT).show()
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    listening = true
                    statusLine = "Listening… say something"
                }

                override fun onResults(results: Bundle) {
                    listening = false
                    val text = results
                        .getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!text.isNullOrBlank()) {
                        sendUserMessage(text)
                    } else {
                        statusLine = "Didn't catch that. Tap the mic to try again"
                    }
                }

                override fun onError(error: Int) {
                    listening = false
                    statusLine = "Didn't catch that. Tap the mic to try again"
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onEndOfSpeech() { listening = false }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say something to Monika")
        }
        speechRecognizer?.startListening(intent)
    }

    private fun sendUserMessage(text: String) {
        messages.add(ChatMessage(fromUser = true, text = text))
        statusLine = "Thinking…"
        lifecycleScope.launch {
            val reply = withContext(Dispatchers.IO) { api.chat(text) }
            messages.add(ChatMessage(fromUser = false, text = reply))
            statusLine = "Say Hey Moni or Monika, or tap the mic"
            speak(reply)
        }
    }

    private fun speak(text: String) {
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "monika-reply")
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
