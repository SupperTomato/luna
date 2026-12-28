package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Star
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.update.LocalSupportOffer
import org.jetbrains.compose.resources.stringResource

/** Where Luna's code lives: its source, a star, and problems reported. A star there helps other people find it. */
internal const val REPO_URL = "https://github.com/SupperTomato/luna"

/** Settings › Support: a star for Luna. */
@Composable
internal fun SupportSection() {
    val open = rememberSupportLink()
    LunaGroup(stringResource(Res.string.settings_section_support), flat = true) {
        NavRow(
            title = stringResource(Res.string.settings_support_star),
            detail = stringResource(Res.string.settings_support_star_detail),
            icon = Glyphs.Star,
            onClick = { open(REPO_URL) },
        )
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
