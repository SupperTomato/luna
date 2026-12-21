package dev.hermeskotlin.core.handsfree5

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.math.roundToInt

/*
 * The car's data (B3-7): what Android Auto's Car App Library reads of the car (CarInfo: make, model, year, speed, fuel
 * or battery level, range, odometer), each with the status the car gave it, for the car's Vehicle screen and the
 * `phone_vehicle` phone tool. Read only, and only while Luna's car screens are open in Android Auto.
 *
 * After SnotacusNexus/hermes-android-conduit @6e19f2b8 (MIT): car/CarVehicleTelemetry.kt (VehicleTelemetry, the
 * statuses, the display units); reimplemented apart from Android so the tool's answer is plain Kotlin.
 */

/** How the car answered for one value: CarValue's statuses, plus not yet heard from. */
enum class Vehicle5Status(val wire: String) {
    Ok("ok"),
    Unavailable("unavailable"),
    Unimplemented("not implemented"),
    Unknown("unknown"),
    NotReceived("not yet received"),
}

/** One value and its status; [value] is null unless [status] is [Vehicle5Status.Ok]. */
data class Vehicle5Value<T>(val value: T? = null, val status: Vehicle5Status = Vehicle5Status.NotReceived) {
    companion object {
        fun <T> of(value: T?, status: Vehicle5Status): Vehicle5Value<T> =
            if (status == Vehicle5Status.Ok && value != null) Vehicle5Value(value, status)
            else Vehicle5Value(null, if (status == Vehicle5Status.Ok) Vehicle5Status.Unknown else status)
    }
}

/** How the car shows distances and speeds. */
enum class Vehicle5Units { Metric, Imperial }

/** One reading of the car, as its listeners last reported it. */
data class Vehicle5Reading(
    val make: Vehicle5Value<String> = Vehicle5Value(),
    val model: Vehicle5Value<String> = Vehicle5Value(),
    val year: Vehicle5Value<Int> = Vehicle5Value(),
    /** Raw speed, metres per second. */
    val speedMps: Vehicle5Value<Float> = Vehicle5Value(),
    val fuelPercent: Vehicle5Value<Float> = Vehicle5Value(),
    val batteryPercent: Vehicle5Value<Float> = Vehicle5Value(),
    val energyLow: Vehicle5Value<Boolean> = Vehicle5Value(),
    val rangeMeters: Vehicle5Value<Float> = Vehicle5Value(),
    val odometerMeters: Vehicle5Value<Float> = Vehicle5Value(),
    /** What the car's own displays use: miles and mph, or kilometres and km/h. */
    val units: Vehicle5Units = Vehicle5Units.Metric,
    /** When the last value came, in ms since the epoch; 0 before any. */
    val updatedAt: Long = 0,
)

/**
 * The car's data now: [connected] while a Car App Library session runs in Android Auto (Luna's car screens open) and
 * the Car data tool is on; [reading] its last values, cleared when the session ends, so nothing stale is answered.
 */
object Vehicle5Live {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _reading = MutableStateFlow(Vehicle5Reading())
    val reading: StateFlow<Vehicle5Reading> = _reading.asStateFlow()

    fun connected(on: Boolean) {
        _connected.value = on
        if (!on) _reading.value = Vehicle5Reading()
    }

    fun update(change: (Vehicle5Reading) -> Vehicle5Reading) {
        if (_connected.value) _reading.update(change)
    }
}

/** "62 km/h", "38 mph": the speed in the car's own unit; null unless the car reported it. */
fun Vehicle5Reading.speedText(): String? = speedMps.value?.takeIf { it.isFinite() && it >= 0f }?.let { mps ->
    if (units == Vehicle5Units.Imperial) "${(mps * MPH_PER_MPS).roundToInt()} mph" else "${(mps * KMH_PER_MPS).roundToInt()} km/h"
}

/** "312 km", "194 mi": a distance in the car's own unit. */
fun Vehicle5Reading.distanceText(meters: Float?): String? = meters?.takeIf { it.isFinite() && it >= 0f }?.let {
    if (units == Vehicle5Units.Imperial) "${(it / METERS_PER_MILE).roundToInt()} mi" else "${(it / 1000f).roundToInt()} km"
}

/** "2024 Fixture Roadster": year, make and model, as far as the car said them. */
fun Vehicle5Reading.modelText(): String? =
    listOfNotNull(year.value?.takeIf { it > 0 }?.toString(), make.value?.takeIf { it.isNotBlank() }, model.value?.takeIf { it.isNotBlank() && it != make.value })
        .joinToString(" ").takeIf { it.isNotBlank() }

/**
 * What the `phone_vehicle` tool answers: each value with its status while [connected], else only that the car isn't
 * connected and why the agent gets nothing (no Android Auto session with Luna's car screens).
 */
fun vehicle5Answer(connected: Boolean, reading: Vehicle5Reading): JsonObject = buildJsonObject {
    put("connected", connected)
    if (!connected) {
        put("note", NOT_CONNECTED)
        return@buildJsonObject
    }
    put("units", if (reading.units == Vehicle5Units.Imperial) "imperial" else "metric")
    putJsonObject("model") {
        reading.make.value?.let { put("make", it) }
        reading.model.value?.let { put("name", it) }
        reading.year.value?.let { put("year", it) }
        put("status", listOf(reading.make.status, reading.model.status, reading.year.status).best().wire)
    }
    putJsonObject("speed") {
        reading.speedMps.value?.let { put("meters_per_second", it.round1()) }
        reading.speedText()?.let { put("shown", it) }
        put("status", reading.speedMps.status.wire)
    }
    putJsonObject("energy") {
        reading.fuelPercent.value?.let { put("fuel_percent", it.round1()) }
        reading.batteryPercent.value?.let { put("battery_percent", it.round1()) }
        reading.energyLow.value?.let { put("low", it) }
        put("status", listOf(reading.fuelPercent.status, reading.batteryPercent.status, reading.energyLow.status).best().wire)
    }
    putJsonObject("range") {
        reading.rangeMeters.value?.let { put("meters", it.roundToInt()) }
        reading.distanceText(reading.rangeMeters.value)?.let { put("shown", it) }
        put("status", reading.rangeMeters.status.wire)
    }
    putJsonObject("odometer") {
        reading.odometerMeters.value?.let { put("meters", it.roundToInt()) }
        reading.distanceText(reading.odometerMeters.value)?.let { put("shown", it) }
        put("status", reading.odometerMeters.status.wire)
    }
}

/** The best of several statuses for one group: ok if any is, else the most telling of the rest. */
private fun List<Vehicle5Status>.best(): Vehicle5Status = minByOrNull { it.ordinal } ?: Vehicle5Status.NotReceived

private fun Float.round1(): Double = (this * 10f).roundToInt() / 10.0

const val VEHICLE5_TOOL_NOT_CONNECTED =
    "The car isn't connected: car data comes only while the phone runs Luna's screens in Android Auto (open Luna on " +
        "the car's screen), with the Car data tool on."
private const val NOT_CONNECTED = VEHICLE5_TOOL_NOT_CONNECTED

private const val KMH_PER_MPS = 3.6f
private const val MPH_PER_MPS = 2.2369363f
private const val METERS_PER_MILE = 1609.344f
