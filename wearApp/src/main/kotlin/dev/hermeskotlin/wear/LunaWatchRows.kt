package dev.hermeskotlin.wear

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text

/** A page's name in the serif, under the clock, with a quiet [line] beneath it for what there is to know about the page. */
@Composable
internal fun WatchHeading(title: String, line: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WatchGutter.onDial).padding(top = 4.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, Modifier.semantics { heading() }, style = serif(18, line = 22), textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (!line.isNullOrBlank()) Text(line, style = sans(12, color = InkQuiet), textAlign = TextAlign.Center)
    }
}

/** The name of a part of a page, quiet, in the serif, on the margin of the rows under it. */
@Composable
internal fun WatchPart(name: String) {
    Text(
        name,
        Modifier.fillMaxWidth().padding(horizontal = WatchGutter.onDial).padding(top = 12.dp, bottom = 2.dp).semantics { heading() },
        style = serif(16, InkQuiet),
    )
}

/**
 * One line of a list, on the page itself: a [title] and a quiet [line] on the margin, and at the far end what it is or does
 * ([end], a [StateMoon] or a sign). No pane and no divider, the air between two rows tells them apart. [picked] makes it
 * one of a choice, for a screen reader; [lead] is the world of something that has one. A [line] that can be read in full
 * where the row leads may be cut after [lineMost] lines.
 */
@Composable
internal fun WatchRow(
    title: String,
    onClick: () -> Unit,
    line: String? = null,
    lineInk: Color = InkQuiet,
    lineMost: Int = 2,
    picked: Boolean? = null,
    enabled: Boolean = true,
    lead: (@Composable () -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = WatchGutter.onDial - RowReach)
            .clip(WatchRowShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (picked != null) selected = picked }
            .heightIn(min = WatchTarget.onDial)
            .padding(horizontal = RowReach, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = sans(14, FontWeight.SemiBold, if (enabled || picked == true) Ink else InkQuiet, line = 17),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!line.isNullOrBlank()) Text(line, style = sans(12, color = lineInk), maxLines = lineMost, overflow = TextOverflow.Ellipsis)
        }
        if (end != null) Box(Modifier.width(15.dp.onDial), contentAlignment = Alignment.Center) { end() }
    }
}

/** The sign at the end of a row that leads somewhere or starts something, in the column the small moons stand in. */
@Composable
internal fun RowSign(@DrawableRes icon: Int) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(15.dp.onDial), tint = InkQuiet)
}

/** Something one would say, in the serif: a tap says it. [actionLabel] is what the tap does, for a screen reader. */
@Composable
internal fun WatchSaying(words: String, actionLabel: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = WatchGutter.onDial - RowReach)
            .clip(WatchRowShape)
            .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick)
            .heightIn(min = WatchTarget.onDial)
            .padding(horizontal = RowReach, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(words, style = serif(17, line = 21))
    }
}

/**
 * The one thing on a page that needs the user now, on a pane of its own: something is wrong, and a tap tries again or puts
 * it away. It is said in the page's own ink; the small dark moon at its end says that it is trouble.
 */
@Composable
internal fun WatchNotice(words: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = WatchGutter.onDial - RowReach)
            .clip(WatchKeyShape)
            .background(Pane)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .heightIn(min = WatchTarget.onDial)
            .padding(horizontal = RowReach, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(words, Modifier.weight(1f), style = sans(13, line = 17))
        Box(Modifier.width(15.dp.onDial), contentAlignment = Alignment.Center) { StateMoon(MoonState.Gone) }
    }
}

/** Quiet words, as wide as what they stand in: what isn't there, what the page waits for, or in [ink] what went wrong. */
@Composable
internal fun WatchQuiet(words: String, ink: Color = InkQuiet) {
    Text(
        words,
        Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = sans(13, color = ink, line = 17),
        textAlign = TextAlign.Center,
    )
}

/** A page with nothing in it yet: a thin crescent, and in the serif what isn't there. */
@Composable
internal fun WatchNothing(words: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WatchGutter.onDial, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RealMoon(Modifier.size(40.dp.onDial), phase = NothingYet)
        Text(words, style = serif(17, line = 21), textAlign = TextAlign.Center)
    }
}

/** The last thin crescent before a new moon. */
private val NothingYet = WatchMoonPhase(litFraction = 0.10, waxing = false)

/**
 * A chat on its way: two still bars where its words will stand. Still, because a light crossing them would keep the watch
 * awake for nothing. The first of a list has a [label], which a screen reader says; the others are silent.
 */
@Composable
internal fun WatchRowOnItsWay(label: String? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(WatchTarget.onDial)
            .padding(horizontal = WatchGutter.onDial)
            .clearAndSetSemantics { if (label != null) contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(96.dp.onDial, 9.dp).background(SoftKey, CircleShape))
        Box(Modifier.size(62.dp.onDial, 7.dp).background(Pane, CircleShape))
    }
}
