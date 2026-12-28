package dev.hermeskotlin.ui.magpie

import dev.hermeskotlin.core.magpie.RequestsRow
import dev.hermeskotlin.core.magpie.RequestsTry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How the Requests tab parts its ledger by days, and where the tries of one request stand on their lines. */
class MagpieRequestsPartsTest {

    /** Days as they change at Greenwich, so that the test reads the same wherever it runs. */
    private val greenwich: (Long) -> Long = { it.floorDiv(86_400_000L) }

    private fun parted(vararg times: String) = requestsByDay(times.map { RequestsRow(t = it) }, greenwich)

    private fun at(time: String): Long? = magpieInstant(time)?.toEpochMilliseconds()

    @Test
    fun aLedgerIsPartedWhereTheDayChanges() {
        val days = parted("2026-03-03T09:00:00Z", "2026-03-03T00:10:00Z", "2026-03-02T23:50:00Z")
        assertEquals(listOf(2, 1), days.map { it.rows.size })
        assertEquals(listOf(at("2026-03-03T09:00:00Z"), at("2026-03-02T23:50:00Z")), days.map { it.at })
    }

    @Test
    fun theOldestFirstIsPartedAsWell() {
        val days = parted("2026-03-02T23:50:00Z", "2026-03-03T00:10:00Z", "2026-03-03T09:00:00Z")
        assertEquals(listOf(1, 2), days.map { it.rows.size })
    }

    @Test
    fun aRequestWithoutATimeStaysWhereItStands() {
        val days = parted("2026-03-03T09:00:00Z", "", "2026-03-03T08:00:00Z", "2026-03-02T23:50:00Z", "soon")
        assertEquals(listOf(3, 2), days.map { it.rows.size })
    }

    @Test
    fun beforeAnyTimeIsKnownThereIsNoDayToName() {
        val days = parted("", "2026-03-03T09:00:00Z")
        assertEquals(listOf(1, 1), days.map { it.rows.size })
        assertNull(days.first().at)
        assertTrue(requestsByDay(emptyList(), greenwich).isEmpty())
    }

    @Test
    fun aTryStandsWhereItBeganAndEnded() {
        val spans = requestsTrySpans(
            listOf(
                RequestsTry(ms = 400, start = "2026-03-03T09:00:00.000Z"),
                RequestsTry(ms = 500, start = "2026-03-03T09:00:00.500Z"),
            ),
        )
        assertEquals(listOf(0.0 to 0.4, 0.5 to 1.0), spans)
    }

    @Test
    fun aTryNobodyTimedCountsFromTheFirst() {
        val spans = requestsTrySpans(listOf(RequestsTry(ms = 1_000, start = "2026-03-03T09:00:00Z"), RequestsTry(ms = 250), RequestsTry()))
        assertEquals(listOf(0.0 to 1.0, 0.0 to 0.25, 0.0 to 0.0), spans)
        assertEquals(listOf(0.0 to 0.0), requestsTrySpans(listOf(RequestsTry())))
    }
}
