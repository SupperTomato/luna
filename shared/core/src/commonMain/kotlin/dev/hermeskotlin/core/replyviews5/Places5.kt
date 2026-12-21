package dev.hermeskotlin.core.replyviews5

import dev.hermeskotlin.core.replyviews5.ToolJson5.text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** One place a reply recommends. [lat]/[lon] only when the agent gave both, in range: no geocoding. */
data class Place5(
    val name: String,
    val area: String = "",
    val category: String = "",
    val why: String = "",
    val todo: String = "",
    val cost: String = "",
    val directions: String = "",
    val website: String = "",
    val address: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
) {
    val located: Boolean get() = lat != null && lon != null

    /** What the maps app is asked for: the coordinates with the name, else the address or name as a search. */
    val geoUri: String get() {
        val label = listOf(name, address.ifEmpty { area }).filter { it.isNotEmpty() }.joinToString(", ")
        return if (lat != null && lon != null) "geo:$lat,$lon?q=$lat,$lon(${encode(name)})"
        else "geo:0,0?q=${encode(label.ifEmpty { name })}"
    }

    private fun encode(s: String) = buildString {
        for (b in s.encodeToByteArray()) {
            val v = b.toInt() and 0xFF
            val c = v.toChar()
            if (v < 0x80 && (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-_.~")) append(c)
            else append('%').append(HEX[v shr 4]).append(HEX[v and 0xF])
        }
    }

    private companion object {
        const val HEX = "0123456789ABCDEF"
    }
}

data class Places5(val title: String, val places: List<Place5>) {
    val located: List<Pair<Int, Place5>> get() = places.withIndex().filter { it.value.located }.map { it.index to it.value }
}

/**
 * The ```places reply format: places to go, as one JSON object (`title`, `places`) or a bare array of places. Each
 * place has a `name` and may have `area`, `category`, `why`, `do`, `cost`, `directions`, `website`, `address` and its
 * coordinates (`lat`/`lon`, or `coordinates: [lat, lon]`). A fence that doesn't read as that stays code.
 */
object Places5Format {
    const val LANGUAGE = "places"
    const val MAX_PLACES = 20
    private const val MAX_FIELD = 400
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    fun claims(language: String?): Boolean = language?.trim()?.lowercase() in setOf(LANGUAGE, "place", "places-json")

    fun parse(language: String?, code: String): Places5? {
        if (!claims(language)) return null
        if (code.length > 100_000) return null
        val root = runCatching { json.parseToJsonElement(code.trim()) }.getOrNull() ?: return null
        val (title, list) = when (root) {
            is JsonArray -> "" to root
            is JsonObject -> root.text("title", "name").take(200) to ((root["places"] ?: root["items"]) as? JsonArray ?: return null)
            else -> return null
        }
        val places = list.asSequence().mapNotNull { (it as? JsonObject)?.let(::place) }.take(MAX_PLACES).toList()
        return places.takeIf { it.isNotEmpty() }?.let { Places5(title, it) }
    }

    private fun place(o: JsonObject): Place5? {
        val name = o.text("name", "title").take(200).ifEmpty { return null }
        fun f(vararg k: String) = o.text(*k).take(MAX_FIELD)
        var lat = num(o["lat"] ?: o["latitude"])
        var lon = num(o["lon"] ?: o["lng"] ?: o["long"] ?: o["longitude"])
        if (lat == null || lon == null) {
            val pair = when (val c = o["coordinates"] ?: o["coords"] ?: o["location"]) {
                is JsonArray -> c.mapNotNull(::num).takeIf { it.size == 2 }
                is JsonPrimitive -> c.contentOrNull?.split(',')?.mapNotNull { it.trim().toDoubleOrNull() }?.takeIf { it.size == 2 }
                is JsonObject -> listOfNotNull(num(c["lat"] ?: c["latitude"]), num(c["lon"] ?: c["lng"] ?: c["longitude"])).takeIf { it.size == 2 }
                else -> null
            }
            lat = pair?.get(0)
            lon = pair?.get(1)
        }
        val valid = lat != null && lon != null && lat in -85.0..85.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)
        val website = f("website", "url", "link").takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
        return Place5(
            name = name, area = f("area", "neighborhood", "neighbourhood", "district"), category = f("category", "type", "kind"),
            why = f("why", "reason", "description"), todo = f("do", "what_to_do", "todo", "activity"), cost = f("cost", "price"),
            directions = f("directions", "getting_there", "transit"), website = website, address = f("address"),
            lat = lat.takeIf { valid }, lon = lon.takeIf { valid },
        )
    }

    private fun num(e: JsonElement?): Double? = (e as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.trim()?.toDoubleOrNull() }?.takeIf { it.isFinite() }
}

/**
 * Where a map looks: the centre in Web Mercator's world square ([x], [y] from 0 to 1) and a fractional zoom. The same
 * maths as OpenStreetMap's tile names (z/x/y, 256-pixel tiles).
 */
data class MapCamera5(val x: Double, val y: Double, val zoom: Double) {
    companion object {
        const val TILE = 256.0
        const val MIN_ZOOM = 1.0
        const val MAX_ZOOM = 18.0

        fun worldX(lon: Double) = (lon + 180.0) / 360.0
        fun worldY(lat: Double): Double {
            val r = lat.coerceIn(-85.0511, 85.0511) * PI / 180.0
            return (1.0 - ln(kotlin.math.tan(r) + 1.0 / cos(r)) / PI) / 2.0
        }
        fun lonOf(x: Double) = x * 360.0 - 180.0
        fun latOf(y: Double) = atan(kotlin.math.sinh(PI * (1 - 2 * y))) * 180.0 / PI

        /**
         * A camera showing every point with [padPx] to spare in a [widthPx] by [heightPx] view, at most [maxZoom]. Points
         * either side of the date line are kept together: when they span more than half the world, the western ones are
         * moved a world east.
         */
        fun fit(points: List<Pair<Double, Double>>, widthPx: Double, heightPx: Double, padPx: Double = 40.0, maxZoom: Double = 16.0): MapCamera5? {
            if (points.isEmpty() || widthPx <= 0 || heightPx <= 0) return null
            var xs = points.map { worldX(it.second) }
            if (xs.max() - xs.min() > 0.5) xs = xs.map { if (it < 0.5) it + 1.0 else it }
            val ys = points.map { worldY(it.first) }
            val cx = (xs.min() + xs.max()) / 2
            val cy = (ys.min() + ys.max()) / 2
            val spanX = xs.max() - xs.min()
            val spanY = ys.max() - ys.min()
            val usableW = max(1.0, widthPx - 2 * padPx)
            val usableH = max(1.0, heightPx - 2 * padPx)
            val zx = if (spanX <= 0) maxZoom else log2(usableW / (spanX * TILE))
            val zy = if (spanY <= 0) maxZoom else log2(usableH / (spanY * TILE))
            val zoom = min(min(zx, zy), maxZoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
            return MapCamera5(wrap(cx), cy.coerceIn(0.0, 1.0), zoom)
        }

        fun wrap(x: Double) = x - floor(x)
    }

    /** The world's size in pixels at this zoom. */
    val worldPx: Double get() = TILE * 2.0.pow(zoom)

    /** Where world point ([wx], [wy]) lands in a [widthPx] by [heightPx] view; x takes the nearest copy of the world. */
    fun toScreen(wx: Double, wy: Double, widthPx: Double, heightPx: Double): Pair<Double, Double> {
        var dx = wx - x
        if (dx > 0.5) dx -= 1.0 else if (dx < -0.5) dx += 1.0
        return (widthPx / 2 + dx * worldPx) to (heightPx / 2 + (wy - y) * worldPx)
    }

    /** Moved by a drag of ([dxPx], [dyPx]) on screen. */
    fun panned(dxPx: Double, dyPx: Double): MapCamera5 = copy(x = wrap(x - dxPx / worldPx), y = (y - dyPx / worldPx).coerceIn(0.0, 1.0))

    /** Zoomed by [factor] about screen point ([fx], [fy]) of a [widthPx] by [heightPx] view: that point stays put. */
    fun zoomedBy(factor: Double, fx: Double, fy: Double, widthPx: Double, heightPx: Double): MapCamera5 {
        val newZoom = (zoom + log2(factor)).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val before = worldPx
        val after = TILE * 2.0.pow(newZoom)
        val wx = x + (fx - widthPx / 2) / before
        val wy = y + (fy - heightPx / 2) / before
        return MapCamera5(wrap(wx - (fx - widthPx / 2) / after), (wy - (fy - heightPx / 2) / after).coerceIn(0.0, 1.0), newZoom)
    }

    /** One tile to draw: its name (z/x/y, x already wrapped) and where its top-left corner and edge fall on screen. */
    data class Tile(val z: Int, val x: Int, val y: Int, val left: Double, val top: Double, val size: Double)

    /** The tiles covering a [widthPx] by [heightPx] view: only those, at the zoom level below this one. */
    fun tiles(widthPx: Double, heightPx: Double): List<Tile> {
        val z = floor(zoom).toInt().coerceIn(0, MAX_ZOOM.toInt())
        val n = 1 shl z
        val size = TILE * 2.0.pow(zoom - z)
        val originX = widthPx / 2 - x * n * size
        val originY = heightPx / 2 - y * n * size
        val firstX = floor(-originX / size).toInt()
        val lastX = floor((widthPx - originX) / size).toInt()
        val firstY = floor(-originY / size).toInt().coerceAtLeast(0)
        val lastY = floor((heightPx - originY) / size).toInt().coerceAtMost(n - 1)
        val out = ArrayList<Tile>()
        for (ty in firstY..lastY) for (tx in firstX..lastX) {
            val wrapped = ((tx % n) + n) % n
            out += Tile(z, wrapped, ty, originX + tx * size, originY + ty * size, size)
        }
        return out
    }
}
