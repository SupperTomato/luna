package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replyviews5.MapCamera5
import dev.hermeskotlin.core.replyviews5.Place5
import dev.hermeskotlin.core.replyviews5.Places5
import dev.hermeskotlin.core.replyviews5.Places5Format
import dev.hermeskotlin.core.replyviews5.Places5Tiles
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalReplyMarkdownWords
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ReplyFenceRenderer
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Map
import dev.hermeskotlin.designsystem.icons.MapPin
import dev.hermeskotlin.designsystem.icons.Minus
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.decodeImageBitmap
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.replycards.CardKeys
import dev.hermeskotlin.ui.replycards.CardMarkColumn
import dev.hermeskotlin.ui.replycards.CardMarkGap
import dev.hermeskotlin.ui.replycards.CardOpenRow
import dev.hermeskotlin.ui.replycards.CardProse
import dev.hermeskotlin.ui.replycards.CardQuiet
import dev.hermeskotlin.ui.replycards.CardWords
import dev.hermeskotlin.ui.replycards.FenceCardFrame
import dev.hermeskotlin.ui.replycards.StepNumber
import dev.hermeskotlin.ui.replycards.atTextSize
import dev.hermeskotlin.ui.replycards.cardReach
import dev.hermeskotlin.ui.replycards.cardRowPress
import dev.hermeskotlin.ui.replycards.cardRowStyle
import dev.hermeskotlin.ui.replycards.softEdge
import dev.hermeskotlin.ui.replycards.tabularFigures
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.roundToInt

/** Where a map's tiles come from: OpenStreetMap through core's [Places5Tiles] in the app, a fake in snapshots. */
internal val LocalPlacesTiles5 = staticCompositionLocalOf<(suspend (Int, Int, Int) -> ByteArray?)?> { null }

/** A ```places block drawn as a places card; one still being written, or one that doesn't read as places, stays code. */
internal val Places5FenceRenderer = ReplyFenceRenderer { fence ->
    if (fence.streaming) return@ReplyFenceRenderer null
    val places = Places5Format.parse(fence.language, fence.code) ?: return@ReplyFenceRenderer null
    {
        FenceCardFrame(places.title.ifEmpty { stringResource(Res.string.rv5_places_title) }, Glyphs.MapPin, fence.code, fence.language, fence.style) {
            PlacesCardBody5(places)
        }
    }
}

/** From this width on the map stands beside the ledger. */
private val PLACES_BESIDE = 600.dp

/** A price of at most this many characters stands at its row's end, where prices compare; a longer one reads as words. */
private const val COST_AT_END = 8

/**
 * Places to go, as a ledger: each under its number with what it is, where and what it costs; a tap opens what there is to
 * know about it and the keys that lead there. Show map, which alone loads the map from OpenStreetMap, says so under its
 * name. The map then stands beside the ledger, or over it on a phone. Places without coordinates are listed without a pin:
 * no address is looked up anywhere.
 */
@Composable
internal fun PlacesCardBody5(places: Places5, startWithMap: Boolean = false) {
    val located = remember(places) { places.located }
    val canMap = LocalAppSettings.current.replyViews5.placesMap && located.isNotEmpty()
    var showMap by rememberSaveable(places) { mutableStateOf(startWithMap) }
    var chosen by rememberSaveable(places) { mutableStateOf<Int?>(null) }
    // Asked of the map to move: fit every pin, or one pin up close. Bumped so the same request repeats.
    var focus by remember(places) { mutableStateOf(MapFocus5(null, 0)) }
    val mapped = canMap && showMap
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val beside = mapped && maxWidth.atTextSize() >= PLACES_BESIDE
        val map = @Composable { modifier: Modifier ->
            Column(modifier) {
                PlacesMap5(places, chosen, focus, mapHeight(beside), onChoose = { chosen = it })
                MapKeys5(onShowAll = { focus = MapFocus5(null, focus.seq + 1) }, onHide = { showMap = false })
            }
        }
        val ledger = @Composable { modifier: Modifier ->
            Column(modifier) {
                if (canMap && !showMap) {
                    CardOpenRow(Glyphs.Map, stringResource(Res.string.rv5_places_show_map), detail = stringResource(Res.string.rv5_places_map_note)) { showMap = true }
                }
                places.places.forEachIndexed { index, place ->
                    key(index) {
                        PlaceRow5(
                            index + 1,
                            place,
                            open = chosen == index,
                            onZoom = if (mapped && place.located) ({ focus = MapFocus5(index, focus.seq + 1) }) else null,
                        ) { chosen = if (chosen == index) null else index }
                    }
                }
                if (mapped && located.size < places.places.size) {
                    CardQuiet(stringResource(Res.string.rv5_places_unplaced), Modifier.padding(top = 4.dp), color = Theme[colors][textTertiary])
                }
            }
        }
        if (beside) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                ledger(Modifier.weight(1f))
                map(Modifier.weight(1f))
            }
        } else {
            Column {
                if (mapped) map(Modifier)
                ledger(Modifier)
            }
        }
    }
}

