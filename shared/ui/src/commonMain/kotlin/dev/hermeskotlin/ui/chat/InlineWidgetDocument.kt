package dev.hermeskotlin.ui.chat

import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.core.media.FileText
import dev.hermeskotlin.core.media.GatewayFile

/** Connection Allowlists, including WebRTC blocking, shipped in Chromium WebView 152. */
internal fun supportsWidgetIsolation(version: String?): Boolean =
    version?.substringBefore('.')?.toIntOrNull()?.let { it >= 152 } == true

/** Only an explicit workspace HTML preview may execute; ordinary file links remain files. */
internal fun widgetFile(item: ReplyMedia): GatewayFile? =
    if (item.preview) GatewayFile.fromLink(item.source)?.takeIf { it.extension in setOf("html", "htm") } else null

internal fun widgetProblem(file: FileText): FileProblem? = when {
    file.binary -> FileProblem.WidgetNotHtml
    file.truncated || file.byteSize > 512 * 1024 || file.text.encodeToByteArray().size > 512 * 1024 -> FileProblem.WidgetTooBig
    file.text.isBlank() -> FileProblem.WidgetEmpty
    else -> null
}

/** Resolved Luna appearance, using Desktop's public widget token names. */
internal data class WidgetTheme(
    val foreground: String,
    val muted: String,
    val accent: String,
    val border: String,
    val card: String,
    val dark: Boolean,
    val fontSize: Float,
    /** Words on the accent, which is nearly white at night: a page that takes white for granted there can't be read. */
    val onAccent: String = if (dark) "#000000" else "#ffffff",
    /** What the looks that outline things draw their lines in; null where a line is only a share of the ink. */
    val outline: String? = null,
    /** How round keys and fields are, in CSS px. */
    val radius: Float = 12f,
)

/** A CSS `#rrggbbaa` color for [argb]: Luna's lines and muted text are translucent, and lose that as `#rrggbb`. */
internal fun cssColor(argb: Int): String {
    val value = argb.toLong() and 0xffffffff
    return "#" + (((value and 0xffffff) shl 8) or (value ushr 24)).toString(16).padStart(8, '0')
}

/**
 * The wrapper's title while a widget is shown: [WIDGET_REPORT], then `t` and/or `b` for the ends its page has
 * scrolled to (both when it doesn't scroll), `|`, and `x,y,w,h` areas (CSS px, `;` between) that keep every drag:
 * inner scrollers, sliders and `touch-action` controls (a drawing canvas needs one; a chart's lets the transcript
 * scroll), then the document token and content and viewport heights. Kept current as the page changes, so it's already
 * there when a finger comes down: a report sent from the touch itself arrives after the drag is decided.
 */
internal const val WIDGET_REPORT = "widget:"

