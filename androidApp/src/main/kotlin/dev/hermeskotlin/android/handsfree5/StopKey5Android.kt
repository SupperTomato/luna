package dev.hermeskotlin.android.handsfree5

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dev.hermeskotlin.core.handsfree5.StopKey5Status
import dev.hermeskotlin.core.phonecontrol4.PhoneControl4Live
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.core.Koin

/**
 * Starts the stop key with the app (HermesApplication, one line): its service's component follows the switch, so while
 * it's off Android doesn't list it as an accessibility service at all.
 */
fun startStopKey5(app: Application, koin: Koin) {
    val settings = koin.get<SettingsStore>()
    val scope = koin.get<CoroutineScope>()
    scope.launch(Dispatchers.Default) {
        settings.settings.filterNotNull().map { it.handsfree5.stopKey }.distinctUntilChanged().collect { on ->
            stopKey5Enable(app, on)
        }
    }
}

internal fun stopKey5Enable(context: Context, on: Boolean) {
    val name = ComponentName(context, StopKey5Service::class.java)
    val state = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    if (context.packageManager.getComponentEnabledSetting(name) == state) return
    runCatching { context.packageManager.setComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP) }
}

/**
 * Whether volume-down belongs to the stop key now, so E Ink paging (eink4/EInk4Paging.kt) leaves it alone: the stop
 * key is on, its service runs, and a screen-control session runs. A page turn would swallow the press and its volume
 * change; this way the presses change the volume and count towards the stop. Volume-up still turns pages back, and
 * outside a session both keys turn pages as before.
 */
fun stopKey5KeepsVolumeDown(): Boolean =
    PhoneControl4Live.active.value && StopKey5Status.running.value && stopKey5On()