private data class MapFocus5(val pin: Int?, val seq: Int)

// ── The ledger ───────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * One place, after the number its pin has on the map. Closed, it says what it is and in two lines why to go; open, all
 * there is to know, and what one can do with it stands under it.
 */
@Composable
private fun PlaceRow5(number: Int, place: Place5, open: Boolean, onZoom: (() -> Unit)?, onToggle: () -> Unit) {
    val words = LocalReplyMarkdownWords.current
    val firstLine = with(LocalDensity.current) { cardRowStyle().lineHeight.toDp() }
    val costAtEnd = place.cost.length <= COST_AT_END
    val about = listOf(place.category, place.area, if (costAtEnd) "" else place.cost).filter { it.isNotEmpty() }.joinToString(", ")
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .cardRowPress(onClick = onToggle)
                .semantics { stateDescription = if (open) words.expanded else words.collapsed }
                .heightIn(min = MinTouchTarget)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(CardMarkGap),
        ) {
            Box(Modifier.width(CardMarkColumn).height(firstLine), contentAlignment = Alignment.Center) {
                StepNumber(number, ink = Theme[colors][if (open) text else textTertiary])
            }
            Column(Modifier.weight(1f)) {
                CardWords(place.name)
                if (about.isNotEmpty()) CardQuiet(about, Modifier.padding(top = 1.dp))
                if (place.why.isNotEmpty()) {
                    CardQuiet(place.why, Modifier.padding(top = 1.dp), color = Theme[colors][if (open) text else textTertiary], lines = if (open) Int.MAX_VALUE else 2)
                }
            }
            if (costAtEnd && place.cost.isNotEmpty()) {
                Text(place.cost, style = cardRowStyle().tabularFigures(), color = Theme[colors][textSecondary], maxLines = 1)
            }
        }
        if (open) PlaceDetails5(place, onZoom)
    }
}

