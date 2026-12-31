package io.github.guenzelsen.ktGameForge.document

import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import io.github.guenzelsen.ktGameForge.io.FileTextStore
import io.github.guenzelsen.ktGameForge.io.TextStore
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.Components
import io.github.guenzelsen.ktGameForge.scene.GeometryTypes
import io.github.guenzelsen.ktGameForge.scene.LightKinds
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.PlayerSettings
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import java.nio.file.Path
import kotlin.uuid.Uuid

/** Reads, writes, and validates scene documents. */
object SceneFiles {
    private const val VECTOR_COMPONENTS = 3
    private const val QUATERNION_COMPONENTS = 4
    private const val SKYBOX_FACES = 6
    private const val MAXIMUM_SHADOW_BIAS = 0.05f
    private const val MAXIMUM_SLOPE_DEGREES = 89f
    private val shadowResolutions = setOf(512, 1024, 2048, 4096)
    private val gson = GsonBuilder().registerTypeAdapter(ComponentFile::class.java, ComponentFileCodec).setPrettyPrinting().create()

    /** Reads and validates a scene file from [store]. */
    fun read(
        path: Path,
        store: TextStore = FileTextStore,
    ): SceneFile =
        try {
            decode(store.read(path))
        } catch (error: java.io.IOException) {
            throw IllegalArgumentException("Could not read scene '$path': ${error.message}", error)
        }

    /** Validates and writes a scene file to [store]. */
    fun write(
        path: Path,
        file: SceneFile,
        store: TextStore = FileTextStore,
    ) {
        validate(file)
        store.write(path, encode(file))
    }

    /** Validates and serializes a scene to JSON. */
    fun encode(file: SceneFile): String {
        validate(file)
        return gson.toJson(file)
    }

    /** Parses and validates scene JSON. */
    fun decode(json: String): SceneFile {
        val parsed =
            try {
                gson.fromJson(json, SceneFile::class.java)
            } catch (
                error: JsonParseException,
            ) {
                throw IllegalArgumentException("Invalid scene JSON: ${error.message}", error)
            }
        requireNotNull(parsed) { "Scene file is empty" }
        return try {
            parsed.also(::validate)
        } catch (error: NullPointerException) {
            throw IllegalArgumentException("Scene contains null for a required field", error)
        }
    }

    /** Rejects player body and movement values that would make the controller unstable. */
    private fun validatePlayer(player: PlayerSettings) {
        val values =
            listOf(
                player.radius,
                player.height,
                player.eyeHeight,
                player.walkSpeed,
                player.jumpSpeed,
                player.slopeLimitDegrees,
                player.stepHeight,
                player.snapDistance,
                player.coyoteSeconds,
                player.pushSpeed,
            )
        require(values.all(Float::isFinite)) { "Invalid player settings" }
        require(
            player.radius > 0f && player.height >= 2f * player.radius && player.eyeHeight in 0f..player.height,
        ) { "Invalid player body" }
        require(player.slopeLimitDegrees in 0f..MAXIMUM_SLOPE_DEGREES) { "Invalid player slope limit" }
        require(player.walkSpeed >= 0f && player.jumpSpeed >= 0f && player.pushSpeed >= 0f) { "Invalid player speed" }
        require(player.stepHeight >= 0f && player.snapDistance >= 0f && player.coyoteSeconds >= 0f) { "Invalid player step settings" }
    }

    private fun validateAnimator(c: ComponentFile) {
        require(c.speed.isFinite()) { "Animator speed must be finite" }
        require(
            c.clips.map { it.name }.let { names ->
                names.all(String::isNotBlank) && names.distinct().size == names.size
            },
        ) { "Animator clips need unique names" }
        require(c.clip.isEmpty() || c.clips.any { it.name == c.clip }) { "Animator clip '${c.clip}' does not exist" }
        c.clips.forEach { clip ->
            require(clip.duration.isFinite() && clip.duration > 0f) { "Clip '${clip.name}' needs a positive duration" }
            require(
                clip.events.all {
                    it.time.isFinite() && it.time in 0f..clip.duration && it.name.isNotBlank()
                },
            ) { "Clip '${clip.name}' has an invalid event" }
            clip.tracks.forEach { track ->
                listOf(
                    track.position to VECTOR_COMPONENTS,
                    track.scale to VECTOR_COMPONENTS,
                    track.rotation to QUATERNION_COMPONENTS,
                ).forEach { (keys, size) ->
                    require(
                        keys.all {
                            it.value.size == size && it.value.all(Float::isFinite) && it.time.isFinite()
                        },
                    ) { "Clip '${clip.name}' has an invalid keyframe" }
                    require(
                        keys.zipWithNext().all { (a, b) ->
                            a.time < b.time
                        },
                    ) { "Clip '${clip.name}' keyframes must be strictly ordered by time" }
                }
            }
        }
    }

