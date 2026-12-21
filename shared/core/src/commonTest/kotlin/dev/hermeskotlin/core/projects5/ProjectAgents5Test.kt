package dev.hermeskotlin.core.projects5

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectAgents5Test {
    private class FakeGateway(var listReply: String, var setFails: RpcException? = null) {
        val calls = mutableListOf<Pair<String, JsonObject>>()
        suspend fun call(method: String, params: JsonObject): JsonElement? {
            calls += method to params
            return when (method) {
                "projects.list" -> HermesJson.parseToJsonElement(listReply)
                "projects.set_agents" -> setFails?.let { throw it } ?: HermesJson.parseToJsonElement("""{"project":{}}""")
                else -> null
            }
        }
    }

    private val newGateway = """{"projects":[
        {"id":"p1","name":"Orchard","agents":["default","scout"]},
        {"id":"p2","name":"Shed","agents":[]},
        {"id":"p3","name":"Barn","agents":[{"profile":"critic"},{"name":"scout"}]}
    ]}"""

    @Test
    fun aGatewayListingAgentsCanShare() = runTest {
        val gateway = FakeGateway(newGateway)
        val agents = ProjectAgents5(gateway::call, backgroundScope)
        assertTrue(agents.refresh("default"))
        val state = agents.state.value
        assertEquals(true, state.supported)
        assertEquals(listOf("default", "scout"), state.byProject["p1"])
        assertEquals(emptyList(), state.byProject["p2"])
        assertEquals(listOf("critic", "scout"), state.byProject["p3"])
        assertEquals("default", (gateway.calls.single().second["profile"] as JsonPrimitive).content)
    }

    @Test
    fun anOlderGatewayIsSaidSo() = runTest {
        val gateway = FakeGateway("""{"projects":[{"id":"p1","name":"Orchard"}]}""")
        val agents = ProjectAgents5(gateway::call, backgroundScope)
        assertFalse(agents.refresh(null))
        assertEquals(false, agents.state.value.supported)
    }

    @Test
    fun sharingSendsExactlyTheChosenProfilesAndNeverNone() = runTest {
        val gateway = FakeGateway(newGateway)
        val agents = ProjectAgents5(gateway::call, backgroundScope)
        assertEquals("A project is shared with one profile at least.", agents.set(null, "p1", listOf(" ", "")))
        assertTrue(gateway.calls.isEmpty())
        assertNull(agents.set("default", "p1", listOf("scout", "critic", "scout")))
        val (method, params) = gateway.calls.single()
        assertEquals("projects.set_agents", method)
        assertEquals("p1", (params["id"] as JsonPrimitive).content)
        assertEquals(listOf("scout", "critic"), (params["agents"] as JsonArray).map { (it as JsonPrimitive).content })
        assertEquals(listOf("scout", "critic"), agents.state.value.byProject["p1"])
    }

    @Test
    fun aMissingMethodMarksSharingUnsupported() = runTest {
        val gateway = FakeGateway(newGateway, setFails = RpcException(-32601, "Method not found"))
        val agents = ProjectAgents5(gateway::call, backgroundScope)
        assertEquals(ProjectAgents5.UNSUPPORTED, agents.set(null, "p1", listOf("default")))
        assertEquals(false, agents.state.value.supported)
        gateway.setFails = RpcException(4002, "Unknown profile: ghost")
        assertEquals("Unknown profile: ghost", agents.set(null, "p1", listOf("ghost")))
    }

    @Test
    fun rowsWithoutTheKeyAtAllAreNull() {
        assertNull(ProjectAgents5.parseProjectAgents(listOf(HermesJson.parseToJsonElement("""{"id":"x"}""").jsonObject)))
        assertNull(ProjectAgents5.parseProjectAgents(emptyList()))
    }
}
