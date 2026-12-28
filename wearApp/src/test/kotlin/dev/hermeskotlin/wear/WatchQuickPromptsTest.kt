package dev.hermeskotlin.wear

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.tiles.renderer.TileRenderer
import dev.hermeskotlin.wearlink.WatchQuickPrompt
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * B1-8's quick prompts on the watch: the tap's check, how many of them the tile takes, and the tile drawn with three long
 * prompts on a small round screen (192dp, the smallest Wear OS round size), written to
 * `wearApp/build/magpie-snapshots/luna-wear-tile-prompts*.png` with the bezel masked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatchQuickPromptsTest {
    private val prompts = listOf(
        WatchQuickPrompt("plan", "Plan my evening around the concert and dinner", "Plan my evening around the fixture.example concert."),
        WatchQuickPrompt("weather", "What's the weather for the walk later", "What's the weather for my walk this afternoon?"),
        WatchQuickPrompt("todo", "Add milk and bread to the shopping list", "Add milk and bread to the shopping list."),
        WatchQuickPrompt("extra", "A fourth one", "Only on the watch's screen."),
    )

    @Test
    fun aTileTapSendsOnlyAPickedPromptWithTheTilesToken() {
        assertEquals("weather", watchQuickPromptFor("weather", "t-1", "t-1", prompts)?.id)
        assertNull(watchQuickPromptFor("weather", "forged", "t-1", prompts))
        assertNull(watchQuickPromptFor("weather", null, "t-1", prompts))
        assertNull(watchQuickPromptFor("gone", "t-1", "t-1", prompts))
        assertNull(watchQuickPromptFor(null, "t-1", "t-1", prompts))
    }

    @Test
    fun theTileTakesThreePromptsOrTwoUnderItsLine() {
        assertEquals(0, lunaTilePromptCount(counts = false, prompts = 0))
        assertEquals(3, lunaTilePromptCount(counts = false, prompts = 4))
        assertEquals(2, lunaTilePromptCount(counts = true, prompts = 4))
        assertEquals(1, lunaTilePromptCount(counts = true, prompts = 1))
        // On keys of two lines one fewer, and the first in any case.
        assertEquals(2, lunaTilePromptCount(counts = false, prompts = 4, tall = true))
        assertEquals(1, lunaTilePromptCount(counts = true, prompts = 4, tall = true))
        assertEquals(0, lunaTilePromptCount(counts = true, prompts = 0, tall = true))
    }

    @Test
    fun onlyPromptsTooLongForOneLineTakeTallKeys() {
        val context = RuntimeEnvironment.getApplication()
        val short = listOf(WatchQuickPrompt("a", "Morning brief", "Brief me."), WatchQuickPrompt("b", "Weather", "Weather?"), WatchQuickPrompt("c", "Plan my day", "Plan."))
        assertEquals(false, lunaTilePromptsTall(context, short, row = 0))
        assertEquals(true, lunaTilePromptsTall(context, prompts.take(3), row = 0))
    }

    @Test
    fun withoutPromptsTheTileIsAsBefore() {
        // No prompts picked: the tile with a prompt launcher draws pixel for pixel as the tile without one.
        val counts = LunaTileCounts(chatsToday = 2)
        val plain = draw(null, counts, emptyList(), withLauncher = false)
        val unused = draw(null, counts, emptyList(), withLauncher = true)
        val a = IntArray(plain.width * plain.height).also { plain.getPixels(it, 0, plain.width, 0, 0, plain.width, plain.height) }
        val b = IntArray(unused.width * unused.height).also { unused.getPixels(it, 0, unused.width, 0, 0, unused.width, unused.height) }
        assertTrue(a.contentEquals(b))
    }

    @Test
    fun theTileWithThreeLongPromptsOnASmallRoundScreen() {
        draw("tile-prompts", LunaTileCounts(), prompts)
        draw("tile-prompts-counts", LunaTileCounts(chatsToday = 3, approvals = 1), prompts)
        draw("tile-prompts-short", LunaTileCounts(), listOf("Morning brief", "Weather", "Plan my day").map { WatchQuickPrompt(it, it, it) })
    }

    @Test
    fun theTileWithoutPromptsStaysOnTheSmallRoundScreenToo() {
        draw("tile-small", LunaTileCounts(chatsToday = 3, approvals = 1), emptyList())
    }

    private fun draw(name: String?, counts: LunaTileCounts, prompts: List<WatchQuickPrompt>, withLauncher: Boolean = true): Bitmap {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app.packageName, ComponentActivity::class.java.name))
        val context = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val model = LunaTileModel(counts, lastReply = null, moon = 6, prompts = prompts)
        val launcher: ((WatchQuickPrompt) -> ModifiersBuilders.Clickable)? = if (withLauncher) ({ lunaTilePromptLaunch(context, it, "t-1") }) else null
        val element = lunaTileLayout(context, model, lunaTileLaunch(context, "ask", true), lunaTileLaunch(context, "open", false), promptLaunch = launcher)
        val layout = LayoutElementBuilders.Layout.Builder().setRoot(element).build()
        val parent = FrameLayout(context)
        val size = (192 * context.resources.displayMetrics.density).toInt()
        val renderer = TileRenderer(context, { it.run() }, {})
        val future = renderer.inflateAsync(layout, AskTileService.lunaTileResources(), parent)
        ShadowLooper.idleMainLooper()
        future.get(10, TimeUnit.SECONDS)
        parent.setBackgroundColor(android.graphics.Color.BLACK)
        parent.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, size, size)
        ShadowLooper.idleMainLooper()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        parent.draw(Canvas(bitmap))
        // What lies outside the round screen isn't seen on the watch: nothing drawn may fall there.
        assertTrue(inkOutsideCircle(bitmap) == 0, "$name: drawn past the round screen's edge")
        val round = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(round).apply {
            drawBitmap(bitmap, 0f, 0f, null)
            val mask = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            Canvas(mask).drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG))
            drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        }
        if (name != null) {
            val dir = File("build/magpie-snapshots").apply { mkdirs() }
            File(dir, "luna-wear-$name.png").outputStream().use { round.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return bitmap
    }

    /** Pixels lighter than the black ground outside a circle inset 2 px from the edge. */
    private fun inkOutsideCircle(bitmap: Bitmap): Int {
        val r = bitmap.width / 2f - 2
        val c = bitmap.width / 2f
        var n = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            val dx = x + 0.5f - c
            val dy = y + 0.5f - c
            if (dx * dx + dy * dy <= r * r) continue
            val p = bitmap.getPixel(x, y)
            if (android.graphics.Color.red(p) + android.graphics.Color.green(p) + android.graphics.Color.blue(p) > 60) n++
        }
        return n
    }
}
