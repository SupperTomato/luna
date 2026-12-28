package dev.hermeskotlin.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A composable never hands a function of its own on as `::name`. Two references to a local function are equal whatever they
 * hold, so Compose keeps the first one it was given, with the values of that moment: a composer that was empty then went on
 * finding nothing to send. `{ name() }` is made anew whenever something it holds changes.
 */
class StaleReferenceGuardTest {
    private val repo = File("../..").canonicalFile

    private val sources = listOf("shared/ui/src", "shared/designsystem/src", "desktopApp/src", "androidApp/src", "wearApp/src")

    private val top = Regex("""^(?:@\w+ )*(?:(?:internal|private|public|inline|actual|expect|override) )*fun .*""")
    private val reference = Regex("""(?<![\w\])>])::([a-z]\w*)\b(?!\.)""")

    /** Called there and then, or kept on purpose as the first one: nothing can go stale. */
    private val atOnce = Regex("""(?:\.(?:let|also|map|mapNotNull|filter|forEach|onSuccess)\(|\bremember \{.*|\b(?:bar|line|area)Path\(.*)$""")

    private fun stale(file: File): List<String> {
        val lines = file.readLines()
        val starts = lines.indices.filter { top.matches(lines[it]) }
        return starts.flatMapIndexed { n, start ->
            if ((maxOf(0, start - 4)..start).none { "@Composable" in lines[it] }) return@flatMapIndexed emptyList()
            val end = starts.getOrNull(n + 1) ?: lines.size
            val own = mutableSetOf<String>()
            (start until end).flatMap { at ->
                val line = lines[at]
                Regex("""^\s+(?:suspend )?fun (\w+)\(""").find(line)?.let { own += it.groupValues[1] }
                if (line.trimStart().startsWith("//") || line.trimStart().startsWith("*")) return@flatMap emptyList()
                reference.findAll(line)
                    .filter { it.groupValues[1] in own && !atOnce.containsMatchIn(line.substring(0, it.range.first)) }
                    .map { "${file.relativeTo(repo)}:${at + 1} ::${it.groupValues[1]}" }
                    .toList()
            }
        }
    }

    @Test
    fun noComposableHandsOnAReferenceToItsOwnFunction() {
        val files = sources.flatMap { root ->
            File(repo, root).walkTopDown().filter { it.extension == "kt" && "Test" !in it.relativeTo(repo).path.substringBeforeLast('/') }
        }
        assertEquals(true, files.size > 500, "${files.size} files read")
        assertEquals(emptyList(), files.flatMap(::stale))
    }
}
