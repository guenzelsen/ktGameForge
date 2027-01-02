package io.github.guenzelsen.ktGameForge.core

import io.github.guenzelsen.ktGameForge.assets.GameRepository
import io.github.guenzelsen.ktGameForge.assets.ProjectFolders
import io.github.guenzelsen.ktGameForge.assets.ProjectTemplate
import io.github.guenzelsen.ktGameForge.graphics.port.GraphicsPort
import io.github.guenzelsen.ktGameForge.gui.EditorPreferences
import io.github.guenzelsen.ktGameForge.gui.EngineCheckout
import io.github.guenzelsen.ktGameForge.gui.GuiSystem
import io.github.guenzelsen.ktGameForge.gui.ProjectOverviewActions
import io.github.guenzelsen.ktGameForge.gui.ProjectOverviewPanel
import io.github.guenzelsen.ktGameForge.gui.ProjectOverviewState
import io.github.guenzelsen.ktGameForge.gui.ProjectSummary
import io.github.guenzelsen.ktGameForge.input.api.InputState
import io.github.guenzelsen.ktGameForge.kernel.Time
import io.github.guenzelsen.ktGameForge.platform.api.WindowPort
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException

/**
 * The screen before a project is open. Projects without code start in this process; games with their own code need their
 * own build, so they start as another process.
 *
 * @param problem why the previously chosen project could not be started.
 */
class ProjectOverview(
    private val window: WindowPort,
    private val gui: GuiSystem,
    private val input: InputState,
    private val graphics: GraphicsPort,
    private val preferences: EditorPreferences = EditorPreferences(),
    private var problem: String? = null,
) {
    private companion object {
        const val POLL_INTERVAL_NANOSECONDS = 200_000_000L
    }

    private val engine = EngineCheckout.find()
    private val panel = ProjectOverviewPanel(gui.uiScale, engine?.parent ?: Path.of(System.getProperty("user.home")))
    private val actions =
        ProjectOverviewActions(
            open = { attempt { open(it.root, it.repository) } },
            play = { attempt { play(it) } },
            remove = { attempt { preferences.removeProject(it.root) } },
            create = { title, parent, withCode, template -> attempt { create(title, parent, withCode, template) } },
            addExisting = { attempt { addExisting(it) } },
            scan = { attempt { scan(it) } },
            cancelActivity = ::cancelProcess,
            dismissProblem = { problem = null },
        )
    private var projects = summaries()
    private var notice: String? = null
    private var process: GameProcess? = null
    private var processTitle = ""
    private var lastPoll = 0L
    private var scanning: CompletableFuture<List<Path>>? = null
    private var chosen: ProjectLaunch? = null

    /** Shows the overview until a project is chosen for this process; null when the user closes it or a game's editor took over. */
    fun run(): ProjectLaunch? {
        prepareWindow()
        Time.init()
        process.use { process ->
            while (chosen == null && !window.shouldClose()) {
                runFrame()
                finishScan()
                if (followProcess()) return null
            }
            if (chosen == null && process?.task == GameTask.EDITOR) process?.cancel()
            return chosen
        }
    }

    /** Undoes what the previous session did to the shared window and ImGui context. */
    private fun prepareWindow() {
        window.cancelClose()
        window.onResize { _, _ -> }
        window.setFullscreen(false)
        window.setVsync(true)
        input.setCursorMode(false)
        input.gamepadEnabled = true
        gui.dockSpace = false
        gui.detachLayout()
        gui.gamepadNavigation = false
        gui.keyboardNavigation = true
    }

    private fun runFrame() {
        Time.update()
        input.poll()
        window.updateTitleWithFPS()
        gui.update(Time.deltaTime) { gui.feedGamepad(input) }
        graphics.beginFrame(gui.framebufferWidth(), gui.framebufferHeight())
        panel.draw(state(), actions)
        gui.render()
        input.update()
        window.present()
        window.pollEvents()
    }

    private fun state(): ProjectOverviewState {
        val running = process
        return ProjectOverviewState(
            projects = projects,
            problem = problem,
            notice = notice,
            activity =
                when {
                    scanning != null -> "Searching for projects..."
                    running == null -> null
                    running.task == GameTask.EDITOR -> "Building $processTitle and starting its editor..."
                    else -> "Building and running $processTitle..."
                },
            activityDetail = running?.lastLine,
            cancellable = running != null,
            canCreateCode = engine != null,
        )
    }

    /** Runs a button's [action] and shows its failure; the list may have changed either way. */
    private fun attempt(action: () -> Unit) {
        problem = null
        notice = null
        try {
            action()
        } catch (error: Exception) {
            problem = error.message ?: error.toString()
        }
        projects = summaries()
    }

    private fun summaries() = preferences.data.projects.map { ProjectSummary.of(Path.of(it)) }

    private fun open(
        root: Path,
        repository: GameRepository?,
    ) {
        if (repository == null) {
            chosen = ProjectLaunch(root, play = false)
        } else {
            start(root, repository, GameTask.EDITOR)
        }
    }

    private fun play(project: ProjectSummary) {
        val repository = project.repository
        if (repository == null) {
            chosen = ProjectLaunch(project.root, play = true)
        } else {
            start(project.root, repository, GameTask.PLAY)
        }
    }

    private fun start(
        root: Path,
        repository: GameRepository,
        task: GameTask,
    ) {
        processTitle = ProjectSummary.of(root).title
        process = GameProcess(repository, root, task, preferences.logsDirectory)
    }

    private fun create(
        title: String,
        parent: String,
        withCode: Boolean,
        template: ProjectTemplate,
    ) {
        val project = ProjectFolders.create(ProjectFolders.path(parent), title, engine.takeIf { withCode }, template)
        runCatching { preferences.openedProject(project.root) }
            .onFailure { problem = "Created ${project.title}, but the project list could not be saved: ${it.message}" }
        open(project.root, GameRepository.of(project.root).takeIf { withCode })
    }

    private fun addExisting(path: String) {
        val project = ProjectFolders.existing(ProjectFolders.path(path))
        preferences.addProjects(listOf(project.root))
        notice = "Added ${project.title}"
    }

    private fun scan(folder: String) {
        val path = ProjectFolders.path(folder)
        scanning = CompletableFuture.supplyAsync { ProjectFolders.scan(path) }
    }

    private fun finishScan() {
        val scan = scanning?.takeIf { it.isDone } ?: return
        scanning = null
        attempt {
            val found =
                try {
                    scan.join()
                } catch (error: CompletionException) {
                    throw error.cause as? Exception ?: error
                }
            val before = preferences.data.projects.size
            preferences.addProjects(found)
            notice = "Projects found: ${found.size}, newly added: ${preferences.data.projects.size - before}"
        }
    }

    /** Returns true once a game's own editor is on screen, so this window can go. */
    private fun followProcess(): Boolean {
        val running = process ?: return false
        val now = System.nanoTime()
        if (running.running && now - lastPoll < POLL_INTERVAL_NANOSECONDS) return false
        lastPoll = now
        // Read after checking, so the last lines of an ended process are included.
        val ended = !running.running
        running.poll()
        if (running.task == GameTask.EDITOR && running.editorReady) return true
        if (!ended) return false
        running.close()
        process = null
        if (running.failed) {
            problem = "$processTitle stopped with an error. Full output: ${running.log}\n\n${running.tail}"
        }
        return false
    }

    private fun cancelProcess() {
        process?.cancel()
        process?.close()
        process = null
        notice = "Stopped $processTitle"
    }
}
