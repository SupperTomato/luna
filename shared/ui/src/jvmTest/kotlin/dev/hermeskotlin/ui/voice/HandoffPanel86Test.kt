package dev.hermeskotlin.ui.voice

import dev.hermeskotlin.ui.magpie.magpieLunaSnapshot
import kotlin.test.Test
import kotlin.test.assertTrue

class HandoffPanel86Test {
    @Test
    fun senderAndReceiverAtPhoneWidthAndShortLandscapeInBothThemes() {
        for (night in listOf(false, true)) {
            for (receive in listOf(false, true)) {
                for ((width, height) in listOf(360 to 720, 560 to 320)) {
                    val rendered = magpieLunaSnapshot("handoff86-$night-$receive-$width", width, height, dark = night) {
                        HandoffPreview(receive)
                    }
                    assertTrue(rendered.length() > 0)
                }
            }
        }
    }
}
