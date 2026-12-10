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

    /**
     * Адреса для попыток входа. SoundCloud отдаёт разную вёрстку разным браузерам,
     * поэтому при неудаче окно пробует следующий вариант.
     */
    val attempts = listOf(
        // Порядок важен: SoundCloud отдаёт пустую страницу, если в заголовке есть метка
        // WebView (`; wv`), поэтому первым идёт обычный мобильный Chrome без метки.
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Mobile Safari/537.36",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36",
        null,
    )

    /** Токен из буфера обмена: `oauth_token=...` или само значение токена. */
    private val clipToken = Regex("""(?:oauth_token=)?([A-Za-z0-9]{32,64})""")

    /**
     * Забирает токен из буфера обмена: так его можно перенести из браузера на телефоне.
     * Возвращает значение или null, если в буфере нет ничего похожего на токен.
     */
    fun fromClipboard(context: android.content.Context): String? = runCatching {
        val cm = context.getSystemService(android.content.ClipboardManager::class.java) ?: return null
        val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        clipToken.find(text.trim())?.groupValues?.get(1)
    }.getOrNull()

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

private const val INSPECT_JS = """
(function () {
  var b = document.body;
  if (!b) return '0';
  var text = (b.innerText || '').replace(/\s+/g, '').length;
  var fields = document.querySelectorAll('input, form, button, a').length;
  return String(text + fields);
})()
"""

/**
 * Окно входа в SoundCloud.
 *
 * Окно не оставляет пользователя с пустой белой страницей: если страница не открылась,
 * осталась пустой или WebView умер, показываются «Повторить» и «Открыть в браузере».
 * «Повторить» пробует другой заголовок браузера — SoundCloud отдаёт разную вёрстку
 * телефону, обычному Chrome и компьютеру.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SoundCloudLoginDialog(onDismiss: () -> Unit, onToken: (String) -> Unit) {
    val latest by rememberUpdatedState(onToken)
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var blank by remember { mutableStateOf(false) }
    var reloads by remember { mutableIntStateOf(0) }
    var attempt by remember { mutableIntStateOf(0) }
    var page by remember { mutableStateOf<WebView?>(null) }
    var popupHint by remember { mutableStateOf(false) }
    val done = remember { AtomicBoolean(false) }
    val misses = remember { intArrayOf(0) }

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
        blank = false
        loading = true
        misses[0] = 0
        popupHint = false
        attempt = (attempt + 1) % SoundCloudWebAuth.attempts.size
        reloads++
    }

    // Пустую страницу SoundCloud отдаёт без ошибки, поэтому проверяем содержимое сами.
    LaunchedEffect(reloads) {
        var stuck = 0
        while (!done.get()) {
            delay(2_000)
            val view = page ?: continue
            if (failed) continue
            if (loading) {
                // Страница может зависнуть на загрузке: через 16 секунд предлагаем повторить.
                stuck++
                if (stuck >= 8) {
                    Logs.add("cloud", "web page stuck on load, attempt $attempt")
                    loading = false
                    blank = true
                    failed = true
                }
                continue
            }
            stuck = 0
            view.evaluateJavascript(INSPECT_JS) { raw ->
                val size = raw?.trim('"')?.toIntOrNull() ?: 1
                if (size <= 0 && !done.get() && !failed) {
                    misses[0]++
                    if (misses[0] >= 2) {
                        Logs.add("cloud", "web page is empty, attempt $attempt")
                        blank = true
                        failed = true
                    }
                } else {
                    misses[0] = 0
                }
            }
        }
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
                                settings.databaseEnabled = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.setSupportZoom(true)
                                // Кнопки входа через Google и Apple открывают новое окно.
                                // Без этой настройки они не открываются и страница остаётся белой.
                                settings.setSupportMultipleWindows(true)
                                runCatching { settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE }
                                SoundCloudWebAuth.attempts[attempt]?.let { settings.userAgentString = it }
                                if (Build.VERSION.SDK_INT in 29..32) {
                                    @Suppress("DEPRECATION")
                                    settings.forceDark = android.webkit.WebSettings.FORCE_DARK_OFF
                                }
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                Logs.add("cloud", "web sign-in window opened, attempt $attempt")
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView, progress: Int) {
                                        loading = progress < 100
                                    }

                                    /** Новое окно (вход через Google и Apple) открываем в этом же окне. */
                                    override fun onCreateWindow(
                                        view: WebView,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: android.os.Message,
                                    ): Boolean {
                                        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                                        val popup = WebView(view.context)
                                        popup.settings.javaScriptEnabled = true
                                        popup.webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                                                val url = request.url.toString()
                                                Logs.add("cloud", "web popup: ${url.take(80)}")
                                                popupHint = true
                                                view.loadUrl(url)
                                                runCatching { popup.destroy() }
                                                return true
                                            }
                                        }
                                        transport.webView = popup
                                        resultMsg.sendToTarget()
                                        return true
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
                                        Logs.add("cloud", "web page: ${url?.take(80)}")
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

                                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                                        if (!request.isForMainFrame) return
                                        loading = false
                                        failed = true
                                        Logs.add("cloud", "web page http ${response.statusCode}")
                                    }

                                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail?): Boolean {
                                        // Без этой ветки окно остаётся чёрным и не отвечает.
                                        Logs.add("cloud", "web page process gone, restarting")
                                        runCatching {
                                            (view.parent as? android.view.ViewGroup)?.removeView(view)
                                            view.destroy()
                                        }
                                        page = null
                                        failed = true
                                        loading = false
                                        return true
                                    }
                                }
                                page = this
                                loadUrl(SoundCloudWebAuth.LOGIN_URL)
                            }
                        },
                        onRelease = { view ->
                            if (page === view) page = null
                            runCatching {
                                view.stopLoading()
                                view.loadUrl("about:blank")
                                view.destroy()
                            }
                        },
                    )
                }
                // Пока страница грузится, в области страницы виден текст, а не белое поле.
                if (loading && !failed) {
                    Column(
                        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(R.string.cloud_web_loading), style = MaterialTheme.typography.bodyMedium)
                        if (popupHint) Text(stringResource(R.string.cloud_web_popup), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (failed) {
                    Column(
                        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            stringResource(if (blank) R.string.cloud_web_blank else R.string.cloud_web_error),
                            style = MaterialTheme.typography.bodyMedium,
                        )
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