/** No native bridge: the wrapper only turns a well-formed report from its own frame into its title. */
private const val REPORT_SCRIPT = "<script>(function(){var last=null,queued=false,dirty=true,scanned=0,timer=0,picks=[]," +
    // Per document: a reloaded widget's first report differs from the last one's, so the title changes.
    "id=Math.random().toString(36).slice(2,8);" +
    "function over(n){return n.scrollHeight-n.clientHeight>1}" +
    "function oy(n){return getComputedStyle(n).overflowY}" +
    // The page scroller: the viewport (unless hidden, also through body's overflow), else a scrolling body.
    "function main(){var d=document.documentElement,s=document.scrollingElement||d,b=document.body;" +
    "if(over(s)&&oy(d)!=='hidden'&&!(b&&oy(d)==='visible'&&oy(b)==='hidden'))return s;" +
    "return b&&over(b)&&/auto|scroll/.test(oy(b))?b:null}" +
    "function keeps(n){if(n.tagName==='INPUT'&&n.type==='range')return true;var s=getComputedStyle(n),t=s.touchAction;" +
    "return t!=='auto'&&t!=='manipulation'&&t.indexOf('pan-y')<0||/auto|scroll/.test(s.overflowY)&&over(n)}" +
    "function scan(){picks=[];var m=main(),all=document.querySelectorAll('body *');" +
    "for(var i=0;i<all.length&&picks.length<20;i++)if(all[i]!==m&&keeps(all[i]))picks.push(all[i])}" +
    "function height(){var b=document.body,d=document.documentElement;if(!b)return innerHeight;" +
    "return Math.min(99999,Math.max(b.offsetHeight,b.scrollHeight,d.scrollHeight>innerHeight?d.scrollHeight:0)||innerHeight)}" +
    "function report(){var m=main(),r=[];for(var i=0;i<picks.length;i++){var b=picks[i].getBoundingClientRect();" +
    "if(b.width>0&&b.height>0&&b.bottom>0&&b.top<innerHeight&&b.right>0&&b.left<innerWidth)" +
    "r.push([b.left,b.top,b.width,b.height].map(Math.round).join(','))}" +
    "while(r.join(';').length>500)r.pop();" +
    "var v=(m?(m.scrollTop<=0?'t':'')+(m.scrollTop+m.clientHeight>=m.scrollHeight-1?'b':''):'tb')+'|'+r.join(';')+'|'+id+'|'+height()+','+innerHeight;" +
    "if(v!==last){last=v;parent.postMessage({lunaReport:v},'*')}}" +
    // Scrolling only moves the areas; a full scan (styles of every element) runs at most every 250 ms.
    "function run(){queued=false;if(dirty){var wait=scanned+250-Date.now();" +
    "if(wait<=0){dirty=false;scanned=Date.now();scan()}else if(!timer)timer=setTimeout(function(){timer=0;soon()},wait)}report()}" +
    "function soon(){if(!queued){queued=true;requestAnimationFrame(run)}}" +
    "function changed(){dirty=true;soon()}" +
    "addEventListener('scroll',soon,{capture:true,passive:true});addEventListener('resize',changed);addEventListener('load',changed);" +
    "new MutationObserver(changed).observe(document.documentElement," +
    "{subtree:true,childList:true,attributes:true,attributeFilter:['style','class','hidden']});" +
    "if(window.ResizeObserver){var ro=new ResizeObserver(changed);ro.observe(document.documentElement);" +
    "addEventListener('DOMContentLoaded',function(){if(document.body)ro.observe(document.body)})}})()</script>"

/** An area of a widget that keeps drags, in CSS px from the widget's top left. */
internal data class WidgetArea(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun contains(px: Float, py: Float): Boolean = px >= x && px < x + width && py >= y && py < y + height
}

/** What a widget last reported; before its first report, the transcript takes vertical drags. */
internal data class WidgetReport(
    val atTop: Boolean = true,
    val atBottom: Boolean = true,
    val keeps: List<WidgetArea> = emptyList(),
    val contentHeight: Int? = null,
    val viewportHeight: Int? = null,
)

/** The report in a wrapper [title], or null when it isn't one; malformed areas are left out. */
internal fun widgetReport(title: String?): WidgetReport? {
    val value = title?.takeIf { it.startsWith(WIDGET_REPORT) }?.removePrefix(WIDGET_REPORT) ?: return null
    val fields = value.split('|', limit = 4)
    val ends = fields.first()
    val heights = fields.getOrNull(3)?.split(',')?.mapNotNull { it.toIntOrNull()?.takeIf { px -> px in 1..99_999 } }
    if (heights != null && heights.size != 2) return null
    val keeps = fields.getOrNull(1).orEmpty().split(';').mapNotNull { area ->
        area.split(',').mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 4 }?.let { WidgetArea(it[0], it[1], it[2], it[3]) }
    }
    return WidgetReport('t' in ends, 'b' in ends, keeps, heights?.get(0), heights?.get(1))
}

/** Avoid feeding viewport-dependent layout back into the native frame. */
internal class WidgetHeightTracker(private val clock: TimeSource = TimeSource.Monotonic) {
    private var lastContent = 0
    private var lastViewport = 0
    private var lastResize: TimeMark? = null
    private val recentHeights = ArrayDeque<Int>()

