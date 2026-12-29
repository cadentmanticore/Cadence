package com.cadentelite.cadence.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cadentelite.cadence.ui.LocalApp
import kotlinx.coroutines.launch

fun clearWebCookies() {
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
    WebStorage.getInstance().deleteAllData()
}

/**
 * Google's own sign in page. Cadence never sees the password; it only keeps the resulting
 * YouTube Music session, encrypted on this phone.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen() {
    val app = LocalApp.current
    var web by remember { mutableStateOf<WebView?>(null) }
    var done by remember { mutableStateOf(false) }
    BackHandler { if (web?.canGoBack() == true) web?.goBack() else app.back() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
        TopBar("Sign in")
        Text(
            "You're signing in on Google's page.", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    CookieManager.getInstance().setAcceptCookie(true)
                    webViewClient = object : WebViewClient() {
                        // Stay on secure pages only.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            request.url.scheme != "https"

                        override fun onPageFinished(view: WebView, url: String) {
                            if (done || !url.startsWith("https://music.youtube.com")) return
                            val cookie = CookieManager.getInstance().getCookie("https://music.youtube.com") ?: return
                            if ("SAPISID=" !in cookie) return
                            done = true
                            app.graph.tube.visitorData = null
                            app.graph.session.save(cookie)
                            app.graph.scope.launch {
                                runCatching { app.graph.music.account() }.getOrNull()?.let { app.graph.session.setAccount(it) }
                                app.toast("Signed in")
                            }
                            app.back()
                        }
                    }
                    loadUrl("https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F")
                    web = this
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
