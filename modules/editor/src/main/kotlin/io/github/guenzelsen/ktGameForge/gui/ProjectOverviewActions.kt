package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.assets.ProjectTemplate

/** What the buttons of the project overview do. Paths are passed as typed. */
class ProjectOverviewActions(
    val open: (ProjectSummary) -> Unit,
    val play: (ProjectSummary) -> Unit,
    val remove: (ProjectSummary) -> Unit,
    val create: (title: String, parent: String, withCode: Boolean, template: ProjectTemplate) -> Unit,
    val addExisting: (path: String) -> Unit,
    val scan: (folder: String) -> Unit,
    val cancelActivity: () -> Unit,
    val dismissProblem: () -> Unit,
)