    fun measuredHeight(report: WidgetReport): Int? {
        val content = report.contentHeight ?: return null
        val viewport = report.viewportHeight ?: return null
        val viewportDelta = viewport - lastViewport
        val contentDelta = content - lastContent
        val followsViewport = lastViewport != 0 && viewportDelta != 0 &&
            (contentDelta > 0 && viewportDelta > 0 || contentDelta < 0 && viewportDelta < 0)
        val unchanged = content == lastContent && viewport == lastViewport
        lastContent = content
        lastViewport = viewport
        if (unchanged || followsViewport || content == viewport) return null

        // A widget can update after its resize event. Keep the larger height
        // when rapid corrections revisit a smaller one, then allow later edits to shrink it.
        if (lastResize?.elapsedNow()?.let { it >= 2.seconds } != false) recentHeights.clear()
        if (content < viewport && content in recentHeights) return null
        recentHeights.addLast(viewport)
        if (recentHeights.size > 4) recentHeights.removeFirst()
        lastResize = clock.markNow()
        return content
    }
}

/** A touch at ([x], [y]) on an area that keeps drags, whichever way it then moves: held from the start, so a flick can't escape. */
internal fun widgetKeepsTouch(report: WidgetReport, x: Float, y: Float): Boolean = report.keeps.any { it.contains(x, y) }

/**
 * Whether a drag that came down at ([x], [y]) (CSS px) and has moved by ([dx], [dy]) stays in the widget instead of
 * scrolling the transcript: on an area that keeps drags, sideways (a slider), or with more page to scroll that way.
 * Decided once per drag; the transcript can't take a drag over later.
 */
internal fun widgetKeepsDrag(report: WidgetReport, x: Float, y: Float, dx: Float, dy: Float): Boolean = when {
    widgetKeepsTouch(report, x, y) -> true
    abs(dx) > abs(dy) -> true
    // A finger moving down scrolls the page up, towards its top.
    dy > 0 -> !report.atTop
    else -> !report.atBottom
}

/** A key, a field or a table the page left to the browser: one with a class or a style of its own is the page's work. */
private const val PLAIN = ":not([class],[style])"

/** Everything typed into or pressed, without the inputs the browser draws as a thing of their own. */
private const val KEYS = ":is(button,select,textarea,input:not([type=checkbox],[type=radio],[type=range],[type=color],[type=image],[type=file]))"

/**
 * What a page leaves to the browser, drawn like the app: keys and fields as soft shapes, tables as rows with hairlines
 * between them, code in the code's face, links in the ink of their sentence. Every rule stands in `:where()`, which
 * weighs nothing, so whatever a page sets wins. Fills and lines are a share of the ink around them rather than one of
 * the app's colours: they show on a ground the page chose as well.
 */
internal const val PLAIN_PARTS = ":where(html){-webkit-tap-highlight-color:color-mix(in srgb,currentColor 12%,transparent)}" +
    ":where(a[href]){color:inherit;text-decoration-color:color-mix(in srgb,currentColor 45%,transparent);text-underline-offset:.2em}" +
    // The browser's own sizes for these two are too small to read.
    ":where(h5,h6){font-size:1em}" +
    ":where(hr){border:0;border-top:1px solid var(--luna-line);color:inherit}" +
    ":where(code,kbd,samp,pre){font-family:var(--font-mono);font-size:.93em}" +
    ":where(pre code){font-size:1em}" +
    ":where(pre){overflow:auto;padding:.8em 1em;border-radius:var(--radius);background:color-mix(in srgb,currentColor 5%,transparent)}" +
    ":where(table$PLAIN){border-collapse:collapse;font-variant-numeric:tabular-nums}" +
    ":where(table$PLAIN :is(th,td)){padding-block:.6em;padding-inline:0 1.2em;vertical-align:top}" +
    ":where(table$PLAIN th){color:color-mix(in srgb,currentColor 62%,transparent);font-weight:400;text-align:inherit}" +
    ":where(table$PLAIN tr){border-bottom:1px solid var(--luna-line)}" +
    ":where(table$PLAIN tbody>tr:last-child){border-bottom:0}" +
    ":where(button,input,select,textarea){font-family:inherit}" +
    ":where(button,select,summary){cursor:pointer}" +
    ":where([type=checkbox],[type=radio],[type=range],progress){color:inherit;accent-color:currentColor}" +
    ":where($KEYS$PLAIN){font:inherit;color:inherit;background:color-mix(in srgb,currentColor 9%,transparent);" +
    "border:1px solid var(--luna-edge);border-radius:var(--radius);padding:.5em .8em}" +
    ":where(button:active$PLAIN){background:color-mix(in srgb,currentColor 16%,transparent)}" +
    ":where($KEYS:disabled$PLAIN){opacity:.45}" +
    // The list a field opens has the browser's own ground, so its words need the ink that goes with it.
    ":where(option,optgroup){color:fieldtext;background-color:field}"

