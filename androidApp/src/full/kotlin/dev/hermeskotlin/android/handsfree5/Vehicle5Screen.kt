package dev.hermeskotlin.android.handsfree5

import android.content.pm.PackageManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Template
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.car4.car4Follow
import dev.hermeskotlin.android.car4.car4Row
import dev.hermeskotlin.core.handsfree5.Vehicle5Live
import dev.hermeskotlin.core.handsfree5.Vehicle5Reading
import dev.hermeskotlin.core.handsfree5.Vehicle5Status
import dev.hermeskotlin.core.handsfree5.Vehicle5Value
import dev.hermeskotlin.core.handsfree5.distanceText
import dev.hermeskotlin.core.handsfree5.modelText
import dev.hermeskotlin.core.handsfree5.speedText
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.enabledPhoneTools
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/** Whether Settings › Phone tools › Car data is on (with Phone tools itself). */
internal fun vehicle5ToolOn(): Boolean = runCatching {
    GlobalContext.getOrNull()?.getOrNull<SettingsStore>()?.settings?.value?.enabledPhoneTools()?.contains(PhoneTool.Vehicle) == true
}.getOrDefault(false)

/**
 * The car's data while Luna's car screens are open (AutoCallService's session calls [attach] with one line): read only
 * while the Car data tool is on, stopped when it's turned off or the session ends.
 */
object Vehicle5Session {
    fun attach(session: Session) {
        var reader: Vehicle5CarReader? = null
        fun stop() {
            reader?.stop()
            reader = null
        }
        session.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                val settings = GlobalContext.getOrNull()?.getOrNull<SettingsStore>() ?: return
                owner.lifecycleScope.launch {
                    settings.settings.filterNotNull().map { PhoneTool.Vehicle in it.enabledPhoneTools() }.distinctUntilChanged().collect { on ->
                        if (on && reader == null) reader = Vehicle5CarReader.of(session.carContext)?.also { it.start() }
                        if (!on) stop()
                    }
                }
            }

            override fun onDestroy(owner: LifecycleOwner) = stop()
        })
    }
}

/** The car's Vehicle screen: model, speed, fuel or battery, range and odometer, or why each isn't there. */
class Vehicle5Screen(carContext: CarContext) : Screen(carContext) {
    init {
        car4Follow(this, Vehicle5Live.reading.map { it.copy(updatedAt = 0) })
        car4Follow(this, Vehicle5Live.connected)
    }

    @Suppress("DEPRECATION") // setTitle / setHeaderAction: the header Car App API level 1 hosts have.
    override fun onGetTemplate(): Template {
        val c = carContext
        val pane = Pane.Builder()
        val reading = Vehicle5Live.reading.value
        if (!Vehicle5Live.connected.value) {
            pane.addRow(car4Row(c.getString(R.string.vehicle5_not_reading), c.getString(R.string.vehicle5_not_reading_detail)))
        } else {
            for ((title, detail) in vehicle5Rows(c, reading)) pane.addRow(car4Row(title, detail))
        }
        if (missingPermissions(c).isNotEmpty()) {
            pane.addAction(Action.Builder().setTitle(c.getString(R.string.vehicle5_allow)).setOnClickListener {
                runCatching { c.requestPermissions(missingPermissions(c)) { _, _ -> invalidate() } }
            }.build())
        }
        return PaneTemplate.Builder(pane.build()).setTitle(c.getString(R.string.vehicle5_title)).setHeaderAction(Action.BACK).build()
    }

    private fun missingPermissions(c: CarContext): List<String> =
        Vehicle5CarReader.PERMISSIONS.filter { ContextCompat.checkSelfPermission(c, it) != PackageManager.PERMISSION_GRANTED }
}

/** The Vehicle screen's rows (at most four, a pane's limit while driving): title and what the car said. */
internal fun vehicle5Rows(c: CarContext, r: Vehicle5Reading): List<Pair<String, String>> {
    fun status(s: Vehicle5Status) = c.getString(
        when (s) {
            Vehicle5Status.Ok, Vehicle5Status.Unknown -> R.string.vehicle5_status_unknown
            Vehicle5Status.Unavailable -> R.string.vehicle5_status_unavailable
            Vehicle5Status.Unimplemented -> R.string.vehicle5_status_unimplemented
            Vehicle5Status.NotReceived -> R.string.vehicle5_status_waiting
        },
    )
    fun shown(text: String?, value: Vehicle5Value<*>) = text ?: status(value.status)
    val energy = listOfNotNull(
        r.fuelPercent.value?.let { c.getString(R.string.vehicle5_fuel, it.toInt()) },
        r.batteryPercent.value?.let { c.getString(R.string.vehicle5_battery, it.toInt()) },
        r.distanceText(r.rangeMeters.value)?.let { c.getString(R.string.vehicle5_range, it) },
        if (r.energyLow.value == true) c.getString(R.string.vehicle5_low) else null,
    ).joinToString(" · ").ifBlank { null }
    return listOf(
        c.getString(R.string.vehicle5_model) to shown(r.modelText(), r.make.takeIf { it.value != null } ?: r.model),
        c.getString(R.string.vehicle5_speed) to shown(r.speedText(), r.speedMps),
        c.getString(R.string.vehicle5_energy) to shown(energy, r.fuelPercent.takeIf { it.value != null } ?: r.batteryPercent),
        c.getString(R.string.vehicle5_odometer) to shown(r.distanceText(r.odometerMeters.value), r.odometerMeters),
    )
}
