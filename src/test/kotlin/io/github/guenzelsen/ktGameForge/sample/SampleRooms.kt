package io.github.guenzelsen.ktGameForge.sample

import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.scene.BehaviorTypes
import io.github.guenzelsen.ktGameForge.scene.BodyTypes
import io.github.guenzelsen.ktGameForge.scene.ColliderShapes
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GeometryFile
import io.github.guenzelsen.ktGameForge.scene.GeometryTypes
import io.github.guenzelsen.ktGameForge.scene.LightKinds
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import java.util.UUID

/**
 * Builds rooms 3 to 5 of the linked-rooms game, one after the other along -Z behind the sample's finish hall:
 * throw a crate over a fence, stack crates to climb a ledge, and ride a platform up a ramp to the exit. Object ids
 * derive from names, so regenerating keeps scene diffs small. Room coordinates are local: +Z is the entrance side.
 */
class SampleRooms(
    private val materials: RoomMaterials,
    private val props: Map<String, () -> ObjectFile>,
) {
    companion object {
        /** Objects that close level 1's finish hall, with the ids the hand-built sample first gave them. */
        const val HALL_EXIT = "Final exit"
        const val HALL_BACK_WALL = "Finish back wall"
        private const val HALL_EXIT_ID = "c60516a0-4472-5b54-91f2-c673d68c248b"
        private const val HALL_BACK_WALL_ID = "6b002fef-0b64-59de-a5ab-cd6c7982f0fe"
        private const val HALL_BACK_Z = -40f
        private const val HALL_EXIT_Z = -35f
        private const val HALL_WALL_HEIGHT = 3f
        private val hallTint = listOf(0.42f, 0.47f, 0.52f)
        const val WIDTH = 16f
        const val LENGTH = 16f
        const val WALL_HEIGHT = 6f
        const val WALL_THICKNESS = 0.4f
        const val INNER_HALF_WIDTH = WIDTH / 2 - WALL_THICKNESS / 2
        const val HALF = 0.5f
        const val FENCE_HEIGHT = 3.6f
        const val LEDGE_HEIGHT = 3.4f
        const val DECK_HEIGHT = 2.4f
        const val ROOM_THREE_Z = -48f
        const val ROOM_FOUR_Z = -64f
        const val ROOM_FIVE_Z = -80f
        const val PLATFORM_TRAVEL = 5f
        const val DOOR_TRAVEL = 3.8f
        const val CHECKPOINT_SIZE = 2f
        private const val GLASS_OPACITY = 0.3f
        private val glassTint = listOf(0.6f, 0.85f, 0.95f)
        private val stoneTint = listOf(0.82f, 0.8f, 0.76f)
        private val crateTint = listOf(1f, 0.9f, 0.8f)
        private val plateTint = listOf(0.2f, 0.7f, 0.28f)
        private val doorTint = listOf(0.65f, 0.2f, 0.17f)
        private val checkpointTint = listOf(0.9f, 0.72f, 0.18f)
        private val exitTint = listOf(0.12f, 0.58f, 0.85f)
        private val platformTint = listOf(0.3f, 0.55f, 0.85f)
        private val rampTint = listOf(0.8f, 0.62f, 0.3f)
    }

    fun id(name: String): String = UUID.nameUUIDFromBytes("linked-rooms:$name".toByteArray()).toString()

    private fun renderer(
        color: List<Float>,
        textured: Boolean,
        crate: Boolean = false,
    ) = ComponentFile(
        type = ComponentTypes.MESH_RENDERER,
        color = color,
        texture =
            if (!textured) {
                null
            } else if (crate) {
                materials.crate
            } else {
                materials.stone
            },
        normalTexture =
            if (!textured) {
                null
            } else if (crate) {
                materials.crateNormal
            } else {
                materials.stoneNormal
            },
    )

    private fun body(kind: String) = ComponentFile(type = ComponentTypes.RIGID_BODY, body = kind, gravity = kind == BodyTypes.DYNAMIC)

    private fun solid(
        name: String,
        position: List<Float>,
        size: List<Float>,
        color: List<Float> = stoneTint,
        kind: String = BodyTypes.STATIC,
        textured: Boolean = true,
        crate: Boolean = false,
        extra: List<ComponentFile> = emptyList(),
        collider: ComponentFile = ComponentFile(type = ComponentTypes.COLLIDER),
        surface: ComponentFile = renderer(color, textured, crate),
    ): ObjectFile =
        ObjectFile(
            id = id(name),
            name = name,
            position = position,
            scale = size,
            texture = surface.texture,
            geometry = GeometryFile(GeometryTypes.CUBE),
            components = listOf(surface, collider, body(kind)) + extra,
        )

    /** A railing to look and throw over, with holes cut out of it and of its shadow. */
    private fun fence(
        name: String,
        position: List<Float>,
        size: List<Float>,
    ) = solid(
        name,
        position,
        size,
        surface = ComponentFile(type = ComponentTypes.MESH_RENDERER, texture = materials.fence, alphaMode = AlphaMode.MASK),
    )

    private fun glass(
        name: String,
        position: List<Float>,
        size: List<Float>,
    ) = solid(
        name,
        position,
        size,
        surface =
            ComponentFile(
                type = ComponentTypes.MESH_RENDERER,
                color = glassTint,
                specular = 1f,
                shininess = 128f,
                alphaMode = AlphaMode.BLEND,
                opacity = GLASS_OPACITY,
            ),
    )

    private fun trigger(
        name: String,
        position: List<Float>,
        size: List<Float>,
        color: List<Float>,
        behavior: ComponentFile,
        halfHeight: Float = HALF,
    ) = solid(
        name,
        position,
        size,
        color,
        BodyTypes.TRIGGER,
        textured = false,
        extra = listOf(behavior),
        collider = ComponentFile(type = ComponentTypes.COLLIDER, halfExtents = listOf(HALF, halfHeight, HALF)),
    )

    private fun crate(
        name: String,
        x: Float,
        z: Float,
    ) = solid(
        name,
        listOf(x, 0.6f, z),
        listOf(1f, 1f, 1f),
        crateTint,
        BodyTypes.DYNAMIC,
        crate = true,
        extra = listOf(ComponentFile(type = ComponentTypes.INTERACTABLE)),
    )

    private fun light(
        name: String,
        position: List<Float>,
    ) = ObjectFile(
        id = id(name),
        name = name,
        position = position,
        components =
            listOf(
                ComponentFile(
                    type = ComponentTypes.LIGHT,
                    lightKind = LightKinds.POINT,
                    intensity = 1.1f,
                    range = 24f,
                    color = listOf(1f, 0.82f, 0.6f),
                ),
            ),
    )

    private fun shell(
        label: String,
        z: Float,
    ): List<ObjectFile> =
        listOf(
            solid("$label floor", listOf(0f, -HALF, z), listOf(WIDTH, 1f, LENGTH)),
            solid("$label left wall", listOf(-WIDTH / 2, WALL_HEIGHT / 2, z), listOf(WALL_THICKNESS, WALL_HEIGHT, LENGTH)),
            solid("$label right wall", listOf(WIDTH / 2, WALL_HEIGHT / 2, z), listOf(WALL_THICKNESS, WALL_HEIGHT, LENGTH)),
        )

    private fun prop(
        name: String,
        x: Float,
        y: Float,
        z: Float,
        label: String,
        yaw: Float = 0f,
    ): ObjectFile = props.getValue(name)().let { it.copy(name = label, position = listOf(x, y, z), rotation = listOf(0f, yaw, 0f)) }

    /** The back wall and exit of level 1's finish hall. */
    fun hallEnd(): List<ObjectFile> =
        listOf(
            solid(
                HALL_BACK_WALL,
                listOf(0f, HALL_WALL_HEIGHT / 2, HALL_BACK_Z),
                listOf(WIDTH, HALL_WALL_HEIGHT, WALL_THICKNESS),
                hallTint,
                textured = false,
            ).copy(id = HALL_BACK_WALL_ID),
            trigger(
                HALL_EXIT,
                listOf(0f, 1f, HALL_EXIT_Z),
                listOf(CHECKPOINT_SIZE, CHECKPOINT_SIZE, CHECKPOINT_SIZE),
                exitTint,
                ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.EXIT),
            ).copy(id = HALL_EXIT_ID),
        )

    /** Builds level 2: rooms 3 to 5 and the wall behind its spawn. */
    fun build(): GeneratedRooms {
        val doors = listOf(id("Room 3 gate"))
        val checkpointIds = listOf(id("Room 3 checkpoint"), id("Room 4 checkpoint"))
        val objects =
            buildList {
                add(
                    solid(
                        "Room 3 entrance wall",
                        listOf(0f, WALL_HEIGHT / 2, ROOM_THREE_Z + LENGTH / 2),
                        listOf(WIDTH, WALL_HEIGHT, WALL_THICKNESS),
                    ),
                )
                addAll(roomThree())
                addAll(roomFour())
                addAll(roomFive())
            }
        return GeneratedRooms(objects, checkpointIds, doors)
    }

    /** Room 3: a fence splits the room; its gate opens only when a crate lands on the plate behind it. */
    private fun roomThree(): List<ObjectFile> {
        val z = ROOM_THREE_Z
        val fenceWidth = INNER_HALF_WIDTH - 1.6f
        return buildList {
            addAll(shell("Room 3", z))
            add(
                fence(
                    "Room 3 fence left",
                    listOf(-(1.6f + fenceWidth / 2), FENCE_HEIGHT / 2, z),
                    listOf(fenceWidth, FENCE_HEIGHT, WALL_THICKNESS),
                ),
            )
            add(
                fence(
                    "Room 3 fence right",
                    listOf(1.6f + fenceWidth / 2, FENCE_HEIGHT / 2, z),
                    listOf(fenceWidth, FENCE_HEIGHT, WALL_THICKNESS),
                ),
            )
            add(
                solid(
                    "Room 3 gate",
                    listOf(0f, FENCE_HEIGHT / 2, z),
                    listOf(3.2f, FENCE_HEIGHT, WALL_THICKNESS),
                    doorTint,
                    BodyTypes.KINEMATIC,
                    textured = false,
                    extra = listOf(ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.DOOR, travel = DOOR_TRAVEL)),
                ),
            )
            add(
                trigger(
                    "Room 3 plate",
                    listOf(0f, 0.12f, z - 5.8f),
                    listOf(6f, 0.24f, 4.4f),
                    plateTint,
                    ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.PRESSURE_PLATE, target = id("Room 3 gate")),
                    halfHeight = 2f,
                ),
            )
            add(glass("Room 3 glass pane", listOf(-5f, 1.3f, z + 3f), listOf(3f, 2.6f, 0.1f)))
            add(crate("Room 3 crate A", -2f, z + 5f))
            add(crate("Room 3 crate B", 2f, z + 6f))
            add(
                trigger(
                    "Room 3 checkpoint",
                    listOf(0f, 1f, z - 2.5f),
                    listOf(CHECKPOINT_SIZE, CHECKPOINT_SIZE, CHECKPOINT_SIZE),
                    checkpointTint,
                    ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.CHECKPOINT),
                ),
            )
            add(prop("Stone pillar", -7f, 0f, z + 6f, "Room 3 pillar left"))
            add(prop("Stone pillar", 7f, 0f, z + 6f, "Room 3 pillar right"))
            add(prop("Lamp post", -7f, 0f, z - 5f, "Room 3 lamp"))
            add(light("Room 3 light", listOf(0f, 5f, z)))
        }
    }

    /** Room 4: a ledge higher than one crate plus a jump; stacking two crates gets the player over it. */
    private fun roomFour(): List<ObjectFile> {
        val z = ROOM_FOUR_Z
        return buildList {
            addAll(shell("Room 4", z))
            add(solid("Room 4 ledge", listOf(0f, LEDGE_HEIGHT / 2, z), listOf(2 * INNER_HALF_WIDTH, LEDGE_HEIGHT, 2f)))
            add(crate("Room 4 crate A", -3f, z + 5f))
            add(crate("Room 4 crate B", 0f, z + 5f))
            add(crate("Room 4 crate C", 3f, z + 5f))
            add(
                trigger(
                    "Room 4 checkpoint",
                    listOf(0f, 1f, z - 4f),
                    listOf(CHECKPOINT_SIZE, CHECKPOINT_SIZE, CHECKPOINT_SIZE),
                    checkpointTint,
                    ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.CHECKPOINT),
                ),
            )
            add(prop("Stone pillar", -7f, 0f, z + 7f, "Room 4 pillar left"))
            add(prop("Stone pillar", 7f, 0f, z + 7f, "Room 4 pillar right"))
            add(prop("Crate pile", -6f, 0f, z - 5f, "Room 4 crate pile", yaw = 20f))
            add(light("Room 4 light", listOf(0f, 5f, z + 2f)))
        }
    }

    /** Room 5: a ramp up to a deck, a platform across the gap, and the exit on the far deck. */
    private fun roomFive(): List<ObjectFile> {
        val z = ROOM_FIVE_Z
        val deckAWidth = 4.8f
        val deckAX = -INNER_HALF_WIDTH + deckAWidth / 2
        val rampRun = 5f
        val deckBX = 6.4f
        return buildList {
            addAll(shell("Room 5", z))
            add(solid("Room 5 back wall", listOf(0f, WALL_HEIGHT / 2, z - LENGTH / 2), listOf(WIDTH, WALL_HEIGHT, WALL_THICKNESS)))
            add(solid("Room 5 deck A", listOf(deckAX, DECK_HEIGHT / 2, z - 2.4f), listOf(deckAWidth, DECK_HEIGHT, 10.8f)))
            add(
                ObjectFile(
                    id = id("Room 5 ramp"),
                    name = "Room 5 ramp",
                    position =
                        listOf(
                            deckAX,
                            DECK_HEIGHT / 2,
                            z + LENGTH / 2 - rampRun / 2 + 0.0f,
                        ),
                    rotation = listOf(0f, 90f, 0f),
                    scale = listOf(rampRun, DECK_HEIGHT, deckAWidth),
                    geometry = GeometryFile(GeometryTypes.WEDGE),
                    components =
                        listOf(
                            ComponentFile(type = ComponentTypes.MESH_RENDERER, color = rampTint),
                            ComponentFile(type = ComponentTypes.COLLIDER, shape = ColliderShapes.RAMP),
                            body(BodyTypes.STATIC),
                        ),
                ),
            )
            add(solid("Room 5 deck B", listOf(deckBX, DECK_HEIGHT / 2, z - 3.9f), listOf(2.8f, DECK_HEIGHT, 7.8f)))
            add(
                solid(
                    "Room 5 platform",
                    listOf(-1.5f, DECK_HEIGHT - 0.15f, z - 2f),
                    listOf(3f, 0.3f, 4f),
                    platformTint,
                    BodyTypes.KINEMATIC,
                    textured = false,
                    extra =
                        listOf(
                            ComponentFile(
                                type = ComponentTypes.BEHAVIOR,
                                behavior = BehaviorTypes.MOVING_PLATFORM,
                                travel = PLATFORM_TRAVEL,
                            ),
                        ),
                ),
            )
            add(
                trigger(
                    "Final exit",
                    listOf(deckBX, DECK_HEIGHT + 1f, z - 4f),
                    listOf(CHECKPOINT_SIZE, CHECKPOINT_SIZE, CHECKPOINT_SIZE),
                    exitTint,
                    ComponentFile(type = ComponentTypes.BEHAVIOR, behavior = BehaviorTypes.EXIT),
                ),
            )
            add(prop("Stone pillar", 7f, 0f, z + 6f, "Room 5 pillar"))
            add(prop("Lamp post", 2f, 0f, z + 6f, "Room 5 lamp"))
            add(light("Room 5 light", listOf(0f, 5.5f, z)))
        }
    }
}
