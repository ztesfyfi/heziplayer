package app.hezi.player.ui.player

import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.hezi.player.ui.theme.TextMain
import app.hezi.player.ui.theme.TextMuted

@Composable
internal fun WebViewPlayerScreen(
    title: String,
    pageUrl: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val uri = Uri.parse(pageUrl)
    var pageError by remember(pageUrl) { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val validPage = (uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) &&
        !uri.host.isNullOrBlank() && uri.userInfo.isNullOrBlank()
    val isInsecureHttpPage = uri.scheme.equals("http", true)

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Button(onClick = onBack) { Text("返回") }
            Text(title, color = TextMain, fontSize = 15.sp)
        }
        if (!validPage) {
            Text("网页播放器地址无效：只允许有效的 HTTP(S) 页面。", color = TextMuted)
        } else {
            if (isInsecureHttpPage) {
                Text("当前网页使用 HTTP，连接未加密；请仅打开可信的局域网播放器页面。", color = TextMuted, fontSize = 11.sp)
            }
            pageError?.let { Text(it, color = TextMuted, fontSize = 12.sp) }
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { viewContext ->
                    WebView(viewContext).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.allowFileAccessFromFileURLs = false
                        settings.allowUniversalAccessFromFileURLs = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.setSupportMultipleWindows(false)
                        settings.mediaPlaybackRequiresUserGesture = true
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            settings.safeBrowsingEnabled = true
                        }
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url ?: return true
                                if (target.scheme.equals("https", true)) return false
                                // For HTTP, keep navigation on the explicitly configured host.
                                // HTTPS links may still be opened by the player page.
                                return !target.scheme.equals("http", true) ||
                                    !target.host.equals(uri.host, ignoreCase = true)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: android.webkit.WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    pageError = error?.description?.toString() ?: "网页播放器加载失败"
                                }
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: android.webkit.SslErrorHandler?,
                                error: android.net.http.SslError?
                            ) {
                                handler?.cancel()
                                pageError = "网页证书校验失败，已阻止加载。"
                            }
                        }
                        loadUrl(pageUrl)
                        webView = this
                    }
                },
                update = { view ->
                    if (view.url != pageUrl) view.loadUrl(pageUrl)
                }
            )
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
        }
    }
}
