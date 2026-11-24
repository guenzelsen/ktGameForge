package com.kotlin.game.engine.sample

import com.kotlin.game.engine.assets.ModelImportOptions
import com.kotlin.game.engine.assets.Project
import com.kotlin.game.engine.assets.ProjectAsset
import com.kotlin.game.engine.assets.ProjectFiles
import com.kotlin.game.engine.document.SceneFiles
import com.kotlin.game.engine.gameplay.GameplayModule
import com.kotlin.game.engine.persistence.Prefabs
import com.kotlin.game.engine.scene.ObjectFile
import com.kotlin.game.engine.scene.ObjectiveSettings
import com.kotlin.game.engine.scene.SceneFile
import com.kotlin.game.engine.scene.SceneSettings
import java.nio.file.Files
import java.nio.file.Path

/**
 * Developer tool that extends `samples/linked-rooms` with three glTF-prop rooms. Run `./gradlew generateSample`.
 * Re-running keeps imported assets (found by name) and rewrites the generated scene objects and objectives.
 */
object SampleGenerator {
    private const val STONE = "stone-wall.png"
    private const val STONE_NORMAL = "stone-wall-normal.png"
    private const val CRATE = "crate-wood.png"
    private const val CRATE_NORMAL = "crate-wood-normal.png"
    private const val PROP_STONE = "prop-stone.png"
    private const val PROP_STONE_NORMAL = "prop-stone-normal.png"
    private const val GENERATED_PREFIX = "Room "
    private val removedFinishObjects = setOf("Finish back wall", "Final exit")
    private val generatedNames = setOf("Hall checkpoint")

