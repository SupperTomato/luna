package dev.hermeskotlin.android.handsfree5

import androidx.car.app.CarContext
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarUnit
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.CarInfo
import androidx.car.app.hardware.info.EnergyLevel
import androidx.car.app.hardware.info.Mileage
import androidx.car.app.hardware.info.Model
import androidx.car.app.hardware.info.Speed
import androidx.core.content.ContextCompat
import dev.hermeskotlin.core.handsfree5.Vehicle5Live
import dev.hermeskotlin.core.handsfree5.Vehicle5Reading
import dev.hermeskotlin.core.handsfree5.Vehicle5Status
import dev.hermeskotlin.core.handsfree5.Vehicle5Units
import dev.hermeskotlin.core.handsfree5.Vehicle5Value
import java.util.concurrent.Executor

/*
 * The car's data in Android Auto (B3-7): CarInfo's model, speed, energy and mileage listeners feed [Vehicle5Live] while
 * a Car App Library session runs and the Car data tool is on; nothing is read otherwise, and the reading is cleared
 * when the session ends. On Android Auto the Car App Library reads these through `androidx.car.app:app-projected`.
 *
 * After SnotacusNexus/hermes-android-conduit @6e19f2b8 (MIT): car/CarVehicleTelemetry.kt.
 */

/** The car's own status for [value], as Luna names it. */
internal fun vehicle5Status(value: CarValue<*>?): Vehicle5Status = when (value?.status) {
    null -> Vehicle5Status.NotReceived
    CarValue.STATUS_SUCCESS -> Vehicle5Status.Ok
    CarValue.STATUS_UNAVAILABLE -> Vehicle5Status.Unavailable
    CarValue.STATUS_UNIMPLEMENTED -> Vehicle5Status.Unimplemented
    else -> Vehicle5Status.Unknown
}

internal fun <T> vehicle5Value(value: CarValue<T>?): Vehicle5Value<T> = Vehicle5Value.of(value?.value, vehicle5Status(value))

/** Miles where the car shows miles or mph; else kilometres. */
internal fun vehicle5Units(unit: CarValue<Int>?): Vehicle5Units? =
    unit?.takeIf { it.status == CarValue.STATUS_SUCCESS }?.value?.let {
        if (it == CarUnit.MILE || it == CarUnit.MILES_PER_HOUR) Vehicle5Units.Imperial else Vehicle5Units.Metric
    }

/** [Model] into [reading]. */
internal fun vehicle5WithModel(reading: Vehicle5Reading, model: Model?, at: Long) = reading.copy(
    make = vehicle5Value(model?.manufacturer),
    model = vehicle5Value(model?.name),
    year = vehicle5Value(model?.year),
    updatedAt = at,
)

/** [Speed] into [reading]: the raw speed, falling back to what the cluster shows. */
internal fun vehicle5WithSpeed(reading: Vehicle5Reading, speed: Speed?, at: Long): Vehicle5Reading {
    val raw = vehicle5Value(speed?.rawSpeedMetersPerSecond)
    val chosen = if (raw.value != null) raw else vehicle5Value(speed?.displaySpeedMetersPerSecond).takeIf { it.value != null } ?: raw
    return reading.copy(speedMps = chosen, units = vehicle5Units(speed?.speedDisplayUnit) ?: reading.units, updatedAt = at)
}

internal fun vehicle5WithEnergy(reading: Vehicle5Reading, energy: EnergyLevel?, at: Long) = reading.copy(
    fuelPercent = vehicle5Value(energy?.fuelPercent),
    batteryPercent = vehicle5Value(energy?.batteryPercent),
    energyLow = vehicle5Value(energy?.energyIsLow),
    rangeMeters = vehicle5Value(energy?.rangeRemainingMeters),
    units = vehicle5Units(energy?.distanceDisplayUnit) ?: reading.units,
    updatedAt = at,
)

internal fun vehicle5WithMileage(reading: Vehicle5Reading, mileage: Mileage?, at: Long) = reading.copy(
    odometerMeters = vehicle5Value(mileage?.odometerMeters),
    units = vehicle5Units(mileage?.distanceDisplayUnit) ?: reading.units,
    updatedAt = at,
)

/**
 * Registers CarInfo's listeners while started and feeds [Vehicle5Live]. A listener the host refuses (a missing car
 * permission, an older car) leaves its values at their status; nothing throws out of here.
 */
class Vehicle5CarReader(private val info: CarInfo, private val executor: Executor, private val now: () -> Long = System::currentTimeMillis) {
    private var started = false

    private val modelListener = OnCarDataAvailableListener<Model> { model -> Vehicle5Live.update { vehicle5WithModel(it, model, now()) } }
    private val speedListener = OnCarDataAvailableListener<Speed> { speed -> Vehicle5Live.update { vehicle5WithSpeed(it, speed, now()) } }
    private val energyListener = OnCarDataAvailableListener<EnergyLevel> { energy -> Vehicle5Live.update { vehicle5WithEnergy(it, energy, now()) } }
    private val mileageListener = OnCarDataAvailableListener<Mileage> { mileage -> Vehicle5Live.update { vehicle5WithMileage(it, mileage, now()) } }

    fun start() {
        if (started) return
        started = true
        Vehicle5Live.connected(true)
        runCatching { info.fetchModel(executor, modelListener) }
        runCatching { info.addSpeedListener(executor, speedListener) }
        runCatching { info.addEnergyLevelListener(executor, energyListener) }
        runCatching { info.addMileageListener(executor, mileageListener) }
    }

    /** The model again (it's fetched, not followed); the rest keep coming by themselves. */
    fun refresh() {
        if (started) runCatching { info.fetchModel(executor, modelListener) }
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { info.removeSpeedListener(speedListener) }
        runCatching { info.removeEnergyLevelListener(energyListener) }
        runCatching { info.removeMileageListener(mileageListener) }
        Vehicle5Live.connected(false)
    }

    companion object {
        /** The reader for [context]'s car, or null where the host has no car hardware (Car App API below 3). */
        fun of(context: CarContext): Vehicle5CarReader? = runCatching {
            if (context.carAppApiLevel < 3) return null
            Vehicle5CarReader(context.getCarService(CarHardwareManager::class.java).carInfo, ContextCompat.getMainExecutor(context))
        }.getOrNull()

        /** Android Auto's car data permissions (Car Hardware APIs: CarInfo on Android Auto). */
        val PERMISSIONS = listOf(
            "com.google.android.gms.permission.CAR_SPEED",
            "com.google.android.gms.permission.CAR_FUEL",
            "com.google.android.gms.permission.CAR_MILEAGE",
        )
    }
}
