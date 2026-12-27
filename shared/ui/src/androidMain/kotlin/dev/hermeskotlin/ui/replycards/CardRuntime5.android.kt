package dev.hermeskotlin.ui.replycards

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.hermeskotlin.core.uicards4.CARD_RUNTIME5_JS
import dev.hermeskotlin.core.uicards4.UiCardProgram5
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

/**
 * One hidden WebView per live card, shut with it; none on a WebView too old for the widgets' isolation, or with a
 * missing or broken WebView provider (reading it throws then: upstream #751), or one that didn't take the isolation
 * settings ([AndroidCardRuntime5]). With none, the card shows its starting values, as on the desktop.
 */
@Composable
internal actual fun rememberCardRuntime5(): CardRuntime5? {
    val context = LocalContext.current
    val usable = remember { cardRuntime5Usable { WebView.getCurrentWebViewPackage()?.versionName } }
    if (!usable) return null
    val runtime = remember(context) { runCatching { AndroidCardRuntime5(context) }.getOrNull() } ?: return null
    DisposableEffect(runtime) { onDispose { runtime.close() } }
    return runtime
}

/**
 * The sandbox: a WebView never shown, with the inline widgets' isolation (no file or content access, no storage, no
 * network loads, no permissions, no windows, no native bridge, only its own document served, `Connection-Allowlist: ()`
 * against WebRTC), whose page runs each card in a Worker under a policy that refuses every connection. A load or event
 * that runs past [UiCardProgram5.EVENT_MS] has its worker stopped. Answers come back as the value of a script the
 * host evaluates; the page can't call the app.
 */
@SuppressLint("SetJavaScriptEnabled")
internal class AndroidCardRuntime5(context: Context) : CardRuntime5 {
    private val ready = CompletableDeferred<Boolean>()
    private var seq = 0L
    private var closed = false

    private val web: WebView = WebView(context.applicationContext).apply {
        setBackgroundColor(Color.TRANSPARENT)
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            domStorageEnabled = false
            databaseEnabled = false
            setGeolocationEnabled(false)
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true)
            blockNetworkLoads = true
        }
        // Never run a card's program in a WebView whose provider didn't apply the isolation (upstream #751), as the
        // inline widgets' createWidgetWebView checks: the runtime isn't made, and the card shows its starting values.
        if (!cardSandbox5Isolated(settings.blockNetworkLoads, settings.allowFileAccess, settings.allowContentAccess, settings.domStorageEnabled)) {
            destroy()
            error("WebView isolation unavailable")
        }
        webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                if (request.isForMainFrame && request.url.toString() == CARD_URL) {
                    WebResourceResponse("text/html", "UTF-8", 200, "OK", mapOf("Connection-Allowlist" to "()"),
                        ByteArrayInputStream(cardRuntime5Page().encodeToByteArray()))
                } else WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))

            override fun onPageFinished(view: WebView, url: String?) { ready.complete(url == CARD_URL) }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                closed = true
                ready.complete(false)
                return true
            }
        }
        loadUrl(CARD_URL)
    }

    override suspend fun load(card: JsonObject, saved: JsonObject?): String? = call(buildJsonObject {
        put("op", "load")
        put("card", card)
        put("saved", saved ?: JsonNull)
    })

    override suspend fun event(path: String, value: JsonElement?): String? = call(buildJsonObject {
        put("op", "event")
        put("event", buildJsonObject {
            put("path", path)
            put("value", value ?: JsonNull)
        })
    })

    private suspend fun call(message: JsonObject): String? = withContext(Dispatchers.Main) {
        if (closed || withTimeoutOrNull(5_000) { ready.await() } != true) return@withContext null
        val id = ++seq
        val sent = JsonObject(message + ("id" to JsonPrimitive(id)))
        eval("lunaPost(${JsonPrimitive(sent.toString())})") ?: return@withContext null
        // The page answers within its cap or reports the stop; a little more for the round trips.
        withTimeoutOrNull(UiCardProgram5.EVENT_MS * 2 + 500) {
            while (true) {
                val raw = eval("lunaTake($id)")
                val text = raw?.let { runCatching { (Json.parseToJsonElement(it) as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull }.getOrNull() }
                if (text != null) return@withTimeoutOrNull text
                delay(20)
            }
            @Suppress("UNREACHABLE_CODE") null
        }
    }

    private suspend fun eval(script: String): String? = if (closed) null else suspendCancellableCoroutine { done ->
        runCatching { web.evaluateJavascript(script) { done.resume(it) } }.onFailure { done.resume(null) }
    }

    fun close() {
        closed = true
        runCatching {
            web.stopLoading()
            web.destroy()
        }
    }

    private companion object {
        const val CARD_URL = "https://luna-card.invalid/"
    }
}

/** The sandbox page: the runtime as a Worker per page, a cap per message, and the two functions the host calls. */
internal fun cardRuntime5Page(): String {
    val runtime = JsonPrimitive(CARD_RUNTIME5_JS).toString().replace("</", "<\\/")
    return """<!doctype html><html><head><meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline' 'unsafe-eval' blob:; worker-src blob:">
</head><body><script>
"use strict";
var RUNTIME = $runtime;
var CAP = ${UiCardProgram5.EVENT_MS};
var answers = {}, timers = {}, worker = null;
function start() {
  worker = new Worker(URL.createObjectURL(new Blob([RUNTIME], {type: "text/javascript"})));
  worker.onmessage = function (m) { var d = m.data || {}; clearTimeout(timers[d.id]); delete timers[d.id]; answers[d.id] = JSON.stringify(d); };
}
function lunaPost(text) {
  var msg = JSON.parse(text);
  if (!worker) start();
  timers[msg.id] = setTimeout(function () {
    if (worker) worker.terminate();
    worker = null;
    answers[msg.id] = JSON.stringify({id: msg.id, timeout: true});
  }, CAP);
  worker.postMessage(msg);
  return true;
}
function lunaTake(id) { var a = answers[id]; if (a === undefined) return null; delete answers[id]; return a; }
</script></body></html>"""
}
