package dev.hermeskotlin.core.handsfree5

import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.tools3.PhoneTools3
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Vehicle5Test {
    @AfterTest
    fun disconnect() = Vehicle5Live.connected(false)

    private val reading = Vehicle5Reading(
        make = Vehicle5Value("Fixture", Vehicle5Status.Ok),
        model = Vehicle5Value("Roadster", Vehicle5Status.Ok),
        year = Vehicle5Value(2024, Vehicle5Status.Ok),
        speedMps = Vehicle5Value(13.9f, Vehicle5Status.Ok),
        batteryPercent = Vehicle5Value(62.4f, Vehicle5Status.Ok),
        fuelPercent = Vehicle5Value(null, Vehicle5Status.Unimplemented),
        energyLow = Vehicle5Value(false, Vehicle5Status.Ok),
        rangeMeters = Vehicle5Value(312_400f, Vehicle5Status.Ok),
        odometerMeters = Vehicle5Value(null, Vehicle5Status.Unavailable),
        updatedAt = 5,
    )

    @Test
    fun outsideTheCarTheToolSaysSoAndGivesNoValues() {
        val answer = vehicle5Answer(connected = false, reading = reading)
        assertFalse(answer["connected"]!!.jsonPrimitive.boolean)
        assertTrue(answer["note"]!!.jsonPrimitive.content.contains("Android Auto"))
        assertEquals(setOf("connected", "note"), answer.keys)
    }

    @Test
    fun inTheCarEachValueComesWithItsStatus() {
        val answer = vehicle5Answer(connected = true, reading = reading)
        val model = answer["model"]!!.jsonObject
        assertEquals("Fixture", model["make"]!!.jsonPrimitive.content)
        assertEquals(2024, model["year"]!!.jsonPrimitive.int)
        assertEquals("ok", model.status())
        val speed = answer["speed"]!!.jsonObject
        assertEquals("50 km/h", speed["shown"]!!.jsonPrimitive.content)
        val energy = answer["energy"]!!.jsonObject
        assertEquals("62.4", energy["battery_percent"]!!.jsonPrimitive.content)
        assertNull(energy["fuel_percent"])
        assertEquals("ok", energy.status())
        assertEquals("312 km", answer["range"]!!.jsonObject["shown"]!!.jsonPrimitive.content)
        val odometer = answer["odometer"]!!.jsonObject
        assertNull(odometer["meters"])
        assertEquals("unavailable", odometer.status())
    }

    @Test
    fun milesWhereTheCarShowsMiles() {
        val imperial = reading.copy(units = Vehicle5Units.Imperial)
        assertEquals("31 mph", imperial.speedText())
        assertEquals("194 mi", imperial.distanceText(imperial.rangeMeters.value))
        assertEquals("imperial", vehicle5Answer(true, imperial)["units"]!!.jsonPrimitive.content)
        assertEquals("2024 Fixture Roadster", reading.modelText())
    }

    @Test
    fun anOkWithoutAValueIsUnknownAndNothingIsHeardYet() {
        assertEquals(Vehicle5Value<Float>(null, Vehicle5Status.Unknown), Vehicle5Value.of<Float>(null, Vehicle5Status.Ok))
        assertEquals("not yet received", vehicle5Answer(true, Vehicle5Reading())["speed"]!!.jsonObject.status())
    }

    @Test
    fun valuesAreKeptOnlyWhileConnectedAndClearedAfter() {
        Vehicle5Live.update { reading }
        assertEquals(Vehicle5Reading(), Vehicle5Live.reading.value)
        Vehicle5Live.connected(true)
        Vehicle5Live.update { reading }
        assertEquals(reading, Vehicle5Live.reading.value)
        Vehicle5Live.connected(false)
        assertEquals(Vehicle5Reading(), Vehicle5Live.reading.value)
        assertFalse(Vehicle5Live.connected.value)
    }

    @Test
    fun theToolIsAReadOnlyRound3StyleToolWithItsOwnGrant() {
        assertEquals(PhoneTool.Vehicle, PhoneTool.byId("phone_vehicle"))
        assertTrue(PhoneTool.Vehicle in PhoneTools3.TOOLS)
        assertFalse(PhoneTools3.confirms(PhoneTool.Vehicle))
        assertFalse(PhoneTools3.alwaysAsks(PhoneTool.Vehicle))
        assertEquals(PhoneTools3.GRANT_PREFIX + "vehicle", PhoneTools3.grantFor(PhoneTool.Vehicle))
    }

    private fun JsonObject.status() = this["status"]!!.jsonPrimitive.content
}