/** What to do there and how to get there, and the keys: the maps app, the place's own site, its pin up close. */
@Composable
private fun PlaceDetails5(place: Place5, onZoom: (() -> Unit)?) {
    val uris = LocalUriHandler.current
    Column(Modifier.padding(start = CardMarkColumn + CardMarkGap, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PlaceFact5(stringResource(Res.string.rv5_places_do), place.todo)
        PlaceFact5(stringResource(Res.string.rv5_places_directions), place.directions)
        if (place.address.isNotEmpty()) CardQuiet(place.address)
        CardKeys {
            Button(
                stringResource(Res.string.rv5_places_open_maps), onClick = { openInMaps5(place) { runCatching { uris.openUri(it) } } },
                variant = ButtonVariant.Secondary, size = ButtonSize.Small,
            )
            if (place.website.isNotEmpty()) Button(
                stringResource(Res.string.rv5_places_website), onClick = { runCatching { uris.openUri(place.website) } },
                variant = ButtonVariant.Secondary, size = ButtonSize.Small,
            )
            if (onZoom != null) Button(stringResource(Res.string.rv5_places_zoom_pin), onZoom, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
        }
    }
}

/** The phone's maps app by a `geo:` address; on the computer, OpenStreetMap's site at the place (a tap: the user's choice). */
private fun openInMaps5(place: Place5, open: (String) -> Unit) {
    if (!isDesktop) return open(place.geoUri)
    val lat = place.lat
    val lon = place.lon
    if (lat != null && lon != null) open("https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=16/$lat/$lon")
    else open("https://www.openstreetmap.org/search?query=" + place.geoUri.substringAfter("q="))
}

@Composable
private fun PlaceFact5(name: String, value: String) {
    if (value.isEmpty()) return
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        CardQuiet(name, color = Theme[colors][textTertiary])
        CardProse(value)
    }
}

// ── The map ──────────────────────────────────────────────────────────────────────────────────────────────────────

private const val MAX_BITMAPS = 160

/** A pin with the ring the chosen one has round it. */
private val PIN_SIZE = 34.dp

/** The widest the chosen place's name gets on the map. */
private val PIN_NAME_MOST = 220.dp

/** How high the map stands. On a low screen it leaves enough of the chat over and under it to scroll by. */
@Composable
private fun mapHeight(beside: Boolean): Dp {
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val most = if (beside) 340.dp else 260.dp
    return if (window > 0.dp) (window * 0.55f).coerceIn(160.dp, most) else most
}

/**
 * How the map's tiles are toned to the page: by day with half of their colour, like a print on silver paper; at [night]
 * turned over, so that their paper is dark and their names are light, with just enough colour to tell water and parks from
 * streets.
 */
internal fun mapTones(night: Boolean): ColorMatrix {
    val paper = if (night) 14f else 255f
    val ink = if (night) 235f else 0f
    val colour = if (night) 0.35f else 0.55f
    val bright = (paper - ink) / 255f - colour
    fun channel(red: Float, green: Float, blue: Float) = floatArrayOf(bright * 0.2126f + red, bright * 0.7152f + green, bright * 0.0722f + blue, 0f, ink)
    return ColorMatrix(channel(colour, 0f, 0f) + channel(0f, colour, 0f) + channel(0f, 0f, colour) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
}

/** What fits and closes the map, under it: two quiet keys whose words stand on the map's own edges. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapKeys5(onShowAll: () -> Unit, onHide: () -> Unit) {
    FlowRow(Modifier.fillMaxWidth().cardReach(ButtonSize.Small.horizontalPadding).padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Button(stringResource(Res.string.rv5_places_show_all), onShowAll, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
        Button(stringResource(Res.string.rv5_places_hide_map), onHide, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
    }
}

/**
 * The map: OpenStreetMap tiles for what is in view only, loaded after a short pause while moving (no prefetch), with
 * the places' numbered pins. Drag to pan, pinch (or + and −) to zoom, a tap on a pin picks its place.
 */
@Composable
private fun PlacesMap5(places: Places5, chosen: Int?, focus: MapFocus5, height: Dp, onChoose: (Int) -> Unit) {
    val loader = LocalPlacesTiles5.current ?: remember {
        org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<Places5Tiles>()?.let { source ->
            val fetch: suspend (Int, Int, Int) -> ByteArray? = { z, x, y -> source.tile(z, x, y) }
            fetch
        }
    }
    val uris = LocalUriHandler.current
    val density = LocalDensity.current
    val night = Theme[colors][background].luminance() < 0.5f
    val tones = remember(night) { ColorFilter.colorMatrix(mapTones(night)) }
    val points = remember(places) { places.located.map { (i, p) -> Triple(i, MapCamera5.worldX(p.lon!!), MapCamera5.worldY(p.lat!!)) } }
    BoxWithConstraints(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(Theme[radii][radiusSmall])).background(Theme[colors][well])) {
        val w = with(density) { maxWidth.toPx() }.toDouble()
        val h = with(density) { maxHeight.toPx() }.toDouble()
        val pad = with(density) { 32.dp.toPx() }.toDouble()
        fun fitAll() = MapCamera5.fit(places.located.map { it.second.lat!! to it.second.lon!! }, w, h, pad)
        var camera by remember(places, w, h) { mutableStateOf(fitAll()) }
        LaunchedEffect(focus) {
            if (focus.seq == 0) return@LaunchedEffect
            val pin = focus.pin?.let { i -> points.firstOrNull { it.first == i } }
            camera = if (pin == null) fitAll() else MapCamera5(pin.second, pin.third, max(camera?.zoom ?: 0.0, 15.0))
        }
        val cam = camera ?: return@BoxWithConstraints
        val bitmaps = remember { mutableStateMapOf<String, ImageBitmap>() }
        val loading = remember { HashSet<String>() }
        val scope = rememberCoroutineScope()
        val tiles = cam.tiles(w, h)
        val keys = tiles.map { "${it.z}/${it.x}/${it.y}" }
        LaunchedEffect(keys, loader) {
            val load = loader ?: return@LaunchedEffect
            // Only what stays in view a moment is asked for: a fling across the world fetches nothing on its way.
            delay(250)
            if (bitmaps.size > MAX_BITMAPS) bitmaps.keys.filter { it !in keys }.forEach { bitmaps.remove(it) }
            tiles.forEach { t ->
                val k = "${t.z}/${t.x}/${t.y}"
                if (k in bitmaps || !loading.add(k)) return@forEach
                scope.launch {
                    try {
                        val bytes = load(t.z, t.x, t.y)
                        val bmp = bytes?.let { b -> withContext(Dispatchers.Default) { runCatching { decodeImageBitmap(b, 512) }.getOrNull() } }
                        if (bmp != null) bitmaps[k] = bmp
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    } finally {
                        loading.remove(k)
                    }
                }
            }
        }
        Canvas(
            Modifier.fillMaxSize().pointerInput(places) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val c = camera ?: return@detectTransformGestures
                    camera = c.zoomedBy(zoom.toDouble(), centroid.x.toDouble(), centroid.y.toDouble(), w, h).panned(pan.x.toDouble(), pan.y.toDouble())
                }
            },
        ) {
            tiles.forEach { t ->
                val bmp = bitmaps["${t.z}/${t.x}/${t.y}"] ?: return@forEach
                val edge = t.size.roundToInt() + 1
                drawImage(
                    bmp,
                    srcOffset = IntOffset.Zero, srcSize = IntSize(bmp.width, bmp.height),
                    dstOffset = IntOffset(t.left.roundToInt(), t.top.roundToInt()), dstSize = IntSize(edge, edge),
                    colorFilter = tones,
                )
            }
        }
        // Pins, the chosen one last so it sits on top.
        val pinPx = with(density) { PIN_SIZE.toPx() }
        points.sortedBy { it.first == chosen }.forEach { (index, wx, wy) ->
            val (sx, sy) = cam.toScreen(wx, wy, w, h)
            if (sx < -pinPx || sy < -pinPx || sx > w + pinPx || sy > h + pinPx) return@forEach
            val spoken = stringResource(Res.string.rv5_places_pin, index + 1, places.places[index].name)
            Box(
                // The tiles are drawn from the left in every language, and the pins stand on them.
                Modifier.align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset { IntOffset((sx - pinPx / 2).roundToInt(), (sy - pinPx / 2).roundToInt()) }
                    .size(PIN_SIZE).clip(CircleShape).handCursor()
                    .clickable(role = Role.Button) { onChoose(index) }
                    .semantics {
                        contentDescription = spoken
                        selected = index == chosen
                    },
                contentAlignment = Alignment.Center,
            ) { MapPin5(index + 1, chosen = index == chosen) }
            if (index == chosen) PinName5(places.places[index].name, sx.roundToInt(), sy.roundToInt())
        }
        val keyShape = RoundedCornerShape(Theme[radii][radiusFull])
        Column(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(keyShape).background(Theme[colors][surfaceElevated].fade(0.92f)).border(1.dp, softEdge(), keyShape)) {
            IconButton(Glyphs.Plus, stringResource(Res.string.rv5_map_zoom_in), onClick = { camera = cam.zoomedBy(2.0, w / 2, h / 2, w, h) }, iconSize = 18.dp)
            IconButton(Glyphs.Minus, stringResource(Res.string.rv5_map_zoom_out), onClick = { camera = cam.zoomedBy(0.5, w / 2, h / 2, w, h) }, iconSize = 18.dp)
        }
        // OpenStreetMap's licence asks for this credit on every map drawn from its tiles.
        Text(
            Places5Tiles.ATTRIBUTION,
            Modifier.align(Alignment.BottomEnd).background(Theme[colors][surfaceElevated].fade(0.92f), RoundedCornerShape(topStart = Theme[radii][radiusSmall]))
                .handCursor().clickable(role = Role.Button) { runCatching { uris.openUri(Places5Tiles.COPYRIGHT_URL) } }
                .padding(horizontal = 9.dp, vertical = 3.dp),
            style = Theme[typography][caption], color = Theme[colors][textSecondary], maxLines = 1,
        )
    }
}

