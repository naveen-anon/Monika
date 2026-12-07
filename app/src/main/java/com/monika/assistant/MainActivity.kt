package com.monika.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.monika.assistant.ui.MonikaHomeScreen

class MainActivity : ComponentActivity() {

    private var listening by mutableStateOf(false)

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListenUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MonikaHomeScreen(
                userName = "there",
                listening = listening,
                statusLine = if (listening) {
                    "Listening… say something"
                } else {
                    "Say Hey Moni or Monika, or tap the mic"
                },
                onTalk = { ensureMicAndListen() },
                onChat = { },
                onTools = { },
                onProfile = { }
            )
        }
    }

    private fun ensureMicAndListen() {
        val ok = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (ok) startListenUi() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startListenUi() {
        listening = true
        window.decorView.postDelayed({ listening = false }, 4000L)
    }
}
