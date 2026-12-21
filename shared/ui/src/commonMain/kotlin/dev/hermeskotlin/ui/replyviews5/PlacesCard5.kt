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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Map
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Navigation
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.ZoomIn
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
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
import dev.hermeskotlin.designsystem.components.ReplyFenceRenderer
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.decodeImageBitmap
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.replycards.FenceCardFrame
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
        FenceCardFrame(places.title.ifEmpty { stringResource(Res.string.rv5_places_title) }, Lucide.MapPin, fence.code, fence.language, fence.style) {
            PlacesCardBody5(places)
        }
    }
}

/**
 * Places to go: the list at once (each with its number, area, category and cost; a tap opens its why, what to do,
 * directions, website and Open in maps), and Show map, which alone loads the map from OpenStreetMap, saying so beside
 * it. Places without coordinates are listed without a pin: no address is looked up anywhere.
 */
@Composable
internal fun PlacesCardBody5(places: Places5, startWithMap: Boolean = false) {
    val mapOn = LocalAppSettings.current.replyViews5.placesMap
    val located = remember(places) { places.located }
    var showMap by rememberSaveable(places) { mutableStateOf(startWithMap) }
    var selected by rememberSaveable(places) { mutableStateOf<Int?>(null) }
    // Asked of the map to move: fit every pin, or one pin up close. Bumped so the same request repeats.
    var focus by remember(places) { mutableStateOf(MapFocus5(null, 0)) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (mapOn && located.isNotEmpty()) {
            if (showMap) {
                PlacesMap5(places, selected, focus, onSelect = { selected = it })
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(stringResource(Res.string.rv5_places_show_all), onClick = { focus = MapFocus5(null, focus.seq + 1) }, variant = ButtonVariant.Ghost, size = ButtonSize.Small, leadingIcon = Lucide.Maximize2)
                    val pin = selected?.takeIf { places.places.getOrNull(it)?.located == true }
                    if (pin != null) Button(stringResource(Res.string.rv5_places_zoom_pin), onClick = { focus = MapFocus5(pin, focus.seq + 1) }, variant = ButtonVariant.Ghost, size = ButtonSize.Small, leadingIcon = Lucide.ZoomIn)
                    Box(Modifier.weight(1f))
                    Button(stringResource(Res.string.rv5_places_hide_map), onClick = { showMap = false }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(stringResource(Res.string.rv5_places_show_map), onClick = { showMap = true }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Lucide.Map)
                    Text(
                        stringResource(Res.string.rv5_places_map_note), Modifier.weight(1f),
                        style = Theme[typography][caption], color = Theme[colors][textTertiary],
                    )
                }
            }
            val unplaced = places.places.size - located.size
            if (showMap && unplaced > 0) Text(stringResource(Res.string.rv5_places_unplaced), style = Theme[typography][caption], color = Theme[colors][textTertiary])
        }
        places.places.forEachIndexed { index, place ->
            key(index) {
                PlaceRow5(index, place, open = selected == index) { selected = if (selected == index) null else index }
            }
        }
    }
}

private data class MapFocus5(val pin: Int?, val seq: Int)

