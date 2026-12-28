package dev.hermeskotlin.android.notify

import android.app.Application
import dev.hermeskotlin.android.widget.WidgetPhase
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.designsystem.components.LunaWorld
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The worlds and moons of notifications and widgets, drawn without Compose. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class WorldIconsTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun aBotStandsInTheLightItHasInTheApp() {
        // The light is a part of the same number the design system picks the world with: the two mustn't come apart.
        for (seed in listOf("", "a", "scout", "atlas", "Größe", "旅行", "a-much-longer-profile-name-42")) {
            assertEquals(seed, LunaWorld.of(seed), LunaWorld.entries[(WorldIcons.mixed(seed) % LunaWorld.entries.size.toUInt()).toInt()])
        }
    }

    @Test
    fun everyPictureIsAsLargeAsAskedFor() {
        val world = WorldIcons.world(context, "scout", size = 120)
        assertEquals(120, world.width)
        assertEquals(96, WorldIcons.moon(context, size = 96).height)
        assertEquals(192, WorldIcons.eclipse(context).width)
        assertEquals(64, WorldIcons.outline("scout", size = 64).width)
        for (mark in WidgetPhase.entries) assertEquals(144, WorldIcons.marked(context, world, mark, size = 144).width)
        for (count in 1..4) assertEquals(192, WorldIcons.orbit(context, List(count) { world }).width)
    }

    @Test
    fun aBotsFaceIsMadeWithoutAPicture() {
        val bot = Bot("scout")
        assertEquals(192, BotIcons.face(context, bot, picture = null).width)
        assertEquals("bot:scout", BotShortcuts.person(context, bot, picture = null).key)
    }
}
