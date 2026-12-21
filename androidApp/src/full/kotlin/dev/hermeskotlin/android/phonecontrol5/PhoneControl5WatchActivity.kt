package dev.hermeskotlin.android.phonecontrol5

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.hermeskotlin.android.phonecontrol4.PhoneControl4Ways
import dev.hermeskotlin.core.phonecontrol4.ControlEnd
import dev.hermeskotlin.core.phonecontrol4.ControlWay
import dev.hermeskotlin.core.phonecontrol4.PhoneControl4Sessions
import dev.hermeskotlin.core.phonecontrol5.PhoneControl5Screens
import dev.hermeskotlin.ui.LunaTheme
import dev.hermeskotlin.ui.phonecontrol5.PhoneControl5WatchView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

/** The full build's live view of the separate screen. */
internal fun phoneControl5WatchIntent(context: Context): Intent? = Intent(context, PhoneControl5WatchActivity::class.java)

/**
 * The separate screen, live (phonecontrol5): what the agent's app shows, a few frames a second while this is in front,
 * with Stop always on screen. It only shows: touches here go nowhere, so watching never acts for the agent.
 */
class PhoneControl5WatchActivity : ComponentActivity() {
    private val sessions: PhoneControl4Sessions by inject()
    private val screens: PhoneControl5Screens by inject()
    private val ways: PhoneControl4Ways by inject()

    private val frame = MutableStateFlow<ImageBitmap?>(null)
    private val now = MutableStateFlow(System.currentTimeMillis())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    while (true) {
                        now.value = System.currentTimeMillis()
                        delay(1_000)
                    }
                }
                while (true) {
                    pull()
                    delay(FRAME_MS)
                }
            }
        }
        setContent {
            val session by sessions.active.collectAsState()
            val time by now.collectAsState()
            val picture by frame.collectAsState()
            val open by screens.open.collectAsState()
            LunaTheme {
                PhoneControl5WatchView(
                    frame = picture.takeIf { open != null },
                    session = session?.takeIf { it.way == ControlWay.SeparateScreen },
                    now = time,
                    onStop = { sessions.end(ControlEnd.Stopped) },
                    onClose = { finish() },
                )
            }
        }
    }

    // A frame only while a separate screen is open and Luna's Shizuku service is there: watching never starts it.
    private suspend fun pull() {
        if (screens.open.value == null) {
            frame.value = null
            return
        }
        val display = ways.shizuku as? PhoneControl5ShizukuDisplay ?: return
        if (!display.alive) return
        val jpeg = runCatching { display.frame(FRAME_EDGE, 60) }.getOrNull() ?: return
        if (jpeg.isEmpty()) return
        withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) }?.let { frame.value = it.asImageBitmap() }
    }

    private companion object {
        const val FRAME_MS = 250L
        const val FRAME_EDGE = 900
    }
}
