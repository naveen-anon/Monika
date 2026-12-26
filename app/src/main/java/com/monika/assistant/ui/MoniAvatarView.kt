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

/**
 * Monika's 3D avatar: a VRM model rendered in a WebView, with idle motion,
 * blinking, and a mouth that moves while [talking] is true.
 * The model file goes in app/src/main/assets/avatar/moni.vrm.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MoniAvatarView(talking: Boolean, modifier: Modifier = Modifier) {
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
