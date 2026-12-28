package dev.hermeskotlin.android.widget

import android.app.Application
import android.content.res.Configuration
import android.graphics.Color
import dev.hermeskotlin.android.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ObsidianWidgetTest {
    @Test fun homeWidgetMatchesTheLaunchCanvasAndKeepsChipsDistinct() {
        val app = RuntimeEnvironment.getApplication()
        for (night in listOf(true, false)) {
            val config = Configuration(app.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            }
            val context = app.createConfigurationContext(config)
            val ground = context.getColor(R.color.widget_surface)
            assertEquals(if (night) Color.BLACK else Color.rgb(236, 237, 239), ground)
            assertEquals(ground, context.getColor(R.color.window_background))
            assertEquals(ground, context.getColor(R.color.luna_splash_background))
            val chip = context.getColor(R.color.widget_chip)
            assertTrue(ground != chip)
            val ink = Color.luminance(context.getColor(R.color.widget_text))
            for (paper in listOf(ground, chip)) {
                val level = Color.luminance(paper)
                assertTrue((maxOf(level, ink) + .05f) / (minOf(level, ink) + .05f) >= 4.5f)
            }
        }
    }
}
