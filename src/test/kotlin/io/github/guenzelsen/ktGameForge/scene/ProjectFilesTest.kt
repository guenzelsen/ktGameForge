package io.github.guenzelsen.ktGameForge.scene

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.assets.ProjectFiles
import io.github.guenzelsen.ktGameForge.assets.TextureImportOptions
import io.github.guenzelsen.ktGameForge.document.SceneFiles
import io.github.guenzelsen.ktGameForge.graphics.resource.AlphaMode
import io.github.guenzelsen.ktGameForge.graphics.resource.GraphicsResourceFactory
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshData
import io.github.guenzelsen.ktGameForge.graphics.resource.MeshResource
import io.github.guenzelsen.ktGameForge.graphics.resource.SkyboxResource
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureFilter
import io.github.guenzelsen.ktGameForge.graphics.resource.TextureResource
import io.github.guenzelsen.ktGameForge.gui.AssetReimporter
import io.github.guenzelsen.ktGameForge.gui.EditorSession
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class ProjectFilesTest {
    @TempDir lateinit var directory: Path

    @Test
    fun `gamepad support is on unless the project turns it off`() {
        val root = Files.createTempDirectory("gamepad-project")
        val project = ProjectFiles.create(root)
        assertTrue(ProjectFiles.open(root).gamepad)

        project.enableGamepad(false)
        assertFalse(ProjectFiles.open(root).gamepad)

        // A document from before the setting existed keeps gamepad support.
        val document = root.resolve(ProjectFiles.FILE_NAME)
        Files.writeString(document, Files.readString(document).replace(Regex(",\\s*\"gamepad\": false"), ""))
        assertTrue(ProjectFiles.open(root).gamepad)
    }

    @Test
    fun `missing diffuse texture leaves catalog unchanged`() {
        val source = directory.resolve("source")
        Files.createDirectories(source)
        Files.writeString(source.resolve("room.obj"), "mtllib room.mtl\no Room\nv 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n")
        Files.writeString(source.resolve("room.mtl"), "newmtl Wall\nmap_Kd missing.png\n")
        val project = ProjectFiles.create(directory.resolve("project"))
        val error = assertFailsWith<IllegalArgumentException> { project.importModel(source.resolve("room.obj")) }
        assertTrue(error.message!!.contains("Missing dependency 'missing.png'"))
        assertTrue(project.assets.isEmpty())
    }

    @Test
    fun `project IDs survive rename and relocation`() {
        val source = directory.resolve("source")
        Files.createDirectories(source.resolve("models"))
        Files.createDirectories(source.resolve("textures"))
        Files.writeString(
            source.resolve("models/crate.obj"),
            "mtllib crate.mtl\no Crate\nv 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nvt 1 0\nvt 0 1\nusemtl Wood\nf 1/1 2/2 3/3\n",
        )
        Files.writeString(source.resolve("models/crate.mtl"), "newmtl Wood\nKd 1 1 1\nmap_Kd ../textures/wood.png\n")
        Files.write(source.resolve("textures/wood.png"), byteArrayOf(1, 2, 3))
        val project = ProjectFiles.create(directory.resolve("original"))
        val model = project.importModel(source.resolve("models/crate.obj"))
        val texture = project.assets.single { it.type == ProjectFiles.TEXTURE }
        val modelRef = project.reference(model)
        val textureRef = project.reference(texture)
        project.rename(model.id, "Renamed crate")
        project.rename(texture.id, "Renamed wood")
        assertEquals(modelRef, project.reference(project.asset(model.id)))
        AssetManager(FakeFactory()).use { assets ->
            assets.project = project
            val obj = assets.modelObject(modelRef)
            assertEquals(textureRef, obj.children.single().textureRef)
            SceneFiles.write(project.startupScene, SceneFile(objects = listOf(ScenePersistence.captureObject(obj))))
        }
        val moved = directory.resolve("moved")
        Files.walk(project.root).use { paths ->
            paths.forEach { old ->
                val target = moved.resolve(project.root.relativize(old))
                if (Files.isDirectory(old)) Files.createDirectories(target) else Files.copy(old, target)
            }
        }
        val reopened = ProjectFiles.open(moved)
        AssetManager(FakeFactory()).use { assets ->
            assets.project = reopened
            val scene = Scene()
            ScenePersistence.apply(scene, SceneFiles.read(reopened.startupScene), assets)
            assertEquals(
                modelRef,
                scene.gameObjects
                    .single()
                    .children
                    .single()
                    .geometryRef
                    ?.path,
            )
            assertEquals(
                textureRef,
                scene.gameObjects
                    .single()
                    .children
                    .single()
                    .textureRef,
            )
            assertEquals("Renamed crate", reopened.asset(model.id).name)
        }
    }

    @Test
    fun `materials that use alpha get their own copy of a texture, also after reimport`() {
        val source = directory.resolve("leaf.png")
        Files.write(source, byteArrayOf(1, 2, 3))
        val project = ProjectFiles.create(directory.resolve("project"))
        val reference = project.reference(project.importTexture(source))
        val factory = FakeFactory()
        AssetManager(factory).use { assets ->
            assets.project = project
            val scene = Scene()
            val (solid, masked) =
                listOf(AlphaMode.OPAQUE, AlphaMode.MASK).map { mode ->
                    val renderer = ComponentFile(type = ComponentTypes.MESH_RENDERER, texture = reference, alphaMode = mode)
                    val file = ScenePersistence.captureObject(GameObject(null)).copy(components = listOf(renderer))
                    ScenePersistence.buildObject(file, assets).also(scene.gameObjects::add)
                }

            fun usesAlpha() = listOf(solid, masked).map { (it.texture as FakeTexture).usesAlpha }
            assertEquals(listOf(false, true), usesAlpha())

            val before = listOf(solid.texture, masked.texture)
            factory.failAlphaTexture = true
            assertFailsWith<IllegalStateException> { assets.reimport(reference, scene) }
            assertEquals(before, listOf(solid.texture, masked.texture))
            assertTrue(before.none { (it as FakeTexture).closed })

            factory.failAlphaTexture = false
            assets.reimport(reference, scene)
            assertEquals(listOf(false, true), usesAlpha())
            assertTrue(before.all { (it as FakeTexture).closed })

            val renderer = masked.component<MeshRenderer>()!!
            renderer.config = renderer.config.copy(alphaMode = AlphaMode.OPAQUE)
            assets.refreshTexture(masked)
            assertSame(solid.texture, masked.texture)
        }
    }

    @Test
    fun `a filter change that fails to load leaves the setting alone`() {
        val source = directory.resolve("leaf.png")
        Files.write(source, byteArrayOf(1, 2, 3))
        val project = ProjectFiles.create(directory.resolve("project"))
        val texture = project.importTexture(source)
        val factory = FakeFactory()
        AssetManager(factory).use { assets ->
            assets.project = project
            val scene = Scene()
            val editor = EditorSession(scene) { ScenePersistence.apply(scene, it, assets) }
            assets.texture(project.reference(texture), AlphaMode.MASK)

            fun filter() = TextureImportOptions.filter(ProjectFiles.open(project.root).asset(texture.id).settings)
            factory.failAlphaTexture = true
            assertFailsWith<IllegalStateException> { AssetReimporter.changeFilter(assets, editor, texture, TextureFilter.SMOOTH) }
            assertEquals(TextureFilter.PIXELATED, filter())

            factory.failAlphaTexture = false
            AssetReimporter.changeFilter(assets, editor, texture, TextureFilter.SMOOTH)
            assertEquals(TextureFilter.SMOOTH, filter())
        }
    }

    @Test
    fun `failed reimport retains live mesh`() {
        val source = directory.resolve("shape.obj")
        Files.writeString(source, "o Shape\nv 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n")
        val project = ProjectFiles.create(directory.resolve("project"))
        val model = project.importModel(source)
        val factory = FakeFactory()
        AssetManager(factory).use { assets ->
            assets.project = project
            val obj = assets.modelObject(project.reference(model))
            val scene = Scene().also { it.gameObjects.add(obj) }
            val original = obj.children.single().mesh
            Files.writeString(project.resolve(model.path), "o Changed\nv 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n")
            val changed = assertFailsWith<IllegalArgumentException> { assets.reimport(project.reference(model), scene) }
            assertTrue(changed.message!!.contains("removed or renamed"))
            assertSame(original, obj.children.single().mesh)
            Files.writeString(project.resolve(model.path), "o Shape\nv 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n")
            factory.failMesh = true
            assertFailsWith<IllegalStateException> { assets.reimport(project.reference(model), scene) }
            assertSame(original, obj.children.single().mesh)
            assertEquals(0, (original as FakeMesh).closed)
            factory.failMesh = false
            assets.reimport(project.reference(model), scene)
            assertEquals(1, original.closed)
            assertTrue(obj.children.single().mesh !== original)
        }
    }

    @Test
    fun `same filename imports receive separate catalog paths`() {
        val source = directory.resolve("same.png")
        Files.write(source, byteArrayOf(1))
        val project = ProjectFiles.create(directory.resolve("project"))
        val first = project.importTexture(source)
        val second = project.importTexture(source)
        assertTrue(first.path != second.path)
        assertTrue(Files.exists(project.resolve(first.path)))
        assertTrue(Files.exists(project.resolve(second.path)))
    }

    @Test
    fun `bundled classpath references load while a project is open`() {
        val project = ProjectFiles.create(directory.resolve("project"))
        val bundled =
            SceneFile(
                objects =
                    listOf(
                        ObjectFile(
                            id = Uuid.random().toString(),
                            name = "Bundled",
                            geometry = GeometryFile(GeometryTypes.MODEL, "models/cactus_tall.obj", 0),
                        ),
                    ),
            )
        AssetManager(FakeFactory()).use { assets ->
            assets.project = project
            val scene = Scene()
            ScenePersistence.apply(scene, bundled, assets)
            assertEquals(
                "models/cactus_tall.obj",
                scene.gameObjects
                    .first()
                    .geometryRef
                    ?.path,
            )
        }
    }

    private class FakeFactory : GraphicsResourceFactory {
        var failMesh = false
        var failAlphaTexture = false

        override fun createMesh(data: MeshData): MeshResource {
            if (failMesh) throw IllegalStateException("GPU upload failed")
            return FakeMesh(data)
        }

        override fun createTexture(filePath: String): TextureResource = FakeTexture(usesAlpha = false)

        override fun createTexture(
            filePath: String,
            filter: TextureFilter,
            usesAlpha: Boolean,
        ): TextureResource {
            check(!(usesAlpha && failAlphaTexture)) { "GPU upload failed" }
            return FakeTexture(usesAlpha)
        }

        override fun createSkybox(filePaths: List<String>): SkyboxResource = error("Unexpected skybox")
    }

    private class FakeTexture(
        val usesAlpha: Boolean,
    ) : TextureResource {
        var closed = false

        override fun close() {
            closed = true
        }
    }

    private class FakeMesh(
        data: MeshData,
    ) : MeshResource {
        override val min = Vector3f(0f)
        override val max = Vector3f(1f)
        override val color = data.color
        override val importedTexture = data.importedTexture
        var closed = 0

        override fun close() {
            closed++
        }
    }
}
