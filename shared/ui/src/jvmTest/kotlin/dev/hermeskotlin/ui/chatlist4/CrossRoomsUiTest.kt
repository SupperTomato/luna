package dev.hermeskotlin.ui.chatlist4

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chatlist4.CrossRoomMember
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CrossRoomsUiTest {
    @Test
    fun aRoomTakesTwoBotsAndNoName() = runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
        val made = mutableListOf<Pair<String, List<String>>>()
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CreateCrossRoomDialog(
                    visible = true,
                    candidates = listOf(
                        CrossRoomMember("https://mac.fixture.example", "Mac", "scribe", "Scribe"),
                        CrossRoomMember("https://box.fixture.example", "Box", "ops", "Ops"),
                    ),
                    onDismiss = {},
                    onCreate = { name, members -> made += name to members.map { it.label } },
                )
            }
        }
        onNodeWithText("Make room").assertIsNotEnabled()
        onNodeWithText("Scribe").performScrollTo().performClick()
        onNodeWithText("Make room").assertIsNotEnabled()
        onNodeWithText("Ops").performScrollTo().performClick()
        // Who is in it stands where a name would be typed; the room is made without one all the same.
        onNodeWithText("Scribe, Ops").assertExists()
        onNodeWithText("Make room").assertIsEnabled().performClick()
        runOnIdle { assertEquals(listOf("" to listOf("Scribe", "Ops")), made) }
    }
}
