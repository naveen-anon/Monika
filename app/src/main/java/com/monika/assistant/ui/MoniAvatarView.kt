package com.monika.assistant.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader

private const val AVATAR_URL = "https://appassets.androidplatform.net/assets/avatar/index.html"
private const val MODEL_FILE = "moni.vrm"

/**
 * Monika's avatar. Uses the 3D VRM model when assets/avatar/moni.vrm exists.
 * Otherwise it shows the 2D PNG avatar, so the home screen never goes blank.
 */
@Composable
fun MoniAvatarView(
    talking: Boolean,
    mood: MonikaMood = MonikaMood.IDLE,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasModel = remember(context) {
        runCatching { context.assets.list("avatar")?.contains(MODEL_FILE) == true }
            .getOrDefault(false)
    }
    if (hasModel) {
        MoniWebAvatar(talking = talking, modifier = modifier)
    } else {
        MonikaAvatar(mood = mood, modifier = modifier)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MoniWebAvatar(talking: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Color.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)
                }
                loadUrl(AVATAR_URL)
            }
        },
        update = { view ->
            view.evaluateJavascript(
                "window.monika && window.monika.setTalking($talking)",
                null
            )
        }
    )
}
