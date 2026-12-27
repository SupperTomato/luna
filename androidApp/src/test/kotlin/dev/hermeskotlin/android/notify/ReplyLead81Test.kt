package dev.hermeskotlin.android.notify

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A long reply with a clear result leads its notification with that result (ReplyLead.kt), whatever heading, closing
 * offer or code sample stands next to it.
 */
class ReplyLead81Test {
    private val result = "All 12 tests passed."

    /** [leads] maps a reply's ending to its lead. All are compared at once, so one run shows every wrong lead. */
    private fun assertLeads(leads: Map<String, String>, opening: String = "Still investigating. " + "work ".repeat(50)) {
        val shown = leads.keys.map { ending ->
            val text = "$opening\n\n$ending"
            text.replyLead(text.toPlainText())
        }
        assertEquals(leads.values.toList(), shown)
    }

    @Test
    fun aResultIsNotAnOfferAndAnInternationalFileNameIsNotAResult() {
        val report = "I'm happy to report all 12 tests passed."
        assertLeads(mapOf(
            "Currently checking.\n\n$report" to report,
            "$result\n\ndocs/说明.md" to result,
            "$result\n\n资料/变更.log" to result,
            "$result\n\nHere's what changed:\n\n- Fixed login" to result,
        ))
    }

    @Test
    fun aFenceAfterAnIntroCannotPromoteAShellCommand() {
        assertLeads(mapOf(
            "$result\n\nRun: ```bash\nnpm ci\n\nnpm test\n```" to result,
            "> ```bash\n> npm test\n```\n\n$result" to result,
        ))
    }

    @Test
    fun aSummaryHeadingDoesNotLead() {
        assertLeads(
            mapOf(
                "## Summary\n$result" to result,
                "## Summary\n$result\n\nLet me know if you want me to open a PR." to result,
                "$result\n\n## Summary\n- Updated the parser\n- Added a test" to result,
            ),
        )
    }

    @Test
    fun aClosingOfferDoesNotLead() {
        val offers = listOf(
            "Let me know if you want me to open a PR.",
            "Would you like me to open a PR?",
            "If you'd like, I can open a PR.",
            "Feel free to ask for changes.",
            "Happy to open a PR.",
        )
        assertLeads(offers.associate { "$result\n\n$it" to result })
    }

    @Test
    fun aChineseResultLeads() {
        assertLeads(
            mapOf(
                "## 摘要\n12 项测试全部通过。" to "12 项测试全部通过。",
                // With no ASCII space around it, a slash or a path doesn't make the whole sentence a path.
                "正在构建。\n\ndemo/app的构建失败了。" to "demo/app的构建失败了。",
                "正在检查。\n\n确认/修正已完成。" to "确认/修正已完成。",
                "正在检查。\n\n已修正。\u3000demo/app" to "已修正。\u3000demo/app",
            ),
            opening = "仍在排查。" + "逐项检查。".repeat(50),
        )
    }

    @Test
    fun aCodeFenceNeitherHidesNorReplacesTheResult() {
        assertLeads(
            mapOf(
                // A fence in a list item ends like any other.
                "- ```kt\n  println(1)\n  ```\n\n$result" to result,
                // Three backticks around a few words in a sentence open no fence.
                "```println(1)``` compiles again.\n\n$result" to result,
                "Fixed ```println(1)``` handling.\n\n$result" to result,
                // A quoted fence inside a sample doesn't end the fence around it.
                "$result\n\n```markdown\n> ```\n> println(1)\n> ```\n```" to result,
            ),
        )
    }
}