    /** Rejects malformed scene data before loading or saving. */
    fun validate(file: SceneFile) {
        require(file.version == SceneFile.CURRENT_VERSION) {
            "Unsupported scene version ${file.version}; expected ${SceneFile.CURRENT_VERSION}"
        }
        file.settings?.let {
            require(it.spawn.size == VECTOR_COMPONENTS && it.spawn.all(Float::isFinite)) { "Invalid player spawn" }
            require(
                it.objectives.all { objective ->
                    objective.text.isNotBlank() &&
                        listOfNotNull(objective.doorId, objective.checkpointId).all { id -> runCatching { Uuid.parse(id) }.isSuccess }
                },
            ) { "Invalid objective" }
            require(it.exitText.isNotBlank() && it.completionText.isNotBlank()) { "Objective status text is empty" }
            require(it.shadowResolution in shadowResolutions) { "Invalid shadow resolution" }
            require(
                it.shadowBias.isFinite() && it.shadowBias in 0f..MAXIMUM_SHADOW_BIAS && it.shadowExtent.isFinite() && it.shadowExtent > 0f,
            ) { "Invalid shadow settings" }
            require(it.fogColor.size == VECTOR_COMPONENTS && it.fogColor.all { c -> c.isFinite() && c in 0f..1f }) { "Invalid fog colour" }
            require(it.fogStart.isFinite() && it.fogEnd.isFinite() && it.fogStart >= 0f && it.fogEnd > it.fogStart) {
                "Fog end must be beyond fog start"
            }
            it.music?.let(::assetPath)
            validatePlayer(it.player)
        }
        ComponentProperties.validateSchema()
        val ids = HashSet<Uuid>()

        fun check(objectFile: ObjectFile) {
            val id =
                try {
                    Uuid.parse(objectFile.id)
                } catch (
                    error: Exception,
                ) {
                    throw IllegalArgumentException("Invalid object ID '${objectFile.id}'", error)
                }
            require(ids.add(id)) { "Duplicate object ID $id" }
            require(
                objectFile.position.size == VECTOR_COMPONENTS &&
                    objectFile.rotation.size == VECTOR_COMPONENTS &&
                    objectFile.scale.size == VECTOR_COMPONENTS,
            ) { "Object $id needs three transform values per vector" }
            require(
                (objectFile.position + objectFile.rotation + objectFile.scale).all { it.isFinite() },
            ) { "Object $id has a nonfinite transform" }
            objectFile.geometry?.let { geometry ->
                when (geometry.type) {
                    GeometryTypes.CUBE, GeometryTypes.WEDGE -> Unit
                    GeometryTypes.FLOOR ->
                        require(
                            geometry.size.let { it != null && it.isFinite() && it > 0f },
                        ) { "Floor size must be positive" }
                    GeometryTypes.MODEL -> {
                        val modelPath = geometry.path
                        require(modelPath != null && geometry.mesh.let { it != null && it >= 0 }) { "Model needs a path and mesh index" }
                        assetPath(modelPath)
                    }
                    else -> throw IllegalArgumentException("Unknown geometry type '${geometry.type}'")
                }
            }
            objectFile.texture?.let(::assetPath)
            objectFile.prefabSourceId?.let { val _ = Uuid.parse(it) }
            objectFile.prefabLink?.let { link ->
                if (!java.nio.file.Path
                        .of(link.asset)
                        .isAbsolute
                ) {
                    assetPath(link.asset)
                }
                require(objectFile.prefabSourceId == link.base.id) { "Prefab root source ID mismatch" }
                require(link.base.prefabLink == null && link.base.prefabSourceId == null) { "Invalid prefab baseline" }
                require(link.base.children.none { it.prefabLink != null || it.prefabSourceId != null }) { "Invalid prefab baseline child" }
            }
            objectFile.components.let { components ->
                require(components.map { it.type }.distinct().size == components.size) { "Duplicate component type on $id" }
                components.forEach { c ->
                    require(c.type in ComponentTypes.ALL) { "Unknown component '${c.type}'" }
                    require(c.body in BodyTypes.ALL) { "Unknown body type '${c.body}'" }
                    require(c.lightKind in LightKinds.ALL) { "Unknown light type" }
                    require(c.center.size == VECTOR_COMPONENTS && c.center.all(Float::isFinite)) { "Invalid collider center" }
                    require(
                        c.halfExtents.size == VECTOR_COMPONENTS && c.halfExtents.all { it.isFinite() && it > 0f },
                    ) { "Collider extents must be positive" }
                    require(
                        c.color.size == VECTOR_COMPONENTS && c.color.all { it.isFinite() && it in 0f..1f },
                    ) { "Invalid component color" }
                    require(
                        listOf(c.range, c.distance, c.shininess).all { it.isFinite() && it > 0f },
                    ) { "Component ranges must be positive" }
                    require(listOf(c.intensity, c.specular, c.travel).all { it.isFinite() && it >= 0f }) { "Invalid component value" }
                    if (c.type == ComponentTypes.BEHAVIOR) validateBehavior(c)
                    if (c.type == ComponentTypes.ANIMATOR) validateAnimator(c)
                    validateAlpha(c)
                    c.target?.let { val _ = Uuid.parse(it) }
                    c.texture?.let(::assetPath)
                    c.normalTexture?.let(::assetPath)
                    c.sound?.let(::assetPath)
                    require(c.volume.isFinite() && c.volume in 0f..1f) { "Sound volume must be between 0 and 1" }
                }
            }
            objectFile.children.forEach(::check)
        }
        file.objects.forEach(::check)

        fun linked(root: ObjectFile) {
            if (root.prefabLink != null) {
                val sources = HashSet<String>()

                fun collect(node: ObjectFile) {
                    node.prefabSourceId?.let { require(sources.add(it)) { "Duplicate prefab source ID $it" } }
                    if (node !== root) require(node.prefabLink == null) { "Nested prefabs are not supported" }
                    node.children.forEach(::collect)
                }
                collect(root)
            } else {
                root.children.forEach(::linked)
            }
        }
        file.objects.forEach(::linked)
        file.skybox?.let { paths ->
            require(paths.size == SKYBOX_FACES) { "Skybox needs six image paths" }
            paths.forEach(::assetPath)
        }
    }

