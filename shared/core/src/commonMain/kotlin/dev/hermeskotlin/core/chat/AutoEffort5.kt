package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.models.ReasoningEffort

/** How hard a turn thinks, as the automatic effort picks it. */
enum class AutoEffort5Level { Light, Normal, Deep }

/** Why it was picked, for the chip under the turn. */
enum class AutoEffort5Reason { AskedDeep, AskedLight, Demanding, Brief, Spoken, Plain, Chosen }

data class AutoEffort5Pick(val level: AutoEffort5Level, val reason: AutoEffort5Reason)

/**
 * The automatic reasoning effort per turn: on-device rules, no extra model call. In order:
 *  1. the user's own words: "think hard", "step by step", "take your time"... ask for deep; "quick question",
 *     "briefly", "tl;dr", "yes or no"... for light;
 *  2. a spoken (dictated) prompt leans light;
 *  3. a demanding request is deep: a code block or stack trace, a long prompt (600+ characters), or words such as
 *     prove, debug, analyse, compare, design, plan, refactor, optimise, derive, calculate, trade-offs;
 *  4. a short reaction (under 40 characters, no question) is light: thanks, ok, yes, an emoji;
 *  5. anything else keeps the chat's own effort.
 * An explicit choice ([chosen]) always wins.
 *
 * The idea is AIRA's situational effort (TolongLabs/AIRA, ADR-0221; licence not stated, so nothing of it is copied):
 * AIRA asks a judge model, Luna uses rules.
 */
object AutoEffort5 {

    private val ASK_DEEP = listOf(
        "think hard", "think harder", "think carefully", "think deeply", "think it through", "think this through",
        "deep dive", "step by step", "step-by-step", "take your time", "ultrathink", "reason carefully", "be thorough",
        "in depth", "in-depth", "carefully consider",
    )
    private val ASK_LIGHT = listOf(
        "quick question", "quick q", "quickly", "briefly", "tl;dr", "tldr", "short answer", "in one word",
        "one word answer", "yes or no", "just tell me", "no need to think", "don't overthink", "dont overthink",
        "in a sentence", "one sentence",
    )
    private val DEMANDING = Regex(
        """\b(prove|proof|debug|diagnos\w*|analy[sz]\w*|compare|comparison|design|architect\w*|refactor\w*|""" +
            """optimi[sz]\w*|derive|derivation|calculate|algorithm|trade-?offs?|root cause|plan out|strategy|""" +
            """review this|why (does|doesn't|did|is|isn't|won't|would))\b""",
        RegexOption.IGNORE_CASE,
    )
    private val TRACE = Regex("""(?m)^\s*(at [\w.$]+\(|Traceback \(most recent call last\)|File ".+", line \d+|\w+(Error|Exception):)""")

    const val LONG_PROMPT = 600
    const val SHORT_PROMPT = 40

    fun pick(text: String, spoken: Boolean, chosen: AutoEffort5Level? = null): AutoEffort5Pick {
        if (chosen != null) return AutoEffort5Pick(chosen, AutoEffort5Reason.Chosen)
        val words = text.lowercase().replace('’', '\'')
        if (ASK_DEEP.any { it in words }) return AutoEffort5Pick(AutoEffort5Level.Deep, AutoEffort5Reason.AskedDeep)
        if (ASK_LIGHT.any { it in words }) return AutoEffort5Pick(AutoEffort5Level.Light, AutoEffort5Reason.AskedLight)
        if (spoken) return AutoEffort5Pick(AutoEffort5Level.Light, AutoEffort5Reason.Spoken)
        val trimmed = text.trim()
        if (trimmed.length >= LONG_PROMPT || "```" in trimmed || TRACE.containsMatchIn(trimmed) || DEMANDING.containsMatchIn(trimmed)) {
            return AutoEffort5Pick(AutoEffort5Level.Deep, AutoEffort5Reason.Demanding)
        }
        if (trimmed.length < SHORT_PROMPT && '?' !in trimmed) return AutoEffort5Pick(AutoEffort5Level.Light, AutoEffort5Reason.Brief)
        return AutoEffort5Pick(AutoEffort5Level.Normal, AutoEffort5Reason.Plain)
    }

    /**
     * The effort to set for one turn of a chat whose own effort is [own] (wire words); null when it stays as it is:
     * normal, an unknown own effort (it couldn't be put back), one already at or past the level (light never raises
     * an effort that is off; deep never lowers a higher one).
     */
    fun effortFor(level: AutoEffort5Level, own: String?): String? {
        val current = ReasoningEffort.fromWire(own) ?: return null
        return when (level) {
            AutoEffort5Level.Normal -> null
            AutoEffort5Level.Light -> ReasoningEffort.Low.takeIf { current > it }?.wire
            AutoEffort5Level.Deep -> ReasoningEffort.High.takeIf { current < it && current != ReasoningEffort.Off }?.wire
        }
    }
}
