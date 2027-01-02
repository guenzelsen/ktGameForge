package io.github.guenzelsen.ktGameForge.gui

/**
 * What the project overview shows in one frame.
 *
 * @property projects in the order of the list.
 * @property problem the last failure, or null.
 * @property notice the last result worth mentioning, or null.
 * @property activity what is running in the background, or null; most actions wait for it.
 * @property activityDetail the latest output of the running activity.
 * @property cancellable whether the running activity can be stopped.
 * @property canCreateCode whether an engine checkout is available that a new game can build against.
 */
data class ProjectOverviewState(
    val projects: List<ProjectSummary>,
    val problem: String?,
    val notice: String?,
    val activity: String?,
    val activityDetail: String?,
    val cancellable: Boolean,
    val canCreateCode: Boolean,
)
