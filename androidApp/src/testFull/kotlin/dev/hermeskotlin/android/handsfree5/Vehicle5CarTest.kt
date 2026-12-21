package dev.hermeskotlin.android.handsfree5

import androidx.car.app.hardware.common.CarUnit
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.CarInfo
import androidx.car.app.hardware.info.EnergyLevel
import androidx.car.app.hardware.info.EnergyProfile
import androidx.car.app.hardware.info.EvStatus
import androidx.car.app.hardware.info.Mileage
import androidx.car.app.hardware.info.Model
import androidx.car.app.hardware.info.Speed
import androidx.car.app.hardware.info.TollCard
import dev.hermeskotlin.core.handsfree5.Vehicle5Live
import dev.hermeskotlin.core.handsfree5.Vehicle5Reading
import dev.hermeskotlin.core.handsfree5.Vehicle5Status
import dev.hermeskotlin.core.handsfree5.Vehicle5Units
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

/** The car's data from a fake CarInfo: no Android Auto head unit here. Invented values. */
class Vehicle5CarTest {
    /** A CarInfo that keeps its listeners, so the test plays the car. */
    private class FakeCarInfo(private val refuseSpeed: Boolean = false) : CarInfo {
        var model: OnCarDataAvailableListener<Model>? = null
        var speed: OnCarDataAvailableListener<Speed>? = null
        var energy: OnCarDataAvailableListener<EnergyLevel>? = null
        var mileage: OnCarDataAvailableListener<Mileage>? = null
        var removed = 0

        override fun fetchModel(executor: Executor, listener: OnCarDataAvailableListener<Model>) { model = listener }
        override fun fetchEnergyProfile(executor: Executor, listener: OnCarDataAvailableListener<EnergyProfile>) = Unit
        override fun addTollListener(executor: Executor, listener: OnCarDataAvailableListener<TollCard>) = Unit
        override fun removeTollListener(listener: OnCarDataAvailableListener<TollCard>) = Unit
        override fun addEnergyLevelListener(executor: Executor, listener: OnCarDataAvailableListener<EnergyLevel>) { energy = listener }
        override fun removeEnergyLevelListener(listener: OnCarDataAvailableListener<EnergyLevel>) { energy = null; removed++ }
        override fun addSpeedListener(executor: Executor, listener: OnCarDataAvailableListener<Speed>) {
            if (refuseSpeed) throw SecurityException("no CAR_SPEED")
            speed = listener
        }
        override fun removeSpeedListener(listener: OnCarDataAvailableListener<Speed>) { speed = null; removed++ }
        override fun addMileageListener(executor: Executor, listener: OnCarDataAvailableListener<Mileage>) { mileage = listener }
        override fun removeMileageListener(listener: OnCarDataAvailableListener<Mileage>) { mileage = null; removed++ }
        override fun addEvStatusListener(executor: Executor, listener: OnCarDataAvailableListener<EvStatus>) = Unit
        override fun removeEvStatusListener(listener: OnCarDataAvailableListener<EvStatus>) = Unit
    }

    private fun <T> ok(value: T) = CarValue(value, 0, CarValue.STATUS_SUCCESS)
    private fun <T> status(status: Int) = CarValue<T>(null, 0, status)

    @After
    fun disconnect() = Vehicle5Live.connected(false)

