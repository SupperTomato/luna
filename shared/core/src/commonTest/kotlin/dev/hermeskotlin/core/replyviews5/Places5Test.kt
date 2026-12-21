package dev.hermeskotlin.core.replyviews5

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Places5Test {
    private val block = """
        {"title": "Coffee", "places": [
          {"name": "Example Roasters", "area": "Old Town", "category": "Cafe", "why": "Quiet", "do": "Pour-over", "cost": "$",
           "lat": 48.2082, "lon": 16.3738, "website": "https://fixture.example/roasters"},
          {"name": "Second Cup", "coordinates": [48.21, 16.37], "website": "javascript:alert(1)"},
          {"name": "No Pin", "address": "1 Example Street"},
          {"name": "Bad", "lat": 99, "lon": 10},
          {"title": "Title as name", "lat": "48.2", "lng": "16.4"},
          {"area": "nameless"}
        ]}
    """.trimIndent()

    @Test
    fun aPlacesBlockIsReadWithItsFields() {
        val places = assertNotNull(Places5Format.parse("places", block))
        assertEquals("Coffee", places.title)
        assertEquals(listOf("Example Roasters", "Second Cup", "No Pin", "Bad", "Title as name"), places.places.map { it.name })
        val first = places.places[0]
        assertEquals("Pour-over", first.todo)
        assertEquals("https://fixture.example/roasters", first.website)
        assertEquals("", places.places[1].website)
        assertEquals(listOf(0, 1, 4), places.located.map { it.first })
        assertNull(places.places[3].lat)
    }

    @Test
    fun otherLanguagesAndBadJsonStayCode() {
        assertNull(Places5Format.parse("json", block))
        assertNull(Places5Format.parse("places", "{not json"))
        assertNull(Places5Format.parse("places", """{"places": []}"""))
        assertNotNull(Places5Format.parse("places", """[{"name": "Only"}]"""))
    }

    @Test
    fun geoUrisOpenTheMapsApp() {
        val p = Places5Format.parse("places", block)!!.places
        assertEquals("geo:48.2082,16.3738?q=48.2082,16.3738(Example%20Roasters)", p[0].geoUri)
        assertEquals("geo:0,0?q=No%20Pin%2C%201%20Example%20Street", p[2].geoUri)
    }

    @Test
    fun mercatorRoundTripsAndTilesAreNamedAsOsmDoes() {
        val y = MapCamera5.worldY(48.2082)
        assertTrue(abs(MapCamera5.latOf(y) - 48.2082) < 1e-9)
        assertTrue(abs(MapCamera5.lonOf(MapCamera5.worldX(16.3738)) - 16.3738) < 1e-9)
        // Vienna at zoom 10 is tile 558/355 (OSM's slippy map names).
        val cam = MapCamera5(MapCamera5.worldX(16.3738), y, 10.0)
        val centre = cam.tiles(256.0, 256.0).first { it.left <= 128 && it.left + it.size > 128 && it.top <= 128 && it.top + it.size > 128 }
        assertEquals(Triple(10, 558, 355), Triple(centre.z, centre.x, centre.y))
    }

    @Test
    fun fitShowsEveryPointAndKeepsTheDateLineTogether() {
        val pts = listOf(48.0 to 16.0, 48.5 to 16.6)
        val cam = MapCamera5.fit(pts, 400.0, 240.0, padPx = 20.0)!!
        pts.forEach { (lat, lon) ->
            val (sx, sy) = cam.toScreen(MapCamera5.worldX(lon), MapCamera5.worldY(lat), 400.0, 240.0)
            assertTrue(sx in 19.0..381.0 && sy in 19.0..221.0, "$sx,$sy")
        }
        val pacific = MapCamera5.fit(listOf(0.0 to 179.0, 1.0 to -179.0), 400.0, 240.0)!!
        assertTrue(pacific.zoom > 5, "zoom ${pacific.zoom}")
    }

    @Test
    fun zoomKeepsTheFocusPointInPlaceAndTilesWrapSideways() {
        val cam = MapCamera5(0.5, 0.5, 3.0)
        val world = cam.toScreen(0.6, 0.45, 400.0, 300.0)
        val after = cam.zoomedBy(2.0, world.first, world.second, 400.0, 300.0)
        val again = after.toScreen(0.6, 0.45, 400.0, 300.0)
        assertTrue(abs(again.first - world.first) < 1e-6 && abs(again.second - world.second) < 1e-6)
        val edge = MapCamera5(0.001, 0.5, 2.0)
        assertTrue(edge.tiles(400.0, 300.0).all { it.x in 0..3 && it.y in 0..3 })
    }
}
