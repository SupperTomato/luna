package dev.hermeskotlin.android.handsfree5

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.view.KeyEvent
import dev.hermeskotlin.android.R
import dev.hermeskotlin.core.handsfree5.StopKey5Status
import dev.hermeskotlin.core.phonecontrol4.PhoneControl4Live
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class StopKey5AndroidTest {
    private val context = RuntimeEnvironment.getApplication()
    private val android = "http://schemas.android.com/apk/res/android"

    @After
    fun tearDown() {
        PhoneControl4Live.active.value = false
        StopKey5Status.running(false)
    }

    @Test
    fun theServiceIsDisabledUntilItsSwitchAndOnlyTheSystemMayBindIt() {
        val pm = context.packageManager
        val name = ComponentName(context, StopKey5Service::class.java)
        val info = pm.getServiceInfo(name, PackageManager.MATCH_DISABLED_COMPONENTS)
        assertFalse(info.enabled)
        assertFalse(info.exported)
        assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", info.permission)
        stopKey5Enable(context, true)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(name))
        stopKey5Enable(context, false)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(name))
    }

    @Test
    fun itCanOnlyFilterKeysNeverReadTheScreenAndIsNotTheScreenControlService() {
        val attrs = rootAttributes(R.xml.stopkey5_service, "accessibility-service")
        assertEquals("true", attrs["canRequestFilterKeyEvents"])
        assertEquals("false", attrs["canRetrieveWindowContent"])
        assertFalse(attrs.containsKey("accessibilityEventTypes"))
        assertFalse(attrs.containsKey("canPerformGestures"))
        // Its own service and its own config, never a flag on screen control's or the talk key's.
        assertTrue(R.xml.stopkey5_service != R.xml.sc_talk_key)
        val manifest = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SERVICES or PackageManager.MATCH_DISABLED_COMPONENTS)
        assertEquals(1, manifest.services!!.count { it.name.endsWith(".handsfree5.StopKey5Service") })
    }

    @Test
    fun itNeverTakesAKeyAndWithoutASessionNothingTrips() {
        val service = Robolectric.setupService(StopKey5Service::class.java)
        for (at in listOf(100L, 300L, 500L)) {
            assertFalse(service.onKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN, 0)))
            assertFalse(service.onKeyEvent(KeyEvent(at, at + 40, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_DOWN, 0)))
        }
        assertEquals(0, StopKey5Status.trips.value)
    }

    @Test
    fun eInkPagingKeepsVolumeDownOutsideASessionOrWithTheKeyOff() {
        // No Koin settings here: the switch reads as off, so paging keeps both keys.
        PhoneControl4Live.active.value = true
        StopKey5Status.running(true)
        assertFalse(stopKey5KeepsVolumeDown())
        PhoneControl4Live.active.value = false
        assertFalse(stopKey5KeepsVolumeDown())
    }

    private fun rootAttributes(id: Int, root: String): Map<String, String> {
        val parser = context.resources.getXml(id)
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == root) {
                return (0 until parser.attributeCount)
                    .filter { parser.getAttributeNamespace(it) == android || parser.getAttributeNamespace(it).isNullOrEmpty() }
                    .associate { parser.getAttributeName(it) to parser.getAttributeValue(it) }
            }
        }
        error("no <$root> in the resource")
    }
}
