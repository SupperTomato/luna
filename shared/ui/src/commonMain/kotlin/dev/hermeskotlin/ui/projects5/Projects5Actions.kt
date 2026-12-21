package dev.hermeskotlin.ui.projects5

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.projects.Project

/** This port's rows in a project's options: its pinboard. */
@Composable
internal fun Projects5ProjectActions(gateway: GatewayUrl, profile: String?, project: Project, dismiss: () -> Unit) {
    Projects5PinnedAction(gateway, profile, project, dismiss)
}
