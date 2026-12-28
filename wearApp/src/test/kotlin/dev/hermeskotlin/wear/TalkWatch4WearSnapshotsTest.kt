package dev.hermeskotlin.wear

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertTrue

/**
 * The watch's Settings row for the wake phrase out of view (talkwatch4), drawn as LunaWearSnapshotsTest draws Luna's
 * watch screens: on, and (disabled) on a watch without on-device recognition. Written to
 * `wearApp/build/magpie-snapshots/luna-wear-talkwatch4-wake.png`, the bezel masked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w227dp-h227dp-round-watch-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TalkWatch4WearSnapshotsTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterHostActivity()).around(composeRule)

    @Test
    fun theWakeRows() {
        composeRule.setContent {
            LunaWatchTheme(null) {
                AppScaffold(timeText = { WatchClock(PhoneState.Ready, "10:09") }) {
                    LunaWatchList(rememberTransformingLazyColumnState(), spacing = 0.dp) {
                        item { WatchWakeBackgroundSwitch(on = true, available = true) {} }
                        item { WatchWakeBackgroundSwitch(on = false, available = false) {} }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No on-device speech").assertIsDisplayed()
        val view = composeRule.activity.window.decorView.composeView() ?: error("no compose view")
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val round = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(round).apply {
            drawBitmap(bitmap, 0f, 0f, null)
            val mask = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            Canvas(mask).drawCircle(bitmap.width / 2f, bitmap.height / 2f, bitmap.width / 2f, Paint(Paint.ANTI_ALIAS_FLAG))
            drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        }
        val file = File(File("build/magpie-snapshots").apply { mkdirs() }, "luna-wear-talkwatch4-wake.png")
        file.outputStream().use { round.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(file.length() > 0)
    }
}

private fun View.composeView(): View? {
    if (javaClass.name == "androidx.compose.ui.platform.AndroidComposeView") return this
    val group = this as? ViewGroup ?: return null
    for (index in 0 until group.childCount) group.getChildAt(index).composeView()?.let { return it }
    return null
}
