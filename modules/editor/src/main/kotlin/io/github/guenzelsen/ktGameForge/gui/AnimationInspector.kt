package io.github.guenzelsen.ktGameForge.gui

import imgui.ImGui
import imgui.type.ImString
import io.github.guenzelsen.ktGameForge.animation.AnimationClip
import io.github.guenzelsen.ktGameForge.animation.ClipEditing
import io.github.guenzelsen.ktGameForge.animation.ClipEvent
import io.github.guenzelsen.ktGameForge.animation.Interpolation
import io.github.guenzelsen.ktGameForge.animation.LoopMode
import io.github.guenzelsen.ktGameForge.scene.Animator
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.GameObject
import org.joml.Vector3f
import java.util.IdentityHashMap

/**
 * Minimal keyframe editor for an [Animator]: clip selection, a time scrubber, and recording the transform of any object
 * in the owner's subtree. Scrubbing only previews a pose; [restore] puts the authored transforms back before anything
 * is saved, undone or played.
 */
class AnimationInspector {
    private class Rest(
        val position: Vector3f,
        val rotation: Vector3f,
        val scale: Vector3f,
    )

    private companion object {
        const val SELF_LABEL = "(this object)"
        const val DEFAULT_DURATION = 1f
        const val MAXIMUM_DURATION = 600f
        const val MAXIMUM_SPEED = 20f
        const val NAME_LIMIT = 64
        const val NEW_CLIP_PREFIX = "clip"
        const val DEFAULT_EVENT_NAME = "event"
        const val TIME_FORMAT = "%.2fs"
        const val EVENT_TIME_FORMAT = "%.2fs  %s"
    }

    private val rest = IdentityHashMap<GameObject, Rest>()
    private var owner: GameObject? = null
    private var time = 0f
    private var target = ""
    private var holdPreview = false
    private val eventName = ImString(DEFAULT_EVENT_NAME, NAME_LIMIT)

    /** Puts every previewed object back to its authored transform. */
    fun restore() {
        rest.forEach { (obj, pose) ->
            obj.transform.position.set(pose.position)
            obj.transform.rotation.set(pose.rotation)
            obj.transform.scale.set(pose.scale)
        }
        rest.clear()
    }

