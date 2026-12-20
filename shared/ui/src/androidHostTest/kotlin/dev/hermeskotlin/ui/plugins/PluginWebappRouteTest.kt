package dev.hermeskotlin.ui.plugins

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A gateway serving Hermes's Webapp keeps its pages after the # (HashRouter), under the gateway's own base. */
class PluginWebappRouteTest {
    @Test
    fun aPluginPathBecomesTheSameRouteAfterTheHash() {
        assertEquals("http://10.0.2.2:9190/#/kanban", webappRouteFor("http://10.0.2.2:9190/kanban", "http://10.0.2.2:9190"))
        assertEquals("https://h.example/#/kanban", webappRouteFor("https://h.example/kanban", "https://h.example/"))
        assertEquals("https://h.example/#/kanban?board=ops", webappRouteFor("https://h.example/kanban?board=ops", "https://h.example"))
    }

    @Test
    fun aGatewayBehindAPathPrefixKeepsItsPrefix() {
        assertEquals("https://h.example/hermes/#/achievements", webappRouteFor("https://h.example/hermes/achievements", "https://h.example/hermes"))
        // A page resolved from the origin's root still gets the gateway's base in front of the #.
        assertEquals("https://h.example/hermes/#/kanban", webappRouteFor("https://h.example/kanban", "https://h.example/hermes"))
    }

    @Test
    fun anotherOriginOrNoPageGivesNothing() {
        assertNull(webappRouteFor("https://other.example/kanban", "https://h.example"))
        assertNull(webappRouteFor("https://h.example/", "https://h.example"))
        assertNull(webappRouteFor("https://h.example/#/kanban", "https://h.example"))
    }
}
