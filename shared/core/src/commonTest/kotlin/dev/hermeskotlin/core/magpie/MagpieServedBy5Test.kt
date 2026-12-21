package dev.hermeskotlin.core.magpie

import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MagpieServedBy5Test {
    /** 2026-12-20T10:00:00Z. */
    private val t0 = 1_797_760_800.0

    private fun iso(epoch: Double): String {
        val s = epoch.toLong() - t0.toLong()
        val h = 10 + s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        fun two(n: Long) = n.toString().padStart(2, '0')
        return "2026-12-20T${two(h)}:${two(m)}:${two(sec)}"
    }

    private fun row(at: Double, by: String, model: String = "vendor/model-a", status: Int = 200) =
        RequestsRow(t = iso(at), model = model, servedBy = by, status = JsonPrimitive(status))

    private fun turn(start: Double, end: Double, calls: Int = 1, model: String? = "model-a") = ServedTurn5(model, start, end, calls)

    @Test
    fun readsTheLogsTimes() {
        assertEquals(t0, MagpieServedBy5.epochSeconds("2026-12-20T10:00:00", 0))
        assertEquals(t0, MagpieServedBy5.epochSeconds("2026-12-20 02:00:00", -8 * 3600))
        assertEquals(t0, MagpieServedBy5.epochSeconds("2026-12-20T12:00:00+02:00", 5 * 3600))
        assertEquals(t0, MagpieServedBy5.epochSeconds("2026-12-20T10:00:00.000Z", 3600))
        assertEquals(null, MagpieServedBy5.epochSeconds("yesterday", 0))
    }

    @Test
    fun namesTheProvidersOfTheTurnsRowsInOrder() {
        val rows = listOf(row(t0 + 20, "Beta"), row(t0 + 5, "Alpha"), row(t0 + 12, "Alpha"), row(t0 + 300, "Gamma"), row(t0 + 15, "Delta", model = "other"))
        assertEquals(ServedBy5.Match(listOf("Alpha", "Beta")), MagpieServedBy5.match(rows, turn(t0, t0 + 25, calls = 3), 0))
    }

    @Test
    fun failedAttemptsBeforeARetryAreNotTheProvider() {
        val rows = listOf(row(t0 + 4, "Gamma", status = 429), row(t0 + 5, "Alpha"))
        assertEquals(ServedBy5.Match(listOf("Alpha")), MagpieServedBy5.match(rows, turn(t0, t0 + 10), 0))
    }

    @Test
    fun canceledRowsAndRowsWithoutAProviderAddNothing() {
        val rows = listOf(row(t0 + 5, "Alpha", status = 499), row(t0 + 8, ""))
        assertEquals(ServedBy5.None, MagpieServedBy5.match(rows, turn(t0, t0 + 10), 0))
    }

    @Test
    fun unsureWhenItCantBePinnedOnTheTurn() {
        // More rows than one call could make: another chat on the same model ran then.
        val busy = (1..5).map { row(t0 + it, "Alpha") }
        assertEquals(ServedBy5.Unsure, MagpieServedBy5.match(busy, turn(t0, t0 + 10, calls = 1), 0))
        assertEquals(ServedBy5.Unsure, MagpieServedBy5.match(listOf(row(t0 + 2, "Alpha"), row(t0 + 6, "Beta")), turn(t0, t0 + 10, calls = 1), 0))
        // A full page whose oldest row is newer than the turn: the log doesn't reach back to it.
        val page = (0 until MagpieServedBy5.PAGE).map { row(t0 + 100 + it, "Alpha") }
        assertEquals(ServedBy5.Unsure, MagpieServedBy5.match(page, turn(t0, t0 + 10), 0))
        assertEquals(ServedBy5.None, MagpieServedBy5.match(emptyList(), turn(t0, t0 + 10), 0))
    }

    /**
     * A simulated day: 400 turns of 1-4 calls, each call served by one of four providers (one call in five retried
     * after a failed attempt), the gateway's clock up to 4 s off this device's, another model's chat throughout, and in
     * 15% of the turns another chat on the same model at the same time. Counts how often the label is right, absent
     * (unsure or none) and wrong.
     */
    @Test
    fun howOftenTheMatchFails() {
        val random = Random(5)
        val providers = listOf("Alpha", "Beta", "Gamma", "Delta")
        var right = 0
        var absent = 0
        var wrongAlone = 0
        var wrongBusy = 0
        var busyTurns = 0
        repeat(400) { i ->
            val start = t0 + 600 + i * 120.0
            val drift = random.nextInt(-4, 5)
            val calls = 1 + random.nextInt(4)
            val length = 4.0 + random.nextInt(50)
            val rows = mutableListOf<RequestsRow>()
            val truth = mutableListOf<String>()
            repeat(calls) { c ->
                val by = providers[random.nextInt(if (random.nextInt(5) == 0) 4 else 1)]
                truth += by
                val at = start + length * (c + 1) / (calls + 1) + drift
                if (random.nextInt(5) == 0) rows += row(at - 1, providers.random(random), status = 429)
                rows += row(at, by)
            }
            repeat(random.nextInt(4)) { rows += row(start + random.nextInt(-20, 80), providers.random(random), model = "other/model-b") }
            val busy = random.nextInt(100) < 15
            if (busy) {
                busyTurns++
                repeat(1 + random.nextInt(3)) { rows += row(start + drift + random.nextInt(0, length.toInt() + 1), providers.random(random)) }
            }
            val expected = ServedBy5.Match(truth.distinct())
            when (val got = MagpieServedBy5.match(rows.shuffled(random), turn(start, start + length, calls), 0)) {
                expected -> right++
                is ServedBy5.Match -> if (busy) wrongBusy++ else wrongAlone++
                else -> absent++
            }
        }
        println("MagpieServedBy5 simulation: right=$right absent=$absent wrongAlone=$wrongAlone wrongBusy=$wrongBusy busyTurns=$busyTurns of 400")
        // Never labelled wrongly here: a turn alone on its model is named, one that overlaps another chat on the same
        // model shows nothing (its extra rows give it away).
        assertEquals(0, wrongAlone + wrongBusy)
        assertEquals(400 - busyTurns, right)
        assertEquals(busyTurns, absent)
    }
}