/** A place on the map: a small moon with its number on it, and a ring round the chosen one. */
@Composable
private fun MapPin5(number: Int, chosen: Boolean) {
    val lit = Theme[colors][accent]
    val ground = Theme[colors][surfaceElevated]
    Box(
        Modifier.size(PIN_SIZE).drawBehind {
            val moon = 12.5.dp.toPx()
            val air = 2.dp.toPx()
            if (chosen) drawCircle(lit, moon + 2 * air)
            drawCircle(ground, moon + air)
            drawCircle(lit, moon)
        },
        contentAlignment = Alignment.Center,
    ) {
        Text("$number", style = Theme[typography][caption].copy(fontWeight = FontWeight.SemiBold), color = Theme[colors][onAccent], maxLines = 1)
    }
}

/** The chosen place's name at its pin, which stands at [x], [y]: under it where there is room, else over it, and never past the map's sides. */
@Composable
private fun PinName5(name: String, x: Int, y: Int) {
    Text(
        name,
        Modifier
            // The pin and the ledger's row both say it already.
            .clearAndSetSemantics {}
            .layout { measurable, constraints ->
                val side = 8.dp.roundToPx()
                val pin = (PIN_SIZE / 2 + 4.dp).roundToPx()
                val words = measurable.measure(Constraints(maxWidth = (constraints.maxWidth - 2 * side).coerceIn(0, PIN_NAME_MOST.roundToPx())))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val left = (x - words.width / 2).coerceIn(side, maxOf(side, constraints.maxWidth - side - words.width))
                    val under = y + pin
                    words.place(left, if (under + words.height <= constraints.maxHeight - side) under else y - pin - words.height)
                }
            }
            .background(Theme[colors][surfaceElevated], RoundedCornerShape(Theme[radii][radiusXSmall]))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        style = Theme[typography][label],
        color = Theme[colors][text],
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}
