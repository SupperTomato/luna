package dev.hermeskotlin.ui.memorybots

import dev.hermeskotlin.core.memorybots.DocDiff
import dev.hermeskotlin.core.memorybots.DocDiffLine.Kind
import dev.hermeskotlin.core.memorybots.DocumentVersions

/** A replacement in the original's line coordinates; start == end is an insertion. */
private data class Edit(val start: Int, val end: Int, val lines: List<String>)

private fun edits(base: String, text: String): List<Edit> = buildList {
    var at = 0
    var start = 0
    var added = mutableListOf<String>()
    fun flush() {
        if (at != start || added.isNotEmpty()) {
            add(Edit(start, at, added))
            added = mutableListOf()
        }
    }
    for (line in DocDiff.of(base, text).lines) {
        when (line.kind) {
            Kind.Same -> {
                flush()
                start = ++at
            }
            Kind.Removed -> at++
            Kind.Added -> added.add(line.text)
        }
    }
    flush()
}

/** A suggestion only. Never choose between competing lines or order two insertions at the same position. */
internal fun combineDocEdits(base: String, draft: String, current: String): String? {
    if (maxOf(base.length, draft.length, current.length) > DocumentVersions.MAX_CHARS) return null
    val changes = (edits(base, draft) + edits(base, current)).distinct().sortedBy { it.start }
    val original = base.replace("\r\n", "\n").split('\n')
    val merged = mutableListOf<String>()
    var at = 0
    var lastStart = -1
    for (change in changes) {
        if (change.start < at || change.start == lastStart) return null
        merged.addAll(original.subList(at, change.start))
        merged.addAll(change.lines)
        lastStart = change.start
        at = change.end
    }
    merged.addAll(original.subList(at, original.size))
    return merged.joinToString(if ("\r\n" in current) "\r\n" else "\n")
}