@Composable
private fun PinBadge5(number: Int, located: Boolean, chosen: Boolean, size: Int = 22, onMap: Boolean = false) {
    // On the map a pin is solid, ringed in the page's ground, so it reads on any tile; the chosen one inverts.
    val fill = when {
        onMap && chosen -> Theme[colors][inverse]
        chosen || onMap -> Theme[colors][accent]
        located -> Theme[colors][accentSoft]
        else -> Theme[colors][surface2]
    }
    val ink = when {
        onMap && chosen -> Theme[colors][onInverse]
        chosen || onMap -> Theme[colors][onAccent]
        located -> Theme[colors][accentText]
        else -> Theme[colors][textTertiary]
    }
    val ring = when {
        onMap && chosen -> Theme[colors][accent]
        onMap -> Theme[colors][background]
        chosen -> Theme[colors][onAccent].fade(0.6f)
        else -> Theme[colors][stroke]
    }
    Box(
        Modifier.size(size.dp).background(ring, CircleShape).padding(if (onMap) 2.dp else 0.dp).background(fill, CircleShape)
            .border(if (onMap) 0.dp else 1.dp, if (onMap) fill else ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(number.toString(), style = Theme[typography][caption].copy(fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PlaceRow5(index: Int, place: Place5, open: Boolean, onToggle: () -> Unit) {
    val uris = LocalUriHandler.current
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .then(if (open) Modifier.background(Theme[colors][surface2].fade(0.6f), shape) else Modifier)
            .handCursor().clickable(role = Role.Button, onClick = onToggle).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PinBadge5(index + 1, place.located, chosen = open)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(place.name, Modifier.weight(1f, fill = false), style = Theme[typography][label], color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (place.cost.isNotEmpty()) Text(place.cost, style = Theme[typography][caption], color = Theme[colors][textSecondary], maxLines = 1)
                }
                val line = listOf(place.category, place.area).filter { it.isNotEmpty() }.joinToString(" · ")
                if (line.isNotEmpty()) Text(line, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!open && place.why.isNotEmpty()) Text(place.why, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (open) {
            Column(Modifier.padding(start = 32.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PlaceFact5(stringResource(Res.string.rv5_places_why), place.why)
                PlaceFact5(stringResource(Res.string.rv5_places_do), place.todo)
                PlaceFact5(stringResource(Res.string.rv5_places_cost), place.cost)
                PlaceFact5(stringResource(Res.string.rv5_places_directions), place.directions)
                if (place.address.isNotEmpty()) Text(place.address, style = Theme[typography][caption], color = Theme[colors][textSecondary])
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        stringResource(Res.string.rv5_places_open_maps), onClick = { openInMaps5(place) { runCatching { uris.openUri(it) } } },
                        variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Lucide.Navigation,
                    )
                    if (place.website.isNotEmpty()) Button(
                        stringResource(Res.string.rv5_places_website), onClick = { runCatching { uris.openUri(place.website) } },
                        variant = ButtonVariant.Ghost, size = ButtonSize.Small, leadingIcon = Lucide.ExternalLink,
                    )
                }
            }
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
private fun PlaceFact5(heading: String, value: String) {
    if (value.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(heading, style = Theme[typography][caption].copy(fontWeight = FontWeight.Medium), color = Theme[colors][textTertiary])
        Text(value, style = Theme[typography][bodySmall], color = Theme[colors][text])
    }
}

private const val MAP_HEIGHT_DP = 240
private const val MAX_BITMAPS = 160

/**
 * The map: OpenStreetMap tiles for what is in view only, loaded after a short pause while moving (no prefetch), with
 * the places' numbered pins. Drag to pan, pinch (or + and −) to zoom, a tap on a pin picks its place.
 */
@Composable
private fun PlacesMap5(places: Places5, selected: Int?, focus: MapFocus5, onSelect: (Int) -> Unit) {
    val loader = LocalPlacesTiles5.current ?: remember {
        org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<Places5Tiles>()?.let { source ->
            val fetch: suspend (Int, Int, Int) -> ByteArray? = { z, x, y -> source.tile(z, x, y) }
            fetch
        }
    }
    val uris = LocalUriHandler.current
    val density = LocalDensity.current
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val points = remember(places) { places.located.map { (i, p) -> Triple(i, MapCamera5.worldX(p.lon!!), MapCamera5.worldY(p.lat!!)) } }
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(MAP_HEIGHT_DP.dp).clip(shape).border(1.dp, Theme[colors][stroke], shape).background(Theme[colors][well], shape),
    ) {
        val w = with(density) { maxWidth.toPx() }.toDouble()
        val h = with(density) { maxHeight.toPx() }.toDouble()
        val pad = with(density) { 28.dp.toPx() }.toDouble()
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
                )
            }
        }
        // Pins, the chosen one last so it sits on top.
        val pinPx = with(density) { 30.dp.toPx() }
        points.sortedBy { it.first == selected }.forEach { (index, wx, wy) ->
            val (sx, sy) = cam.toScreen(wx, wy, w, h)
            if (sx < -pinPx || sy < -pinPx || sx > w + pinPx || sy > h + pinPx) return@forEach
            val label = stringResource(Res.string.rv5_places_pin, index + 1, places.places[index].name)
            Box(
                Modifier.offset { IntOffset((sx - pinPx / 2).roundToInt(), (sy - pinPx / 2).roundToInt()) }
                    .size(30.dp).clip(CircleShape).handCursor()
                    .clickable(role = Role.Button) { onSelect(index) }.semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) { PinBadge5(index + 1, located = true, chosen = index == selected, size = 26, onMap = true) }
        }
        Column(Modifier.align(Alignment.TopEnd).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val button = Modifier.background(Theme[colors][background], CircleShape).border(1.dp, Theme[colors][strokeStrong], CircleShape)
            Box(button) {
                IconButton(Lucide.Plus, stringResource(Res.string.rv5_map_zoom_in), onClick = { camera = cam.zoomedBy(2.0, w / 2, h / 2, w, h) })
            }
            Box(button) {
                IconButton(Lucide.Minus, stringResource(Res.string.rv5_map_zoom_out), onClick = { camera = cam.zoomedBy(0.5, w / 2, h / 2, w, h) })
            }
        }
        // OpenStreetMap's licence asks for this credit on every map drawn from its tiles.
        Text(
            Places5Tiles.ATTRIBUTION,
            Modifier.align(Alignment.BottomEnd).background(Theme[colors][background].fade(0.9f), RoundedCornerShape(topStart = Theme[radii][radiusSmall]))
                .handCursor().clickable(role = Role.Button) { runCatching { uris.openUri(Places5Tiles.COPYRIGHT_URL) } }
                .heightIn(min = 16.dp).padding(horizontal = 6.dp, vertical = 2.dp),
            style = Theme[typography][caption], color = Theme[colors][textSecondary], maxLines = 1,
        )
    }
}