    private fun validateBehavior(c: ComponentFile) {
        require(Components.knownBehavior(c.behavior)) { "Unknown behavior '${c.behavior}'" }
        // Gson leaves an explicit null in place despite the declared type.
        @Suppress("SENSELESS_COMPARISON")
        require(c.custom != null) { "Behavior settings must be an object" }
        val declared = Components.settings(c.behavior).associateBy { it.name }
        c.custom.forEach { (name, value) ->
            val setting = requireNotNull(declared[name]) { "Behavior '${c.behavior}' has no setting '$name'" }
            require(setting.accepts(value)) { "Setting '$name' of '${c.behavior}' needs a ${setting.type.name.lowercase()}" }
        }
    }

    private fun validateAlpha(c: ComponentFile) {
        // Gson leaves an unknown enum name as null despite the declared type.
        @Suppress("SENSELESS_COMPARISON")
        require(c.alphaMode != null) { "Unknown alpha mode" }
        require(c.alphaCutoff in 0f..1f && c.opacity in 0f..1f) { "Alpha cutoff and opacity must be between 0 and 1" }
    }

    /** Checks that a classpath asset path stays within the asset catalog. */
    fun assetPath(path: String): String {
        if (path.startsWith("asset:")) {
            try {
                val _ = Uuid.parse(path.removePrefix("asset:"))
            } catch (
                error: IllegalArgumentException,
            ) {
                throw IllegalArgumentException("Invalid asset ID '$path'", error)
            }
            return path
        }
        require(
            path.isNotBlank() &&
                !path.startsWith('/') &&
                !path.contains('\\') &&
                path.split('/').all { it != ".." && it != "." && it.isNotBlank() },
        ) { "Invalid asset path '$path'" }
        return path
    }
}