    @Test
    fun theCarsListenersFillTheReadingWhileTheSessionRuns() {
        val car = FakeCarInfo()
        val reader = Vehicle5CarReader(car, Executor { it.run() }) { 42L }
        reader.start()
        assertTrue(Vehicle5Live.connected.value)
        car.model!!.onCarDataAvailable(Model.Builder().setManufacturer(ok("Fixture")).setName(ok("Roadster")).setYear(ok(2024)).build())
        car.speed!!.onCarDataAvailable(
            Speed.Builder().setRawSpeedMetersPerSecond(ok(20f)).setSpeedDisplayUnit(ok(CarUnit.MILES_PER_HOUR)).build(),
        )
        car.energy!!.onCarDataAvailable(
            EnergyLevel.Builder().setBatteryPercent(ok(71f)).setFuelPercent(status(CarValue.STATUS_UNIMPLEMENTED))
                .setEnergyIsLow(ok(false)).setRangeRemainingMeters(ok(200_000f)).setDistanceDisplayUnit(ok(CarUnit.MILE)).build(),
        )
        car.mileage!!.onCarDataAvailable(Mileage.Builder().setOdometerMeters(status(CarValue.STATUS_UNAVAILABLE)).build())

        val r = Vehicle5Live.reading.value
        assertEquals("Fixture", r.make.value)
        assertEquals(20f, r.speedMps.value)
        assertEquals(Vehicle5Units.Imperial, r.units)
        assertEquals(71f, r.batteryPercent.value)
        assertEquals(Vehicle5Status.Unimplemented, r.fuelPercent.status)
        assertEquals(Vehicle5Status.Unavailable, r.odometerMeters.status)
        assertEquals(42L, r.updatedAt)

        val answer = Vehicle5Tool.run().jsonObject
        assertTrue(answer["connected"]!!.jsonPrimitive.boolean)
        assertEquals("45 mph", answer["speed"]!!.jsonObject["shown"]!!.jsonPrimitive.content)

        // The session ends: listeners go, and nothing stale is answered.
        reader.stop()
        assertEquals(3, car.removed)
        assertFalse(Vehicle5Live.connected.value)
        assertEquals(Vehicle5Reading(), Vehicle5Live.reading.value)
        assertFalse(Vehicle5Tool.run().jsonObject["connected"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun aListenerTheHostRefusesLeavesItsValueWaitingAndTheRestWork() {
        val car = FakeCarInfo(refuseSpeed = true)
        Vehicle5CarReader(car, Executor { it.run() }).start()
        assertNull(car.speed)
        car.energy!!.onCarDataAvailable(EnergyLevel.Builder().setFuelPercent(ok(30f)).build())
        val r = Vehicle5Live.reading.value
        assertEquals(Vehicle5Status.NotReceived, r.speedMps.status)
        assertEquals(30f, r.fuelPercent.value)
    }

    @Test
    fun theDisplaySpeedStandsInForAMissingRawOne() {
        val speed = Speed.Builder().setRawSpeedMetersPerSecond(status(CarValue.STATUS_UNAVAILABLE)).setDisplaySpeedMetersPerSecond(ok(10f)).build()
        assertEquals(10f, vehicle5WithSpeed(Vehicle5Reading(), speed, 0).speedMps.value)
        val none = Speed.Builder().setRawSpeedMetersPerSecond(status(CarValue.STATUS_UNAVAILABLE)).build()
        assertEquals(Vehicle5Status.Unavailable, vehicle5WithSpeed(Vehicle5Reading(), none, 0).speedMps.status)
    }

    @Test
    fun statusesMapOneToOne() {
        assertEquals(Vehicle5Status.NotReceived, vehicle5Status(null))
        assertEquals(Vehicle5Status.Ok, vehicle5Status(ok(1)))
        assertEquals(Vehicle5Status.Unavailable, vehicle5Status(status<Int>(CarValue.STATUS_UNAVAILABLE)))
        assertEquals(Vehicle5Status.Unimplemented, vehicle5Status(status<Int>(CarValue.STATUS_UNIMPLEMENTED)))
        assertEquals(Vehicle5Status.Unknown, vehicle5Status(status<Int>(CarValue.STATUS_UNKNOWN)))
        assertEquals(Vehicle5Units.Metric, vehicle5Units(ok(CarUnit.KILOMETER)))
        assertNull(vehicle5Units(status(CarValue.STATUS_UNKNOWN)))
    }

    @Test
    fun androidAutosThreeCarPermissionsAreTheOnlyOnes() {
        assertEquals(
            listOf("com.google.android.gms.permission.CAR_SPEED", "com.google.android.gms.permission.CAR_FUEL", "com.google.android.gms.permission.CAR_MILEAGE"),
            Vehicle5CarReader.PERMISSIONS,
        )
    }
}
