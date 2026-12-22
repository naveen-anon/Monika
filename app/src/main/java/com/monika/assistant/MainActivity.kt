package com.monika.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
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
import com.monika.assistant.ai.ChatHistoryItem
import com.monika.assistant.ai.MonikaApiClient
import com.monika.assistant.ui.MonikaHomeScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private val api = MonikaApiClient()

    private var listening by mutableStateOf(false)
    private var showChat by mutableStateOf(false)
    private var statusLine by mutableStateOf("Tap the mic or say Hey Moni")
    private var voiceEnabled by mutableStateOf(true)
    private val messages = mutableStateListOf<ChatMessage>()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaPlayer: MediaPlayer? = null

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListeningForSpeech()
        } else {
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
                voiceEnabled = voiceEnabled,
                onTalk = { ensureMicAndListen() },
                onChat = { showChat = true },
                onBackFromChat = { showChat = false },
                onSendText = { text -> sendUserMessage(text, openChat = false) },
                onToolPrompt = { prompt -> sendUserMessage(prompt, openChat = true) },
                onVoiceEnabledChange = { enabled ->
                    voiceEnabled = enabled
                    if (!enabled) stopVoicePlayback()
                },
                onTestVoice = {
                    speak("Hi! I'm Monika. Your ElevenLabs voice is ready to talk with you.")
                },
                onClearChat = {
                    messages.clear()
                    statusLine = "Conversation cleared — ready when you are"
                },
                onTools = { /* handled by bottom nav in HomeContent */ },
                onProfile = { /* handled by bottom nav in HomeContent */ }
            )
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            val preferred = when (Locale.getDefault().language) {
                "hi" -> Locale("hi", "IN")
                else -> Locale.US
            }
            tts?.language = preferred
            tts?.setSpeechRate(0.96f)
            tts?.setPitch(1.08f)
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
            statusLine = "Speech recognition is unavailable; use chat instead"
            return
        }

        stopVoicePlayback()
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
                    val command = stripWakeWord(text)
                    if (!command.isNullOrBlank()) {
                        sendUserMessage(command, openChat = true)
                    } else {
                        statusLine = "Didn't catch that. Tap the mic to try again"
                    }
                }

                override fun onError(error: Int) {
                    listening = false
                    statusLine = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that. Tap the mic to try again"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required"
                        else -> "Voice input failed. Tap the mic or use chat"
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!text.isNullOrBlank()) statusLine = "Listening… “$text”"
                }

                override fun onBeginningOfSpeech() {
                    listening = true
                    statusLine = "Listening…"
                }

                override fun onEndOfSpeech() {
                    listening = false
                    statusLine = "Processing what you said…"
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say something to Monika")
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
        }
        speechRecognizer?.startListening(intent)
    }

    private fun stripWakeWord(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val wakeWord = Regex(
            "^(?:hey\\s+|ok\\s+|okay\\s+)?(?:moni|monika)\\b[\\s,!.:-]*",
            RegexOption.IGNORE_CASE
        )
        val stripped = wakeWord.replace(text, "").trim()
        return stripped.ifEmpty { "Hello Monika" }
    }

    private fun sendUserMessage(rawText: String, openChat: Boolean) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        if (openChat) showChat = true

        val history = messages.map {
            ChatHistoryItem(
                role = if (it.fromUser) "user" else "assistant",
                text = it.text
            )
        }
        messages.add(ChatMessage(fromUser = true, text = text))
        statusLine = "Thinking…"

        lifecycleScope.launch {
            val reply = runCatching {
                withContext(Dispatchers.IO) { api.groqChat(text, history) }
            }.getOrElse { error ->
                val errorMsg = error.message ?: "Unknown error"
                Log.e("MonikaChat", "AI chat failed: $errorMsg")
                "I couldn't reach the AI service right now. ($errorMsg)"
            }
            messages.add(ChatMessage(fromUser = false, text = reply))
            statusLine = "Ready — tap the mic or send a message"
            speak(reply)
        }
    }

    private fun speak(text: String) {
        if (!voiceEnabled || text.isBlank()) return
        lifecycleScope.launch {
            val audio = runCatching {
                withContext(Dispatchers.IO) { api.synthesize(text) }
            }.getOrNull()
            if (audio != null && audio.isNotEmpty()) {
                playElevenLabsAudio(audio, text)
            } else {
                speakWithAndroidTts(text)
            }
        }
    }

    private fun playElevenLabsAudio(audio: ByteArray, fallbackText: String) {
        stopVoicePlayback()
        val file = File(cacheDir, "monika_reply_${System.currentTimeMillis()}.mp3")
        runCatching { file.writeBytes(audio) }.onFailure {
            speakWithAndroidTts(fallbackText)
            return
        }

        mediaPlayer = MediaPlayer().apply {
            setOnPreparedListener { player ->
                player.start()
            }
            setOnCompletionListener {
                it.release()
                if (mediaPlayer === it) mediaPlayer = null
                file.delete()
            }
            setOnErrorListener { player, _, _ ->
                player.release()
                if (mediaPlayer === player) mediaPlayer = null
                file.delete()
                speakWithAndroidTts(fallbackText)
                true
            }
            runCatching {
                setDataSource(file.absolutePath)
                prepareAsync()
            }.onFailure {
                release()
                if (mediaPlayer === this) mediaPlayer = null
                file.delete()
            }
        }
    }

    private fun speakWithAndroidTts(text: String) {
        if (!voiceEnabled || !ttsReady || text.isBlank()) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "monika-reply")
    }

    private fun stopVoicePlayback() {
        mediaPlayer?.runCatching { stop() }
        mediaPlayer?.release()
        mediaPlayer = null
        if (ttsReady) tts?.stop()
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        stopVoicePlayback()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}