    /** Entry point: the project folder is the first argument. */
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 1) { "Usage: SampleGenerator <project folder>" }
        GameplayModule.register()
        generate(ProjectFiles.open(Path.of(args[0])))
    }

    /** Imports missing props and textures into [project] and rewrites its startup scene. */
    fun generate(project: Project) {
        val work = Files.createTempDirectory("sample-generator")
        try {
            SampleTextures.write(SampleTextures.stone(), work.resolve(STONE))
            SampleTextures.write(SampleTextures.stoneNormal(), work.resolve(STONE_NORMAL))
            SampleTextures.write(SampleTextures.crate(), work.resolve(CRATE))
            SampleTextures.write(SampleTextures.crateNormal(), work.resolve(CRATE_NORMAL))
            SampleTextures.write(SampleTextures.stone(), work.resolve(PROP_STONE))
            SampleTextures.write(SampleTextures.stoneNormal(), work.resolve(PROP_STONE_NORMAL))
            val textures =
                listOf(STONE, STONE_NORMAL, CRATE, CRATE_NORMAL).associateWith { name ->
                    project.reference(project.assets.firstOrNull { it.name == name } ?: project.importTexture(work.resolve(name)))
                }
            val materials =
                RoomMaterials(
                    textures.getValue(STONE),
                    textures.getValue(STONE_NORMAL),
                    textures.getValue(CRATE),
                    textures.getValue(CRATE_NORMAL),
                )
            val props = importProps(project, work)
            val rooms = SampleRooms(materials, props)
            val generated = rooms.build()
            val scene = SceneFiles.read(project.startupScene)
            val kept =
                scene.objects.filterNot {
                    it.name in removedFinishObjects ||
                        it.name in generatedNames ||
                        it.name.startsWith(GENERATED_PREFIX)
                }
            val exit = scene.objects.first { it.name == "Final exit" }
            val finish = generated.objects.firstOrNull { it.name == "Final exit" }?.let { exit.copy(position = it.position) } ?: exit
            val midpoint = kept.first { it.name == "Midpoint checkpoint" }
            val settings =
                (scene.settings ?: SceneSettings()).copy(
                    objectives = objectives(kept, midpoint, generated),
                    exitText = "All gates are open. Reach the blue exit.",
                    fogEnabled = true,
                    fogStart = 22f,
                    fogEnd = 75f,
                )
            val withoutExit = generated.objects.filterNot { it.name == "Final exit" }
            SceneFiles.write(project.startupScene, scene.copy(objects = kept + withoutExit + finish, settings = settings))
        } finally {
            Files.walk(work).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
        }
    }

    /** The catalog name an imported prop gets: its file name without extension. */
    private fun fileStem(name: String) = name.replace(' ', '-').lowercase()

    private fun objectives(
        kept: List<ObjectFile>,
        midpoint: ObjectFile,
        generated: GeneratedRooms,
    ): List<ObjectiveSettings> {
        val roomGates = kept.filter { it.name.startsWith("Puzzle room") }.map { room -> room.children.first { it.name == "Gate" }.id }
        return listOf(
            ObjectiveSettings("Room 1: place the crate on the green plate to open the gate.", roomGates[0], midpoint.id),
            ObjectiveSettings("Room 2: place the next crate on its plate.", roomGates[1], generated.hallCheckpointId),
            ObjectiveSettings("Room 3: throw a crate over the fence onto the plate.", generated.doorIds[0], generated.roomCheckpointIds[0]),
            ObjectiveSettings("Room 4: stack crates to climb onto the ledge.", null, generated.roomCheckpointIds[1]),
            ObjectiveSettings("Room 5: ride the platform to the blue exit."),
        )
    }

    /** Imports the glTF props (once per name) and returns factories for fresh linked instances. */
    private fun importProps(
        project: Project,
        work: Path,
    ): Map<String, () -> ObjectFile> {
        val definitions =
            mapOf(
                "Stone pillar" to
                    PropPart(
                        "Pillar",
                        children =
                            listOf(
                                PropPart("Base", listOf(0f, 0.2f, 0f), listOf(1.1f, 0.4f, 1.1f)),
                                PropPart("Shaft", listOf(0f, 2.5f, 0f), listOf(0.7f, 4.2f, 0.7f)),
                                PropPart("Capital", listOf(0f, 4.8f, 0f), listOf(1.1f, 0.4f, 1.1f)),
                            ),
                    ),
                "Lamp post" to
                    PropPart(
                        "Lamp",
                        children =
                            listOf(
                                PropPart("Post", listOf(0f, 1.1f, 0f), listOf(0.15f, 2.2f, 0.15f)),
                                PropPart("Head", listOf(0f, 2.35f, 0f), listOf(0.5f, 0.3f, 0.5f)),
                            ),
                    ),
                "Crate pile" to
                    PropPart(
                        "Pile",
                        children =
                            listOf(
                                PropPart("Bottom left", listOf(-0.55f, 0.5f, 0f), listOf(1f, 1f, 1f)),
                                PropPart("Bottom right", listOf(0.55f, 0.5f, 0f), listOf(1f, 1f, 1f)),
                                PropPart("Top", listOf(0f, 1.5f, 0f), listOf(1f, 1f, 1f)),
                            ),
                    ),
            )
        return definitions.mapValues { (name, root) ->
            val existing = project.assets.firstOrNull { it.name == fileStem(name) && it.type == ProjectFiles.MODEL }
            val model: ProjectAsset =
                existing ?: project
                    .importModel(
                        PropModels.write(work.resolve(fileStem(name)), fileStem(name), root, PROP_STONE, PROP_STONE_NORMAL).also {
                            Files.copy(work.resolve(PROP_STONE), it.parent.resolve(PROP_STONE))
                            Files.copy(work.resolve(PROP_STONE_NORMAL), it.parent.resolve(PROP_STONE_NORMAL))
                        },
                    ).let { imported -> project.assets.first { it.id == imported.id } }
            val prefab =
                project.asset(
                    requireNotNull(project.asset(model.id).settings[ModelImportOptions.PREFAB]) {
                        "Prop '$name' produced no prefab"
                    },
                )
            val file: SceneFile = SceneFiles.read(project.resolve(prefab.path))
            val reference = project.reference(prefab);
            { Prefabs.instantiate(file, reference) }
        }
    }
}
