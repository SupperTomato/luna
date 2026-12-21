package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import dev.hermeskotlin.core.insights.ModelUsage
import dev.hermeskotlin.core.insights.SkillUsage
import dev.hermeskotlin.core.insights.SkillsBlock
import dev.hermeskotlin.core.insights.ToolUsage
import dev.hermeskotlin.core.insights.UsageDay
import dev.hermeskotlin.core.insights.UsageReport
import dev.hermeskotlin.core.insights.UsageTotals
import dev.hermeskotlin.core.insights.YearRecap5
import dev.hermeskotlin.core.insights.isoDateOf
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.ui.admin.admin5Shoot
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import kotlin.test.Test

/** The yearly recap and its share picture, phone and cover screen, Night and Dawn, from invented use. */
class YearRecap5SnapshotsTest {
    private val today = 20_807L // 2026-12-20

    private val recap: YearRecap5 by lazy {
        val rnd = Random(7)
        val days = (today - 300..today).mapNotNull { d ->
            if (rnd.nextInt(10) < 3) null else UsageDay(isoDateOf(d), inputTokens = rnd.nextLong(1_000, 400_000), outputTokens = rnd.nextLong(500, 90_000), apiCalls = rnd.nextInt(1, 80), sessions = rnd.nextInt(1, 6))
        }
        YearRecap5.of(
            UsageReport(
                daily = days,
                byModel = listOf(ModelUsage("example/model-large", inputTokens = 26_000_000, outputTokens = 6_000_000), ModelUsage("example/model-small", inputTokens = 9_000_000, outputTokens = 2_000_000)),
                totals = UsageTotals(input = days.sumOf { it.inputTokens }, output = days.sumOf { it.outputTokens }, sessions = days.sumOf { it.sessions }, apiCalls = days.sumOf { it.apiCalls }),
                periodDays = 365,
                skillsBlock = SkillsBlock(listOf(SkillUsage("code-review", 120), SkillUsage("notes", 40))),
                tools = listOf(ToolUsage("terminal", 2_400), ToolUsage("read_file", 1_300), ToolUsage("web_search", 600)),
            ),
            today,
        )
    }

    @Test
    fun theRecapAndItsPicture() {
        admin5Shoot("recap", heightDp = 900) {
            Column(Modifier.fillMaxWidth()) {
                SheetHeader("Your year", "21 Dec 2025 – 20 Dec 2026")
                YearRecap5View(recap, onShare = {})
            }
        }
        admin5Shoot("recap-cover", widthDp = 340, heightDp = 350) {
            Column(Modifier.fillMaxWidth()) { YearRecap5View(recap, onShare = {}) }
        }
        // As the share dialog shows it: the card centred with room for its shadow.
        admin5Shoot("recap-card", widthDp = 360, heightDp = 440) { Centred { YearRecap5Card(recap.shareFigures()) } }
        admin5Shoot("recap-card-cover", widthDp = 340, heightDp = 350) { Centred { YearRecap5Card(recap.shareFigures()) } }
    }

    @androidx.compose.runtime.Composable
    private fun Centred(content: @androidx.compose.runtime.Composable () -> Unit) {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            contentAlignment = androidx.compose.ui.Alignment.TopCenter,
        ) { content() }
    }
}