    /** Draws the animator controls and returns the edited settings. */
    fun render(
        obj: GameObject,
        settings: ComponentFile,
    ): ComponentFile {
        var c = settings
        if (owner !== obj) {
            restore()
            owner = obj
            time = 0f
            target = ""
        }
        if (ImGui.beginCombo("Clip", c.clip.ifEmpty { "None" })) {
            c.clips.forEach { if (ImGui.selectable(it.name, it.name == c.clip)) c = c.copy(clip = it.name) }
            ImGui.endCombo()
        }
        if (ImGui.button("New clip")) {
            val name =
                generateSequence(c.clips.size + 1) { it + 1 }.map { "$NEW_CLIP_PREFIX$it" }.first { n ->
                    c.clips.none { it.name == n }
                }
            c = c.copy(clips = c.clips + AnimationClip(name, DEFAULT_DURATION), clip = name)
        }
        val clip = c.clips.firstOrNull { it.name == c.clip }
        if (clip == null) {
            ImGui.textWrapped("Create a clip, then record keys.")
            return c
        }
        ImGui.sameLine()
        if (ImGui.button("Delete clip")) {
            restore()
            val remaining = c.clips - clip
            return c.copy(clips = remaining, clip = remaining.firstOrNull()?.name.orEmpty())
        }
        if (ImGui.beginCombo("Loop", c.loopMode.name)) {
            LoopMode.entries.forEach { if (ImGui.selectable(it.name)) c = c.copy(loopMode = it) }
            ImGui.endCombo()
        }
        c = c.copy(speed = ComponentInspector.number("Speed", c.speed, -MAXIMUM_SPEED, MAXIMUM_SPEED))
        if (ImGui.checkbox("Play on start", c.autoPlay)) c = c.copy(autoPlay = !c.autoPlay)
        var edited =
            clip.copy(
                duration =
                    ComponentInspector.number(
                        "Duration",
                        clip.duration,
                        maxOf(ClipEditing.KEY_EPSILON, ClipEditing.lastTime(clip)),
                        MAXIMUM_DURATION,
                    ),
            )

        ImGui.separator()
        val paths = subtree(obj)
        if (target !in paths.keys) target = ""
        if (ImGui.beginCombo("Animated object", paths.getValue(target))) {
            paths.forEach { (path, label) -> if (ImGui.selectable(label, path == target)) target = path }
            ImGui.endCombo()
        }
        val seconds = floatArrayOf(time.coerceIn(0f, edited.duration))
        if (ImGui.sliderFloat("Time", seconds, 0f, edited.duration)) time = seconds[0]
        val scrubbing = ImGui.isItemActive()
        if (ImGui.checkbox("Hold preview (release to edit)", holdPreview)) holdPreview = !holdPreview
        if (scrubbing || holdPreview) preview(obj, edited, time) else restore()

        val animated = Animator.resolve(obj, target)
        if (animated == null) {
            ImGui.textWrapped("Object '$target' was not found below this object.")
        } else {
            if (ImGui.button("Record key at time")) {
                restore()
                val t = animated.transform
                edited = ClipEditing.record(edited, target, time, t.position, t.rotation, t.scale)
            }
            ImGui.sameLine()
            if (ImGui.button("Delete key at time")) edited = ClipEditing.delete(edited, target, time)
        }
        ClipEditing.keyTimes(edited, target).forEach { key ->
            val label = TIME_FORMAT.format(key)
            if (ImGui.selectable(label, kotlin.math.abs(key - time) < ClipEditing.KEY_EPSILON)) time = key
            ImGui.sameLine()
            val stepped =
                edited.tracks
                    .firstOrNull { it.target == target }
                    ?.position
                    ?.firstOrNull {
                        kotlin.math.abs(it.time - key) <
                            ClipEditing.KEY_EPSILON
                    }?.interpolation ==
                    Interpolation.STEP
            if (ImGui.smallButton((if (stepped) "step" else "linear") + "##$key")) {
                edited = ClipEditing.interpolate(edited, target, key, if (stepped) Interpolation.LINEAR else Interpolation.STEP)
            }
        }

        ImGui.separator()
        ImGui.inputText("Event name", eventName)
        if (ImGui.button("Add event at time") && eventName.get().isNotBlank()) {
            edited =
                edited.copy(events = (edited.events + ClipEvent(time.coerceIn(0f, edited.duration), eventName.get())).sortedBy { it.time })
        }
        edited.events.toList().forEachIndexed { index, event ->
            ImGui.text(EVENT_TIME_FORMAT.format(event.time, event.name))
            ImGui.sameLine()
            if (ImGui.smallButton("Remove##event$index")) edited = edited.copy(events = edited.events - event)
        }
        return c.copy(clips = c.clips.map { if (it.name == clip.name) edited else it })
    }

    private fun subtree(root: GameObject): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        result[""] = SELF_LABEL

        // Animator.resolve splits on '/' and takes the first sibling of a name, so other objects are unreachable.
        fun visit(
            node: GameObject,
            path: String,
        ): Unit =
            node.children.forEach { child ->
                if ('/' in child.name || node.children.first { it.name == child.name } !== child) return@forEach
                val childPath = if (path.isEmpty()) child.name else "$path/${child.name}"
                result.putIfAbsent(childPath, childPath)
                visit(child, childPath)
            }
        visit(root, "")
        return result
    }

    private fun preview(
        obj: GameObject,
        clip: AnimationClip,
        seconds: Float,
    ) {
        clip.tracks.forEach { track ->
            val node = Animator.resolve(obj, track.target) ?: return@forEach
            if (node !in rest) rest[node] = Rest(Vector3f(node.transform.position), Vector3f(node.transform.rotation), Vector3f(node.transform.scale))
        }
        obj.component<Animator>()?.apply(obj, clip, seconds)
    }
}
