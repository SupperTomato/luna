package dev.hermeskotlin.ui.skilltools

/**
 * What a skill's own text says it works with. A SKILL.md starts with a few lines between two rules (`---`) that name the
 * toolsets and tools it asks for, the programs and keys it needs, and the systems it runs on; most name only some of
 * them, or none.
 */
internal data class SkillFacts(
    val toolsets: List<String> = emptyList(),
    val tools: List<String> = emptyList(),
    val programs: List<String> = emptyList(),
    val keys: List<String> = emptyList(),
    val systems: List<String> = emptyList(),
) {
    val none: Boolean get() = toolsets.isEmpty() && tools.isEmpty() && programs.isEmpty() && keys.isEmpty() && systems.isEmpty()
}

/**
 * Reads [SkillFacts] from a SKILL.md. The lines are YAML, but only the lists behind a handful of names matter here, and
 * they come at any depth and in three shapes: `[a, b]`, one `- a` per line, or a plain line of words. Anything else is
 * passed over, so a text written by hand can't break the page.
 */
internal fun skillFacts(markdown: String): SkillFacts {
    val lines = parted(markdown)?.first ?: return SkillFacts()
    val found = mutableMapOf<String, LinkedHashSet<String>>()
    var at = 0
    while (at < lines.size) {
        val named = NAMED.matchEntire(lines[at++]) ?: continue
        val (indent, name, rest) = named.destructured
        if (name !in WANTED) continue
        val values = mutableListOf<String>()
        when {
            rest.isBlank() -> while (at < lines.size) {
                val line = lines[at]
                val item = ITEM.matchEntire(line)
                when {
                    item != null -> values += item.groupValues[1]
                    // A line that belongs to the item over it, or to nothing.
                    line.isBlank() || line.takeWhile { it == ' ' || it == '\t' }.length > indent.length -> Unit
                    else -> break
                }
                at++
            }
            rest.startsWith("[") -> {
                var list = rest
                while (']' !in list && at < lines.size) list += " " + lines[at++].trim()
                values += list.substringAfter('[').substringBefore(']').split(',')
            }
            ',' in rest -> values += rest.split(',')
            else -> values += WORD.findAll(rest).map { it.value }
        }
        found.getOrPut(name) { linkedSetOf() } += values.map(::bare).filter { it.isNotEmpty() }
    }
    fun of(vararg names: String) = names.flatMap { found[it].orEmpty() }.distinct()
    return SkillFacts(
        toolsets = of("requires_toolsets"),
        tools = of("requires_tools", "allowed-tools", "allowed_tools"),
        programs = of("commands"),
        keys = of("required_environment_variables", "env_vars"),
        systems = of("platforms").map { SYSTEMS[it.lowercase()] ?: it },
    )
}

/** A SKILL.md as one reads it: without the lines it starts with, and without a headline that only says [name] again. */
internal fun skillReading(markdown: String, name: String): String {
    val words = (parted(markdown)?.second ?: markdown).trim()
    val first = words.lineSequence().firstOrNull().orEmpty()
    if (!first.startsWith("# ") || letters(first) != letters(name)) return words
    return words.substringAfter('\n', "").trim()
}

/** The lines between the two rules a text starts with, and what comes after them; null when it doesn't start so. */
private fun parted(markdown: String): Pair<List<String>, String>? {
    val lines = markdown.trimStart('\uFEFF', '\n', '\r').lines()
    if (lines.first().trimEnd() != RULE) return null
    val end = (1..lines.lastIndex).firstOrNull { lines[it].trimEnd() == RULE } ?: return null
    return lines.subList(1, end) to lines.drop(end + 1).joinToString("\n")
}

/** A list's item without its quotes, a remark after it, or the `name:` of one that is an entry of its own. */
private fun bare(item: String): String =
    item.substringBefore(" #").trim().removePrefix("name:").trim().trim('"', '\'')

private fun letters(words: String): String = words.filter(Char::isLetterOrDigit).lowercase()

private const val RULE = "---"
private val NAMED = Regex("""^([ \t]*)([A-Za-z_][\w-]*):[ \t]*(.*)$""")
private val ITEM = Regex("""^[ \t]*-[ \t]+(.*)$""")

/** A word, with what stands in brackets behind it: `Bash(git log)` is one. */
private val WORD = Regex("""[^\s(]+(\([^)]*\))?""")

private val WANTED = setOf("requires_toolsets", "requires_tools", "allowed-tools", "allowed_tools", "commands", "required_environment_variables", "env_vars", "platforms")

/** The systems as they call themselves. */
private val SYSTEMS = mapOf("macos" to "macOS", "darwin" to "macOS", "linux" to "Linux", "windows" to "Windows", "win32" to "Windows")
