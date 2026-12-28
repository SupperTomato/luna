package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Star
import dev.hermeskotlin.designsystem.icons.Users
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.update.LocalSupportOffer
import org.jetbrains.compose.resources.stringResource

/** Where Luna's code lives: its source, a star, and problems reported. A star there helps other people find it. */
internal const val REPO_URL = "https://github.com/SupperTomato/luna"

/**
 * The people named on Settings › Contributors, by GitHub login. A job adds new contributors here and in the README
 * (.github/workflows/credits.yml), so keep each list as one `listOf`. Someone who asks to be taken off also goes in
 * that script's LEAVE_OFF (.github/scripts/update-credits.py), or the job adds them back.
 */
internal object Credits {
    val maintainers = listOf("SupperTomato")

    val contributors = listOf(
        "Giton22", "StavenCross", "AlexGreenUK", "StefanoHernandez", "Rockey011", "faultoverload", "jcrabapple",
        "asmodaydoescoding", "goetterbote2342", "oriolj", "0rcasec", "guberm", "matanrom", "jaffer1979", "vdexter221",
        "smhc", "maxdewald", "kiwipaulrob", "humbledude", "crabiosa", "ZeroOttantotto", "subhashhhhhh", "rusty4444",
        "lamahuissn-web", "danno131313", "Aquillum", "palominoz",
    )

    fun profile(login: String) = "https://github.com/$login"
}

/** Settings › Support: a star for Luna, and the people whose work is in it. */
@Composable
internal fun SupportSection(onOpenCredits: () -> Unit) {
    val open = rememberSupportLink()
    LunaGroup(stringResource(Res.string.settings_section_support), flat = true) {
        NavRow(
            title = stringResource(Res.string.settings_support_star),
            detail = stringResource(Res.string.settings_support_star_detail),
            icon = Glyphs.Star,
            onClick = { open(REPO_URL) },
        )
        NavRow(
            title = stringResource(Res.string.settings_credits),
            detail = stringResource(Res.string.settings_credits_detail),
            icon = Glyphs.Users,
            onClick = onOpenCredits,
        )
    }
}

/** Settings › Contributors: everyone in [Credits]; a tap opens their GitHub profile. */
@Composable
fun CreditsScreen(onBack: () -> Unit) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    CreditsView(onBack = onBack)
}

/** The page itself, without the back handler, so previews can draw it. */
@Composable
internal fun CreditsView(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val openProfile = { login: String -> uriHandler.openUri(Credits.profile(login)) }
    ScreenScaffold(stringResource(Res.string.settings_credits), onBack = onBack) {
        LunaStack {
            LunaPageNote(stringResource(Res.string.settings_credits_intro) + " " + stringResource(Res.string.moon_settings_credits_open))
            People(stringResource(Res.string.settings_credits_maintainers), Credits.maintainers, openProfile)
            People(stringResource(Res.string.settings_credits_contributors), Credits.contributors, openProfile)
            LunaGroup(null, flat = true) {
                NavRow(
                    title = stringResource(Res.string.settings_credits_all),
                    detail = stringResource(Res.string.settings_credits_all_detail),
                    icon = Glyphs.Users,
                    onClick = { uriHandler.openUri("$REPO_URL/graphs/contributors") },
                )
            }
        }
    }
}

/** Opens the link to give a star, and stops the sidebar card asking, since this person already answered it. */
@Composable
private fun rememberSupportLink(): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    val offer = LocalSupportOffer.current
    return { url ->
        uriHandler.openUri(url)
        offer.onDismiss()
    }
}

/** The people of one kind, their names run on one after another as the thanks at the end of a book are. Each opens with a tap. */
@Composable
private fun People(title: String, logins: List<String>, onOpen: (String) -> Unit) {
    if (logins.isEmpty()) return
    Column {
        LunaGroupLabel(title)
        // A press shows a little past the name on either side, so the first name of a line stands on the page's margin.
        FlowRow(Modifier.padding(horizontal = LunaRowInset - NAME_AIR)) {
            for (login in logins) {
                Text(
                    login,
                    style = Theme[typography][heading],
                    color = Theme[colors][text],
                    modifier = Modifier
                        .heightIn(min = MinTouchTarget)
                        .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                        .handCursor()
                        .clickable(role = Role.Button) { onOpen(login) }
                        .padding(horizontal = NAME_AIR)
                        .wrapContentHeight(),
                )
            }
        }
    }
}

/** The air on either side of a name: two names stand twice this apart. */
private val NAME_AIR = 8.dp
