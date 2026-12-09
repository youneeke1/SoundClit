package com.scd.android

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean

object SoundCloudWebAuth {
    const val LOGIN_URL = "https://soundcloud.com/signin"
    private val ownHosts = listOf("soundcloud.com", "sndcdn.com", "snd.sc", "soundcloud.app.goo.gl")
    private val sites = listOf("https://soundcloud.com", "https://secure.soundcloud.com", "https://api-auth.soundcloud.com")

    fun token(): String? = runCatching {
        sites.firstNotNullOfOrNull { site ->
            CookieManager.getInstance().getCookie(site)
                ?.split(';')
                ?.map { it.trim() }
                ?.firstOrNull { it.startsWith("oauth_token=") }
                ?.substringAfter('=')
                ?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    /** Свой ли это адрес: такие ссылки остаются в окне входа. */
    fun isOwn(url: String?): Boolean {
        val host = url?.let { runCatching { Uri.parse(it).host }.getOrNull() }.orEmpty().lowercase()
        return ownHosts.any { host == it || host.endsWith(".$it") }
    }

    fun forget() {
        runCatching {
            val cm = CookieManager.getInstance()
            sites.forEach { site ->
                cm.getCookie(site)?.split(';')?.map { it.substringBefore('=').trim() }?.filter { it.isNotEmpty() }?.forEach { name ->
                    cm.setCookie(site, "$name=; Max-Age=0; Path=/")
                    cm.setCookie(site, "$name=; Max-Age=0; Path=/; Domain=.soundcloud.com")
                }
            }
            cm.flush()
        }
    }
}

/**
 * Окно входа в SoundCloud.
 *
 * Окно само переживает сбои страницы: если WebView умер или страница не открылась,
 * показывается кнопка «Повторить», а не пустой чёрный экран.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SoundCloudLoginDialog(onDismiss: () -> Unit, onToken: (String) -> Unit) {
    val latest by rememberUpdatedState(onToken)
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var reloads by remember { mutableIntStateOf(0) }
    val done = remember { AtomicBoolean(false) }

    fun take() {
        val token = SoundCloudWebAuth.token() ?: return
        if (done.compareAndSet(false, true)) {
            CookieManager.getInstance().flush()
            Logs.add("cloud", "soundcloud web sign-in done")
            latest(token)
        }
    }

    LaunchedEffect(Unit) {
        while (!done.get()) {
            delay(1_000)
            take()
        }
    }

    fun restart() {
        failed = false
        loading = true
        reloads++
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.upload_sc_login_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.upload_sc_login_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                TextButton(onClick = { restart() }) { Text(stringResource(R.string.cloud_web_reload)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.weight(1f).fillMaxWidth()) {
                key(reloads) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(android.graphics.Color.WHITE)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.userAgentString = GoogleAuth.MOBILE_UA
                                if (Build.VERSION.SDK_INT in 29..32) {
                                    @Suppress("DEPRECATION")
                                    settings.forceDark = android.webkit.WebSettings.FORCE_DARK_OFF
                                }
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView, progress: Int) {
                                        loading = progress < 100
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        val url = request.url
                                        val scheme = url?.scheme.orEmpty().lowercase()
                                        // Свои страницы открываем внутри, всё остальное (intent:, mailto:, приложения) — наружу.
                                        if (scheme == "http" || scheme == "https") return !SoundCloudWebAuth.isOwn(url.toString())
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                        }.onFailure {
                                            if (it !is ActivityNotFoundException) Logs.add("cloud", "web link failed: ${it.javaClass.simpleName}")
                                        }
                                        return true
                                    }

                                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                        loading = true
                                        if (!SoundCloudWebAuth.isOwn(url) && !url.isNullOrBlank()) {
                                            // Ушли с SoundCloud на чужую страницу (вход через Google и т.п.) — оставляем как есть.
                                            loading = false
                                        }
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        loading = false
                                        take()
                                    }

                                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                        if (!request.isForMainFrame) return
                                        loading = false
                                        failed = true
                                        Logs.add("cloud", "web page error: ${error.errorCode}")
                                    }

                                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail?): Boolean {
                                        // Без этой ветки окно остаётся чёрным и не отвечает.
                                        Logs.add("cloud", "web page process gone, restarting")
                                        runCatching {
                                            (view.parent as? android.view.ViewGroup)?.removeView(view)
                                            view.destroy()
                                        }
                                        failed = true
                                        loading = false
                                        return true
                                    }
                                }
                                loadUrl(SoundCloudWebAuth.LOGIN_URL)
                            }
                        },
                        onRelease = { view ->
                            runCatching {
                                view.stopLoading()
                                view.loadUrl("about:blank")
                                view.destroy()
                            }
                        },
                    )
                }
                if (failed) {
                    Column(
                        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(R.string.cloud_web_error), style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { restart() }) { Text(stringResource(R.string.cloud_web_retry)) }
                        OutlinedButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(SoundCloudWebAuth.LOGIN_URL))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }) { Text(stringResource(R.string.cloud_web_browser)) }
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    }
                }
            }
        }
    }
}
