package dev.hermeskotlin.wear

import androidx.annotation.DrawableRes
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture

/**
 * Luna's tile ([lunaTileLayout]): a moon, a line that says what waits or the first words of the last reply, and a key that
 * calls the phone's default target. Updated when a reply comes in ([WatchLink] asks for it), when the phone's chat list or
 * the rings change ([followForLunaTile]), and when the phone's accent changes.
 */
class AskTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val app = LunaWatch.of(this)
        val store = app.store
        val last = store.lastReply?.let(::spokenText)?.takeIf { it.isNotBlank() }
        val accent = store.accent.value
        val talk5 = WatchTalk5Prefs.of(this)
        val (approvals, questions) = ringCounts(app.rings.ringing.value.values)
        val model = LunaTileModel(
            counts = LunaTileCounts(LunaTileNotes(this).chatsToday(), approvals, questions),
            lastReply = last,
            fill = accent?.fill ?: TILE_LIGHT,
            onFill = accent?.onFill ?: TILE_ON_LIGHT,
            // The quick prompts the phone picked (B1-8, WatchQuickPrompts.kt); none by default.
            prompts = talk5.settings.value.prompts,
        )
        val layout = lunaTileLayout(this, model, call = lunaTileLaunch(this, "ask", call = true), open = lunaTileLaunch(this, "open", call = false),
            promptLaunch = { lunaTilePromptLaunch(this, it, talk5.promptToken) })
        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
            .build()
        return done(tile)
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        done(lunaTileResources())

    private fun <T : Any> done(value: T): ListenableFuture<T> = CallbackToFutureAdapter.getFuture { it.set(value) }

    internal companion object {
        const val RESOURCES_VERSION = "5"
        const val WAVE = "wave"
        const val KEY = "key"
        const val ECLIPSE = "eclipse"

        /** The image of the Moon in the phase [picture] of the [MoonPictures] shows. */
        fun moonId(picture: Int): String = "moon_$picture"

        /** The tile's images: the voice wave, the lit key it sits on, the Moon in all its phases and in eclipse. */
        fun lunaTileResources(): ResourceBuilders.Resources = ResourceBuilders.Resources.Builder()
            .setVersion(RESOURCES_VERSION)
            .image(WAVE, R.drawable.ic_wave)
            .image(KEY, R.drawable.tile_moon)
            .image(ECLIPSE, R.drawable.moon_eclipse)
            .apply { MoonPictures.forEachIndexed { index, picture -> image(moonId(index), picture) } }
            .build()

        private fun ResourceBuilders.Resources.Builder.image(id: String, @DrawableRes drawable: Int): ResourceBuilders.Resources.Builder = addIdToImageMapping(
            id,
            ResourceBuilders.ImageResource.Builder()
                .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(drawable).build())
                .build(),
        )
    }
}

/** The soft ring round the tile's key in an accent the phone sent: [fill] at a quarter strength, as its glow. */
internal fun softRing(fill: Int): Int = (fill and 0x00FFFFFF) or 0x40000000
