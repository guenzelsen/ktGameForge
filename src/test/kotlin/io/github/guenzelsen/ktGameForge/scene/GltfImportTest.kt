package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.AssetWatcher
import io.github.guenzelsen.ktGameForge.assets.ModelImportOptions
import io.github.guenzelsen.ktGameForge.assets.Project
import io.github.guenzelsen.ktGameForge.assets.ProjectAsset
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.graphics.resource.GraphicsResourceFactory
import io.github.guenzelsen.ktGameForge.graphics.resource.MaterialAlpha
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.gui.AssetReimporter
import io.github.guenzelsen.ktGameForge.gui.EditorSession
import io.github.guenzelsen.ktGameForge.io.ImportSettings
import io.github.guenzelsen.ktGameForge.io.ModelLoader
import io.github.guenzelsen.ktGameForge.io.UpAxis
import io.github.guenzelsen.ktGameForge.persistence.Prefabs
import io.github.guenzelsen.ktGameForge.persistence.ProjectExports
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GltfImportTest {
    @TempDir lateinit var directory: Path

    private fun project(name: String = "project") = ProjectFiles.create(directory.resolve(name))

    private fun prefab(
        project: Project,
        model: ProjectAsset,
    ): SceneFile = SceneFiles.read(project.resolve(project.asset(model.settings.getValue(ModelImportOptions.PREFAB)).path))

    private fun ObjectFile.find(name: String): ObjectFile =
        (listOf(this) + children).firstNotNullOf {
            if (it.name ==
                name
            ) {
                it
            } else if (it === this) {
                null
            } else {
                it.find(name)
            }
        }

    private fun ObjectFile.collider() = components.firstOrNull { it.type == ComponentTypes.COLLIDER }

    @Test
    fun `node transforms hierarchy and textures import into a linked prefab`() {
        val project = project()
        val model = project.importModel(GltfFixtures.writeExternal(directory.resolve("src")))
        assertEquals(listOf("Room/Wall", "Room/Floor"), model.meshNames)
        val root = prefab(project, model).objects.single()
        assertEquals("Room", root.name)
        assertEquals(listOf(1f, 0f, 0f), root.position)
        val wall = root.children.single { it.name == "Wall" }
        assertEquals(90f, wall.rotation[1], 0.1f)
        wall.scale.forEach { assertEquals(2f, it, 1e-4f) }
        assertEquals(listOf(0f, -1f, 0f), root.children.single { it.name == "Floor" }.position)
        assertEquals(GeometryTypes.MODEL, wall.geometry!!.type)
        assertEquals("Room/Wall", wall.geometry!!.meshName)
        assertNotNull(wall.collider())
        val texture = project.assets.single { it.type == ProjectFiles.TEXTURE }
        assertEquals(project.reference(texture), wall.texture)
        val tint = wall.components.first { it.type == ComponentTypes.MESH_RENDERER }.color
        assertEquals(0.7354f, tint[0], 1e-3f)
        assertEquals(0.5370f, tint[1], 1e-3f)
    }

    @Test
    fun `animated models import their clips as an animator on the prefab root`() {
        val project = project()
        val model = project.importModel(GltfFixtures.writeExternal(directory.resolve("src"), animated = true))
        val animator =
            prefab(project, model)
                .objects
                .single()
                .components
                .single { it.type == ComponentTypes.ANIMATOR }
        assertEquals(listOf("Lift"), animator.clips.map { it.name })
        assertEquals(
            2,
            animator.clips
                .single()
                .tracks.size,
        )
        assertTrue(animator.autoPlay)
        val off =
            project(
                "noanim",
            ).importModel(
                GltfFixtures.writeExternal(directory.resolve("src2"), animated = true),
                ModelImportOptions(importAnimations = false),
            )
        val plain = ProjectFiles.open(directory.resolve("noanim"))
        assertNull(
            prefab(plain, plain.assets.first { it.type == ProjectFiles.MODEL }).objects.single().components.firstOrNull {
                it.type ==
                    ComponentTypes.ANIMATOR
            },
        )
        assertEquals("false", off.settings[ModelImportOptions.IMPORT_ANIMATIONS])
    }

    @Test
    fun `collider generation honours the per node opt out and the global switch`() {
        val skipped =
            project(
                "skip",
            ).importModel(GltfFixtures.writeExternal(directory.resolve("a")), ModelImportOptions(skipColliders = setOf("Room/Floor")))
        val none =
            project(
                "none",
            ).importModel(GltfFixtures.writeExternal(directory.resolve("b")), ModelImportOptions(generateColliders = false))

        fun colliders(
            project: Project,
            model: ProjectAsset,
        ) = prefab(project, model).objects.single().children.associate {
            it.name to
                it.collider()
        }
        val projectA = ProjectFiles.open(directory.resolve("skip"))
        assertNotNull(colliders(projectA, projectA.assets.first { it.type == ProjectFiles.MODEL }).getValue("Wall"))
        assertNull(colliders(projectA, projectA.assets.first { it.type == ProjectFiles.MODEL }).getValue("Floor"))
        val projectB = ProjectFiles.open(directory.resolve("none"))
        assertTrue(colliders(projectB, projectB.assets.first { it.type == ProjectFiles.MODEL }).values.all { it == null })
        assertEquals("false", none.settings[ModelImportOptions.GENERATE_COLLIDERS])
        assertEquals("Room/Floor", skipped.settings[ModelImportOptions.SKIP_COLLIDERS])
    }

    @Test
    fun `scale and up axis adjust the root node`() {
        val scene = ModelLoader.loadScene(GltfFixtures.writeExternal(directory).toString(), ImportSettings(scale = 3f, upAxis = UpAxis.Z))
        val root = scene.nodes.first()
        assertEquals(3f, root.scale.x, 1e-3f)
        assertEquals(-90f, root.rotation.x, 0.1f)
        assertFailsWith<IllegalArgumentException> { ImportSettings(scale = 0f) }
    }

    @Test
    fun `glb embedded texture is extracted and cataloged`() {
        val project = project()
        val source = GltfFixtures.writeBinary(directory.resolve("src"))
        val model = project.importModel(source)
        val texture = project.assets.single { it.type == ProjectFiles.TEXTURE }
        assertTrue(texture.path.endsWith("room.textures/embedded_0.png"))
        assertTrue(Files.isRegularFile(project.resolve(texture.path)))
        assertEquals(
            project.reference(texture),
            prefab(project, model)
                .objects
                .single()
                .children
                .first()
                .texture,
        )
        assertTrue(Files.notExists(directory.resolve("src/room.textures")), "source folder must stay untouched")
    }

    @Test
    fun `missing buffer or image fails and leaves nothing behind`() {
        val project = project()
        val source = GltfFixtures.writeExternal(directory.resolve("src"))
        Files.delete(directory.resolve("src/room.bin"))
        assertTrue(assertFailsWith<IllegalArgumentException> { project.importModel(source) }.message!!.contains("room.bin"))
        Files.write(directory.resolve("src/room.bin"), ByteArray(104))
        Files.delete(directory.resolve("src/room.png"))
        assertTrue(assertFailsWith<IllegalArgumentException> { project.importModel(source) }.message!!.contains("room.png"))
        assertTrue(project.assets.isEmpty())
        val assetsFolder = project.root.resolve(ProjectFiles.ASSETS_DIRECTORY)
        assertTrue(Files.notExists(assetsFolder) || Files.list(assetsFolder).use { it.count() } == 0L)
    }

    @Test
    fun `unreadable model rolls back copied files`() {
        val project = project()
        val source = directory.resolve("src/broken.gltf")
        Files.createDirectories(source.parent)
        Files.writeString(source, "{\"asset\":{\"version\":\"2.0\"}}")
        assertFailsWith<RuntimeException> { project.importModel(source) }
        assertTrue(project.assets.isEmpty())
        assertTrue(Files.list(project.root.resolve(ProjectFiles.ASSETS_DIRECTORY)).use { it.count() } == 0L)
    }

    @Test
    fun `import settings survive reopening and bad values are rejected`() {
        val project = project()
        project.importModel(GltfFixtures.writeExternal(directory.resolve("src")), ModelImportOptions(ImportSettings(2f, UpAxis.Z)))
        val reopened = ProjectFiles.open(project.root)
        val options = ModelImportOptions.from(reopened.assets.first { it.type == ProjectFiles.MODEL }.settings)
        assertEquals(2f, options.settings.scale)
        assertEquals(UpAxis.Z, options.settings.upAxis)
        assertFailsWith<IllegalArgumentException> { ModelImportOptions.from(mapOf(ModelImportOptions.UP_AXIS to "W")) }
        assertFailsWith<IllegalArgumentException> { ModelImportOptions.from(mapOf(ModelImportOptions.SCALE to "big")) }
    }

    @Test
    fun `alpha mode, cutoff and opacity reach the generated prefab`() {
        val extras = ",\"alphaMode\":\"MASK\",\"alphaCutoff\":0.25"
        val project = project()
        val model = project.importModel(GltfFixtures.writeExternal(directory.resolve("src"), extras = extras))
        val renderers = renderers(prefab(project, model).objects)

        assertTrue(renderers.isNotEmpty())
        assertTrue(renderers.all { it.alphaMode == AlphaMode.MASK && it.alphaCutoff == 0.25f }, renderers.toString())
    }

    @Test
    fun `an opaque material keeps the default transparency`() {
        val scene = ModelLoader.loadScene(GltfFixtures.writeExternal(directory).toString())
        assertTrue(scene.meshes.all { (it.material?.alpha ?: MaterialAlpha()) == MaterialAlpha() })
    }

    private fun renderers(objects: List<ObjectFile>): List<ComponentFile> = objects.flatMap { obj -> obj.components.filter { it.type == ComponentTypes.MESH_RENDERER } + renderers(obj.children) }

    @Test
    fun `unused material maps are reported`() {
        val extras = ",\"normalTexture\":{\"index\":0},\"emissiveFactor\":[1,0,0]"
        val scene = ModelLoader.loadScene(GltfFixtures.writeExternal(directory, extras = extras).toString())
        assertTrue(scene.warnings.none { "normal map" in it }, "normal maps are rendered now: ${scene.warnings}")
        assertTrue(scene.warnings.any { "emissive" in it })
        assertNotNull(
            scene.meshes
                .first()
                .material
                ?.normalTexture,
        )
    }

    @Test
    fun `relocated project reopens with the same geometry and textures`() {
        val project = project("original")
        val model = project.importModel(GltfFixtures.writeBinary(directory.resolve("src")))
        val root =
            Prefabs.instantiate(
                prefab(project, model),
                project.reference(project.asset(model.settings.getValue(ModelImportOptions.PREFAB))),
            )
        SceneFiles.write(project.startupScene, SceneFile(objects = listOf(root)))
        val moved = directory.resolve("moved")
        directory.resolve("original").toFile().copyRecursively(moved.toFile())
        val reopened = ProjectFiles.open(moved)
        AssetManager(Factory()).use { assets ->
            assets.project = reopened
            val scene = Scene()
            ScenePersistence.apply(scene, SceneFiles.read(reopened.startupScene), assets)
            val wall = scene.objects().first { it.name == "Wall" }
            assertEquals(2f, wall.transform.scale.x, 1e-4f)
            assertNotNull(wall.mesh)
            assertNotNull(wall.texture)
            assertEquals("Room", wall.transform.parent.let { scene.objects().first { o -> o.transform === it }.name })
        }
        assertTrue(ProjectExports.validate(reopened).isEmpty(), ProjectExports.validate(reopened).toString())
    }

    @Test
    fun `export carries buffers and images and blocks when one disappears`() {
        val project = project()
        val model = project.importModel(GltfFixtures.writeExternal(directory.resolve("src")))
        val reference = project.reference(project.asset(model.settings.getValue(ModelImportOptions.PREFAB)))
        SceneFiles.write(project.startupScene, SceneFile(objects = listOf(Prefabs.instantiate(prefab(project, model), reference))))
        val exported = ProjectExports.export(project, directory.resolve("exported"))
        val modelPath = model.path.substringBeforeLast('/')
        assertTrue(Files.isRegularFile(exported.resolve("$modelPath/room.bin")))
        assertTrue(Files.isRegularFile(exported.resolve("$modelPath/room.png")))
        Files.delete(project.resolve("$modelPath/room.bin"))
        assertTrue(ProjectExports.validate(project).any { "room.bin" in it })
    }

    @Test
    fun `reimport accepts added nodes and rejects removed or renamed ones`() {
        val project = project()
        val model = project.importModel(GltfFixtures.writeExternal(directory.resolve("src")))
        val reference = project.reference(model)
        val file = project.resolve(model.path)
        val folder = file.parent
        AssetManager(Factory()).use { assets ->
            assets.project = project
            val scene = Scene()
            val root =
                Prefabs.instantiate(
                    prefab(project, model),
                    project.reference(project.asset(model.settings.getValue(ModelImportOptions.PREFAB))),
                )
            ScenePersistence.apply(scene, SceneFile(objects = listOf(root)), assets)
            val before = prefab(project, model).objects.single().id

            GltfFixtures.writeExternal(folder, nodes = GltfFixtures.ROOM.map { if (it.name == "Wall") it.copy(name = "Barrier") else it })
            val renamed = assertFailsWith<IllegalArgumentException> { assets.reimport(reference, scene) }
            assertTrue("removed or renamed" in renamed.message!!, renamed.message)
            assertEquals(listOf("Room/Wall", "Room/Floor"), project.asset(model.id).meshNames)

            GltfFixtures.writeExternal(
                folder,
                nodes =
                    GltfFixtures.ROOM.filter { it.name != "Floor" }.map {
                        it.copy(
                            children =
                                it.children.filter { c ->
                                    c !=
                                        2
                                },
                        )
                    },
            )
            assertFailsWith<IllegalArgumentException> { assets.reimport(reference, scene) }

            val extra = GltfFixtures.ROOM.toMutableList()
            extra[0] = extra[0].copy(children = listOf(1, 2, 3))
            extra.add(GltfFixtures.Node("Lamp", "\"translation\":[0,3,0]", mesh = true))
            GltfFixtures.writeExternal(folder, nodes = extra)
            assets.reimport(reference, scene)
            assertEquals(listOf("Room/Wall", "Room/Floor", "Room/Lamp"), project.asset(model.id).meshNames)
            val regenerated = prefab(project, model).objects.single()
            assertEquals(before, regenerated.id)
            assertEquals(3, regenerated.children.size)
        }
    }

    @Test
    fun `watcher reports a changed file once after it settles and ignores untouched assets`() {
        val project = project()
        val model = project.importModel(GltfFixtures.writeExternal(directory.resolve("src")))
        val watcher = AssetWatcher()
        assertTrue(watcher.poll(project).isEmpty(), "first poll only records a baseline")
        assertTrue(watcher.poll(project).isEmpty())
        val buffer = project.resolve(model.path).resolveSibling("room.bin")
        Files.write(buffer, ByteArray(104) { 1 })
        Files.setLastModifiedTime(
            buffer,
            java.nio.file.attribute.FileTime
                .fromMillis(System.currentTimeMillis() + 5_000),
        )
        assertTrue(watcher.poll(project).isEmpty(), "a fresh change waits one poll to settle")
        assertEquals(listOf(model.id), watcher.poll(project).map { it.id })
        assertTrue(watcher.poll(project).isEmpty(), "a settled change is reported once")
    }

    @Test
    fun `failed reimport keeps the working asset and its prefab`() {
        val project = project()
        val model = project.importModel(GltfFixtures.writeExternal(directory.resolve("src")))
        val file = project.resolve(model.path)
        AssetManager(Factory()).use { assets ->
            assets.project = project
            val scene = Scene()
            ScenePersistence.apply(
                scene,
                SceneFile(
                    objects =
                        listOf(
                            Prefabs.instantiate(
                                prefab(project, model),
                                project.reference(project.asset(model.settings.getValue(ModelImportOptions.PREFAB))),
                            ),
                        ),
                ),
                assets,
            )
            val wall = scene.objects().first { it.name == "Wall" }
            val original = wall.mesh
            Files.writeString(file, "not json")
            assertFailsWith<RuntimeException> { assets.reimport(project.reference(model), scene) }
            assertTrue(wall.mesh === original)
            assertEquals(listOf("Room/Wall", "Room/Floor"), project.asset(model.id).meshNames)
        }
    }

    @Test
    fun `compound rotation and mirrored nodes keep their world matrix`() {
        val q = Quaternionf().rotateXYZ(Math.toRadians(30.0).toFloat(), Math.toRadians(45.0).toFloat(), Math.toRadians(60.0).toFloat())
        val nodes =
            listOf(
                GltfFixtures.Node("Root", "\"rotation\":[${q.x},${q.y},${q.z},${q.w}],\"translation\":[1,2,3]", children = listOf(1)),
                GltfFixtures.Node("Mirror", "\"scale\":[-1,2,3]", mesh = true),
            )
        val scene = ModelLoader.loadScene(GltfFixtures.writeExternal(directory, nodes = nodes).toString())

        fun local(node: io.github.guenzelsen.ktGameForge.io.ModelNode) =
            Matrix4f()
                .translate(node.position)
                .rotateX(Math.toRadians(node.rotation.x.toDouble()).toFloat())
                .rotateY(Math.toRadians(node.rotation.y.toDouble()).toFloat())
                .rotateZ(Math.toRadians(node.rotation.z.toDouble()).toFloat())
                .scale(node.scale)
        val root = local(scene.nodes[0])
        val expectedRoot = Matrix4f().translate(1f, 2f, 3f).rotate(q)
        val expectedMirror = Matrix4f(expectedRoot).scale(-1f, 2f, 3f)
        val actual = Matrix4f(root).mul(local(scene.nodes[1]))
        val a = FloatArray(16).also(actual::get)
        val e = FloatArray(16).also(expectedMirror::get)
        for (i in 0 until 16) assertEquals(e[i], a[i], 1e-3f, "element $i")
    }

    @Test
    fun `base color factor is converted from linear to sRGB`() {
        val color =
            ModelLoader
                .loadScene(GltfFixtures.writeExternal(directory).toString())
                .meshes
                .first()
                .color
        assertEquals(0.7354f, color.x, 1e-3f)
        assertEquals(0.5370f, color.y, 1e-3f)
        assertEquals(1f, color.z, 1e-3f)
    }

    @Test
    fun `import report surfaces unused material maps`() {
        val extras = ",\"emissiveFactor\":[1,0,0]"
        val imported = project().importModelReport(GltfFixtures.writeExternal(directory.resolve("src"), extras = extras))
        assertTrue(imported.warnings.any { "emissive" in it }, imported.warnings.toString())
    }

    @Test
    fun `normal map is cataloged and referenced by the prefab mesh renderer`() {
        val extras = ",\"normalTexture\":{\"index\":0}"
        val project = project()
        val imported = project.importModelReport(GltfFixtures.writeExternal(directory.resolve("src"), extras = extras))
        assertTrue(imported.warnings.none { "normal map" in it }, imported.warnings.toString())
        val prefab = project.assets.first { it.type == ProjectFiles.PREFAB }
        val renderers =
            SceneFiles
                .read(project.resolve(prefab.path))
                .objects
                .flatMap(::flatten)
                .flatMap { it.components }
                .filter { it.type == ComponentTypes.MESH_RENDERER }
        assertTrue(renderers.isNotEmpty() && renderers.all { it.normalTexture != null }, renderers.toString())
    }

    private fun flatten(root: ObjectFile): List<ObjectFile> = listOf(root) + root.children.flatMap(::flatten)

    @Test
    fun `source edits update linked instances while overrides survive`() {
        val project = project()
        val model = project.importModel(GltfFixtures.writeExternal(directory.resolve("src")))
        val folder = project.resolve(model.path).parent
        val link = project.reference(project.asset(model.settings.getValue(ModelImportOptions.PREFAB)))
        AssetManager(Factory()).use { assets ->
            assets.project = project
            val scene = Scene()
            val editor = EditorSession(scene) { ScenePersistence.apply(scene, it, assets) }
            editor.create(ScenePersistence.buildObject(Prefabs.instantiate(prefab(project, model), link), assets))
            editor.commit()
            scene
                .objects()
                .first { it.name == "Floor" }
                .transform.position
                .set(5f, 5f, 5f)
            editor.commit()
            val edited =
                GltfFixtures.ROOM
                    .map {
                        if (it.name ==
                            "Wall"
                        ) {
                            it.copy(extra = "\"translation\":[0,7,0]", mesh = true)
                        } else {
                            it
                        }
                    }.toMutableList()
            edited[0] = edited[0].copy(children = listOf(1, 2, 3))
            edited.add(GltfFixtures.Node("Lamp", "\"translation\":[0,3,0]", mesh = true))
            GltfFixtures.writeExternal(folder, nodes = edited)
            Files.setLastModifiedTime(
                folder.resolve("room.gltf"),
                java.nio.file.attribute.FileTime.fromMillis(
                    System.currentTimeMillis() + 9_000,
                ),
            )
            AssetReimporter.reimport(assets, editor, project.asset(model.id))
            assertEquals(
                7f,
                scene
                    .objects()
                    .first { it.name == "Wall" }
                    .transform.position.y,
                1e-4f,
            )
            assertTrue(scene.objects().any { it.name == "Lamp" })
            assertEquals(
                5f,
                scene
                    .objects()
                    .first { it.name == "Floor" }
                    .transform.position.x,
                1e-4f,
            )
        }
    }

    private class Factory : GraphicsResourceFactory {
        override fun createMesh(data: MeshData): MeshResource =
            object : MeshResource {
                override val min = Vector3f(0f)
                override val max = Vector3f(1f)
                override val color = data.color
                override val importedTexture = data.importedTexture

                override fun close() {}
            }

        override fun createTexture(filePath: String): TextureResource =
            object : TextureResource {
                override fun close() {}
            }

        override fun createSkybox(filePaths: List<String>): SkyboxResource = error("Unexpected skybox")
    }
}
