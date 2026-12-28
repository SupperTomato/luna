package dev.hermeskotlin.core.projects

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectManagement85Test {
    @Test
    fun aSecondaryFolderCountsForChatsOutsideTheTreeWindowButDoesNotReplaceThePrimary() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { """{"projects":[
            {"id":"p_site","label":"Site","isAuto":false,"path":"/site","folders":["/site","/shared/docs"]},
            {"id":"p_manual","label":"Manual","isAuto":false,"path":"/shared/docs/manual","folders":["/shared/docs/manual"]},
            {"id":"p_old","label":"Old","isAuto":false,"path":"/old","sessionIds":["known"]}
        ]}""" }
        val tree = ProjectsApi(fake.start(), fake.client).projects("work")
        assertEquals("p_site", tree.projectOf("older", "/shared/docs/")?.id)
        assertEquals("/site", tree.projectOf("older", "/shared/docs/chapters")?.path)
        assertEquals("p_manual", tree.projectOf("older", "/shared/docs/manual/chapter")?.id)
        assertEquals("p_old", tree.projectOf("known", "/shared/docs")?.id)
        assertEquals("p_old", tree.projectOf("older", "/old")?.id)
        assertNull(tree.projectOf("older", "/shared/docs2"))
        assertEquals(listOf("p_old", "p_manual"), tree.moveTargetsFor("older", "/shared/docs").map { it.id })
    }

    @Test
    fun windowsFolderMatchingDoesNotChangePathsAndAnOldTreeKeepsExactMatching() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { """{"projects":[
            {"id":"p_one","isAuto":false,"path":"C:\\Site","folders":["C:\\Site","C:\\Notes"]},
            {"id":"p_old","isAuto":false,"path":"/old"}
        ]}""" }
        val tree = ProjectsApi(fake.start(), fake.client).projects(null)
        assertEquals("C:\\Site", tree.projectOf("old", "c:/NOTES/sub/")?.path)
        assertNull(tree.projectOf("old", "/old/sub"))
        assertEquals("p_old", tree.projectOf("old", "/old/")?.id)
    }

    private val site = """{"id":"p_site","name":"Site","slug":"site","created_at":1,"primary_path":"/site",
        "folders":[{"path":"/site","is_primary":true,"label":null,"added_at":1},{"path":"/manual","label":"Docs"}]}"""
    private val archived = """{"id":"p_old","name":"Old","slug":"old","created_at":2,"archived":true,"primary_path":null,"folders":[]}"""

    private suspend fun FakeGateway.api(profile: String? = "work"): ProjectManagement =
        ProjectManagement((start().state.value as ConnectionState.Connected).client, profile)

    private val FakeGateway.projectCalls get() = sent.filter { it["method"]?.jsonPrimitive?.content?.startsWith("projects.") == true }

    private fun FakeGateway.expect(method: String, params: String) =
        assertEquals(HermesJson.parseToJsonElement(params), sent(method).single()["params"])

    @Test
    fun foldersUseTheStoredRecordAndTheGatewayDecidesThePrimaryAfterRemoval() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { call ->
            when (call.method) {
                "projects.list" -> """{"projects":[$site,$archived],"active_id":"p_site"}"""
                "projects.add_folder" -> """{"project":$site}"""
                "projects.set_primary" -> """{"project":{"id":"p_site","name":"Site","primary_path":"/manual",
                    "folders":[{"path":"/manual","is_primary":true},{"path":"/site"}]}}"""
                "projects.remove_folder" -> """{"project":{"id":"p_site","name":"Site","primary_path":"/site",
                    "folders":[{"path":"/site","is_primary":true}]}}"""
                else -> "{}"
            }
        }
        val api = fake.api()
        val records = api.records("p_site")
        fake.expect("projects.list", """{"profile":"work"}""")
        assertTrue(records.canArchive)
        assertEquals(listOf("p_old"), records.projects.filter { it.archived }.map { it.id })
        assertNull(records.projects.last().primary)
        val added = api.addFolder("p_site", " /manual ", label = " Docs ")
        fake.expect("projects.add_folder", """{"profile":"work","id":"p_site","path":"/manual","label":"Docs","is_primary":false}""")
        assertEquals("Docs", added.folders.last().label)
        assertEquals("/site", added.primary)
        assertEquals("/manual", api.setPrimary("p_site", "/manual").primary)
        fake.expect("projects.set_primary", """{"profile":"work","id":"p_site","path":"/manual"}""")
        val removed = api.removeFolder("p_site", "/manual")
        fake.expect("projects.remove_folder", """{"profile":"work","id":"p_site","path":"/manual"}""")
        assertEquals(listOf("/site"), removed.folders.map { it.path })
        assertEquals("/site", removed.primary)
        fake.answer = { """{"project":{"id":"p_site","name":"Site","primary_path":null,"folders":[]}}""" }
        val empty = api.removeFolder("p_site", "/site")
        assertTrue(empty.folders.isEmpty())
        assertNull(empty.primary)
    }

    @Test
    fun archiveAndRestoreUseOneMethodAndReturnTheFullListOnSessionAuthority() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.ready = { """{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{"session_authority":true}}}""" }
        fake.answer = { call ->
            val old = if (call.param("restore") == "true") archived.replace("true", "false") else archived
            """{"projects":[$old,$site],"active_id":null}"""
        }
        val api = fake.api()
        assertTrue(api.archive("p_old", restore = false).projects.first().archived)
        assertFalse(api.archive("p_old", restore = true).projects.first().archived)
        assertEquals(
            listOf(false, true).map { HermesJson.parseToJsonElement("""{"id":"p_old","profile":"work","restore":$it}""") },
            fake.sent("projects.archive").map { it["params"] },
        )
        assertEquals(2, fake.projectCalls.size)
    }

    @Test
    fun aMissingListFallsBackToGetOnlyForOneProjectAndNeverGuessesAnArchive() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { call ->
            when (call.method) {
                "projects.list" -> call.error(-32601)
                "projects.get" -> """{"project":$site}"""
                "projects.add_folder" -> """{"project":{"id":"p_site","name":"Site","folders":[{"path":"/new","is_primary":true}]}}"""
                else -> call.error(-32601)
            }
        }
        val api = fake.api(profile = null)
        val found = api.records("p_site")
        assertFalse(found.canArchive)
        assertEquals("p_site", found.projects.single().id)
        assertEquals(-32601, assertFailsWith<RpcException> { api.records() }.code)
        fake.expect("projects.get", """{"id":"p_site"}""")
        assertEquals("/new", api.addFolder("p_site", "~/new", isPrimary = true).primary)
        fake.expect("projects.add_folder", """{"id":"p_site","path":"~/new","is_primary":true}""")
        assertEquals(-32601, assertFailsWith<RpcException> { api.archive("p_site", restore = false) }.code)
        fake.expect("projects.archive", """{"id":"p_site","restore":false}""")
        assertTrue(fake.sent("projects.delete").isEmpty())
    }

    @Test
    fun refusalIsNotUnsupportedOrRetriedAndBadInputsNeverReachTheGateway() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { it.error(5063, "invalid argument") }
        val api = fake.api()
        assertFailsWith<IllegalArgumentException> { api.addFolder("p_site", "  ") }
        assertFailsWith<IllegalArgumentException> { api.removeFolder("", "/site") }
        assertFailsWith<IllegalArgumentException> { api.setPrimary("p_site", "") }
        assertTrue(fake.projectCalls.isEmpty())
        assertEquals(5063, assertFailsWith<RpcException> { api.records("p_site") }.code)
        assertEquals("invalid argument", assertFailsWith<RpcException> { api.removeFolder("p_site", "/site") }.message)
        assertEquals(2, fake.projectCalls.size)
    }

    @Test
    fun aWrongProjectMissingResultOrIgnoredWriteIsNotASuccess() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { """{"project":$site}""" }
        val api = fake.api()
        assertFailsWith<RpcException> { api.addFolder("p_other", "/site") }
        assertFailsWith<RpcException> { api.setPrimary("p_site", "/manual") }
        assertFailsWith<RpcException> { api.removeFolder("p_site", "/manual") }
        fake.answer = { """{"projects":[$site]}""" }
        assertFailsWith<RpcException> { api.archive("p_site", restore = false) }
        fake.answer = { """{"project":{"id":"p_site","name":"Site","folders":[]}}""" }
        assertFailsWith<RpcException> { api.addFolder("p_site", "/manual") }
        fake.answer = { "{}" }
        assertFailsWith<RpcException> { ProjectsApi(fake.connection, fake.client).projects("work") }
        assertFailsWith<RpcException> { api.records() }
        assertFailsWith<RpcException> { api.addFolder("p_site", "/site") }
    }
}
