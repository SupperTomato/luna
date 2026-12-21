package dev.hermeskotlin.core.replyviews5

import dev.hermeskotlin.core.chat.ToolActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToolImages5Test {
    @Test
    fun visionAnalyzeShowsItsPictureWhileRunning() {
        val tool = ToolActivity("v", "vision_analyze", running = true, input = """{"image_url": "/home/user/shots/screen.png", "question": "What is this?"}""")
        val refs = ToolImages5.of(tool)
        assertEquals(listOf(ToolImageRef5("/home/user/shots/screen.png", web = false)), refs)
        assertEquals("screen.png", refs[0].name)
    }

    @Test
    fun aWebAddressIsMarkedAsWeb() {
        val refs = ToolImages5.fromArgs("vision_analyze", """{"image_url": "https://img.fixture.example/cat.jpg?s=2"}""")
        assertTrue(refs.single().web)
        assertEquals("img.fixture.example", refs.single().host)
        assertEquals("cat.jpg", refs.single().name)
    }

    @Test
    fun delegateTaskImagesInTasksAreReadAndCappedAtFour() {
        val args = """{"tasks": [
            {"goal": "a", "images": ["/p/1.png", "/p/2.jpg"]},
            {"goal": "b", "images": ["/p/3.webp", "/p/4.gif", "/p/5.png"]}
        ]}"""
        assertEquals(listOf("/p/1.png", "/p/2.jpg", "/p/3.webp", "/p/4.gif"), ToolImages5.fromArgs("delegate_task", args).map { it.source })
    }

    @Test
    fun pathsThatAreNotPicturesOrNotAbsoluteAreLeftOut() {
        assertNull(ToolImages5.ref("relative/x.png"))
        assertNull(ToolImages5.ref("/srv/notes.txt"))
        assertNull(ToolImages5.ref("data:image/png;base64,AAAA"))
        assertEquals("~/pics/a.jpeg", ToolImages5.ref("~/pics/a.jpeg")?.source)
        assertEquals("/a/b.png", ToolImages5.ref("file:///a/b.png")?.source)
    }

    @Test
    fun aResultsScreenshotAndMetaCount() {
        val refs = ToolImages5.fromResult("""{"success": true, "screenshot_path": "/tmp/s.png", "meta": {"image_path": "/tmp/m.png"}}""")
        assertEquals(setOf("/tmp/s.png", "/tmp/m.png"), refs.map { it.source }.toSet())
    }

    @Test
    fun aFailedCallsResultIsIgnoredButItsArgumentsStay() {
        val tool = ToolActivity("f", "vision_analyze", failed = true, input = """{"image_url": "/a.png"}""", output = """{"image_path": "/b.png"}""")
        assertEquals(listOf("/a.png"), ToolImages5.of(tool).map { it.source })
    }

    @Test
    fun junkNeverThrows() {
        listOf("{", "[", "{\"images\": 3}", "{\"tasks\": [1, null]}").forEach {
            ToolImages5.of(ToolActivity("j", "delegate_task", input = it, output = it))
        }
    }
}