/** The app's colours, rounding and faces as a page reads them, words in [sans], and with them the parts a page left plain. */
private fun lookStyle(theme: WidgetTheme, sans: String): String =
    ":root{color-scheme:${if (theme.dark) "dark" else "light"};--foreground:${theme.foreground};" +
        "--muted-foreground:${theme.muted};--accent:${theme.accent};--accent-foreground:${theme.onAccent};" +
        "--border:${theme.border};--card:${theme.card};--radius:${theme.radius}px;" +
        "--font-sans:$sans;--font-mono:ui-monospace,Menlo,Consolas,monospace;" +
        "--luna-line:${theme.outline ?: "color-mix(in srgb,currentColor 12%,transparent)"};--luna-edge:${theme.outline ?: "transparent"}}" +
        PLAIN_PARTS

/** A separate, opaque-origin document: HTML cannot escape srcdoc into the app-owned wrapper. */
internal fun widgetDocument(html: String, theme: WidgetTheme, font: String): String {
    val prelude = "<meta http-equiv=\"Content-Security-Policy\" content=\"frame-src 'none'\">" +
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" + REPORT_SCRIPT +
        "<style>@font-face{font-family:Luna;src:url(data:font/ttf;base64,$font)}" + lookStyle(theme, "Luna,sans-serif") +
        "html,body{margin:0;padding:0;background:transparent;color:var(--foreground);" +
        "font-family:var(--font-sans);font-size:${theme.fontSize}px}" +
        "canvas{max-width:100%;height:auto}</style>"
    val content = ("<!doctype html>" + prelude + html).replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
    return "<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
        "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; " +
        "script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data: blob:; font-src data:; " +
        "frame-src 'self'; connect-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'\">" +
        "<style>html,body{margin:0;height:100%;background:transparent}iframe{display:block;width:100%;height:100%;border:0}</style>" +
        "<script>addEventListener('message',function(e){var f=document.querySelector('iframe'),v=e.data&&e.data.lunaReport;" +
        "if(f&&e.source===f.contentWindow&&typeof v==='string'&&/^t?b?\\|[0-9,;-]{0,500}\\|[0-9a-z]{1,8}\\|[0-9]{1,5},[0-9]{1,5}$/.test(v))document.title='$WIDGET_REPORT'+v})</script>" +
        "</head><body><iframe title=\"HTML widget\" sandbox=\"allow-scripts\" srcdoc=\"$content\"></iframe></body></html>"
}

/**
 * An HTML file's own source as a page. The prelude only sets defaults — the app's colours, the system font, a
 * readable size — and goes in first in `<head>`, so a file that styles itself wins. Nothing here can fetch.
 */
internal fun htmlDocument(html: String, theme: WidgetTheme): String {
    val prelude = "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
        "<style>" + lookStyle(theme, "system-ui,sans-serif") +
        "html,body{margin:0;background:transparent;color:var(--foreground);" +
        "font-family:var(--font-sans);font-size:${theme.fontSize}px;line-height:1.5}" +
        // Its words stand as far from the side as those of the app's own pages.
        "body{padding:16px 24px}img{max-width:100%;height:auto}</style>"
    // `<header>` and `<heading>` begin the same way, hence the whitespace-or-end after head.
    val head = Regex("<head(\\s[^>]*)?>", RegexOption.IGNORE_CASE).find(html)
    if (head != null) return html.substring(0, head.range.last + 1) + prelude + html.substring(head.range.last + 1)
    val root = Regex("<html(\\s[^>]*)?>", RegexOption.IGNORE_CASE).find(html)
    return if (root != null) {
        html.substring(0, root.range.last + 1) + "<head>$prelude</head>" + html.substring(root.range.last + 1)
    } else {
        "<!doctype html><html><head>$prelude</head><body>$html</body></html>"
    }
}
