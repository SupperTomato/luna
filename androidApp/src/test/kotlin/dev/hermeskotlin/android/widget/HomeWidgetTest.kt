package dev.hermeskotlin.android.widget

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.net.toUri
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.R
import dev.hermeskotlin.core.gateway.GatewayList
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class HomeWidgetTest {
    private val context = RuntimeEnvironment.getApplication()
    private val one = SavedGateway("https://one.example", name = "One")
    private val two = SavedGateway("https://two.example", name = "Two")
    private val three = SavedGateway("https://three.example", name = "Three")
    private val four = SavedGateway("https://four.example", name = "Four")

    /** The widget drawn for [list] at [heightDp], as a launcher shows it. */
    private fun drawn(list: GatewayList, heightDp: Float = 200f): View =
        HomeWidget.views(context, list, heightDp).apply(context, FrameLayout(context))

    private fun View.gateway(id: Int): TextView = findViewById(id)

    private fun shown(view: View, id: Int) = view.findViewById<View>(id).visibility == View.VISIBLE

    @Test
    fun theShortestWidgetKeepsItsActionsAndDropsTheRest() {
        // 70dp is the least a launcher may resize it to (home_widget_info.xml).
        assertEquals(WidgetFit(0, labels = false), widgetFit(70f, gateways = 2, fontScale = 1f))
        assertEquals(WidgetFit(0, labels = false), widgetFit(70f, gateways = 6, fontScale = 1f))
        assertEquals(WidgetFit(0, labels = false), widgetFit(70f, gateways = 6, fontScale = 2f))
    }

    @Test
    fun theLabelsGoBeforeARowOfGateways() {
        assertEquals(WidgetFit(1, labels = true), widgetFit(130f, gateways = 2, fontScale = 1f))
        assertEquals(WidgetFit(1, labels = false), widgetFit(110f, gateways = 2, fontScale = 1f))
        assertEquals(WidgetFit(2, labels = true), widgetFit(170f, gateways = 4, fontScale = 1f))
        assertEquals(WidgetFit(2, labels = false), widgetFit(150f, gateways = 4, fontScale = 1f))
        assertEquals(WidgetFit(1, labels = true), widgetFit(140f, gateways = 4, fontScale = 1f))
    }

    @Test
    fun largerTextTakesMoreRoom() {
        assertEquals(WidgetFit(2, labels = true), widgetFit(170f, gateways = 4, fontScale = 1f))
        assertEquals(WidgetFit(1, labels = true), widgetFit(170f, gateways = 4, fontScale = 2f))
    }

    @Test
    fun aShortWidgetShowsOnlyWhatFits() {
        val list = GatewayList(listOf(one, two, three, four), currentUrl = four.url, primaryUrl = one.url)
        val short = drawn(list, heightDp = 70f)
        assertEquals(false, shown(short, R.id.widget_gateways))
        assertEquals(false, shown(short, R.id.widget_new_chat_label))
        assertEquals(true, shown(short, R.id.widget_call))

        // One row: the gateway in use is still on it, with the moon of the one picked by its name, and it says so.
        val oneRow = drawn(list, heightDp = 140f)
        assertEquals(true, shown(oneRow, R.id.widget_gateways))
        assertEquals(false, shown(oneRow, R.id.widget_gateways_more))
        val inUse = oneRow.gateway(R.id.widget_gateway_2)
        assertEquals("Four", inUse.text.toString())
        assertEquals(context.getString(R.string.widget_gateway_in_use, "Four"), inUse.contentDescription)
        assertNotNull(inUse.compoundDrawablesRelative[0])
        val another = oneRow.gateway(R.id.widget_gateway_0)
        assertEquals(context.getString(R.string.widget_gateway_switch, "One"), another.contentDescription)
        assertNull(another.compoundDrawablesRelative[0])

        val full = drawn(list, heightDp = 170f)
        assertEquals(true, shown(full, R.id.widget_gateways_more))
        assertEquals(true, shown(full, R.id.widget_new_chat_label))
    }

    @Test
    fun theWidgetAsksInOneOfThreeForms() {
        // 70dp of words: over the keys with the height for it, on their line with the width for it, else a pencil.
        assertEquals(AskForm.Page, askForm(labels = true, widthDp = 180f, quietKeys = 3, askDp = 70f))
        assertEquals(AskForm.Line, askForm(labels = false, widthDp = 290f, quietKeys = 3, askDp = 70f))
        assertEquals(AskForm.Pencil, askForm(labels = false, widthDp = 289f, quietKeys = 3, askDp = 70f))
        // Camera and Photos turned off leave their room to the words.
        assertEquals(AskForm.Line, askForm(labels = false, widthDp = 194f, quietKeys = 1, askDp = 70f))
    }

    @Test
    fun aNewChatIsATapAwayInEveryForm() {
        val list = GatewayList(listOf(one), currentUrl = one.url, primaryUrl = one.url)
        val asks = listOf(R.id.widget_new_chat_label, R.id.widget_ask, R.id.widget_new_chat)
        for ((height, width) in listOf(200f to 360f, 70f to 400f, 70f to 180f)) {
            val view = HomeWidget.views(context, list, height, width).apply(context, FrameLayout(context))
            view.findViewById<View>(asks.single { shown(view, it) }).performClick()
            assertEquals("hermes://new-chat", shadowOf(context).nextStartedActivity.dataString)
            // The keys beside it are there in every form too.
            listOf(R.id.widget_dictate, R.id.ea3_widget_camera, R.id.ea3_widget_photos, R.id.widget_call).forEach { assertTrue(shown(view, it)) }
        }
    }

    @Test
    fun aGatewayDrawnBeforeAReorderStillSwitchesToTheOneItNames() {
        val before = drawn(GatewayList(listOf(one, two, three), currentUrl = three.url, primaryUrl = one.url))
        assertEquals("One", before.gateway(R.id.widget_gateway_0).text.toString())

        // Two becomes the primary and takes the first place; the launcher hasn't drawn the widget again yet.
        HomeWidget.views(context, GatewayList(listOf(one, two, three), currentUrl = three.url, primaryUrl = two.url), 200f)
        before.gateway(R.id.widget_gateway_0).performClick()

        val started = shadowOf(context).nextStartedActivity
        assertEquals(one.url, HomeWidget.gatewayAsked(started))
    }

    @Test
    fun aDeviceWithoutWidgetsDrawsNone() = runBlocking {
        shadowOf(context).removeSystemService(Context.APPWIDGET_SERVICE)

        HomeWidget.redraw(context, GatewayRepository(InMemoryKeyValueStore()))
    }

    @Test
    fun eachGatewayKeepsItsOwnTap() {
        val first = HomeWidget.gatewayIntent(context, one.url)
        assertTrue(first == HomeWidget.gatewayIntent(context, one.url))
        assertTrue(first != HomeWidget.gatewayIntent(context, two.url))
        assertEquals(one.url, HomeWidget.gatewayAsked(shadowOf(first).savedIntent))
    }

    @Test
    fun onlyTheWidgetsOwnTapAsksForAGateway() {
        val asked = shadowOf(HomeWidget.gatewayIntent(context, one.url)).savedIntent
        assertEquals(ComponentName(context, HomeWidget.SWITCH_ALIAS), asked.component)

        // The same address sent to the activity other apps can start asks for nothing.
        assertNull(HomeWidget.gatewayAsked(Intent(asked).setClass(context, LunaActivity::class.java)))
        assertNull(HomeWidget.gatewayAsked(Intent(Intent.ACTION_VIEW, asked.data)))
        assertNull(HomeWidget.gatewayAsked(Intent(Intent.ACTION_VIEW, "hermes://new-chat".toUri(), context, LunaActivity::class.java)))
    }
}
