package dev.hermeskotlin.android.handsfree5

import dev.hermeskotlin.core.handsfree5.Vehicle5Live
import dev.hermeskotlin.core.handsfree5.vehicle5Answer
import kotlinx.serialization.json.JsonElement

/**
 * `phone_vehicle` on Android (Tools3Runner calls this with one line): the car's data as Android Auto last reported it
 * (Vehicle5Car.kt in `full`), or that the car isn't connected. Read only; it takes no arguments and asks nothing. In
 * `foss`, with no Android Auto, the car is never connected.
 */
internal object Vehicle5Tool {
    fun run(): JsonElement = vehicle5Answer(Vehicle5Live.connected.value, Vehicle5Live.reading.value)
}
