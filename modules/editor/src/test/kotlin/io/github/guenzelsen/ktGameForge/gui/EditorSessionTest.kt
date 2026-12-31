package io.github.guenzelsen.ktGameForge.gui

import io.github.guenzelsen.ktGameForge.assets.AssetManager
import io.github.guenzelsen.ktGameForge.kernel.RunMode
import io.github.guenzelsen.ktGameForge.math.Transform
import io.github.guenzelsen.ktGameForge.persistence.Prefabs
import io.github.guenzelsen.ktGameForge.persistence.ScenePersistence
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import io.github.guenzelsen.ktGameForge.scene.ComponentTypes
import io.github.guenzelsen.ktGameForge.scene.GameObject
import io.github.guenzelsen.ktGameForge.scene.GeometryFile
import io.github.guenzelsen.ktGameForge.scene.ObjectFile
import io.github.guenzelsen.ktGameForge.scene.RigidBody
import io.github.guenzelsen.ktGameForge.scene.Scene
import io.github.guenzelsen.ktGameForge.scene.SceneFile
import io.github.guenzelsen.ktGameForge.testing.UnusedGraphicsResources
import org.joml.Matrix4f
import org.junit.jupiter.api.Test
import java.nio.file.Files
import kotlin.test.*
import kotlin.uuid.Uuid

class EditorSessionTest {
    private fun withSession(test: (Scene, EditorSession) -> Unit) {
        AssetManager(UnusedGraphicsResources).use { assets ->
            val scene = Scene()
            val session = EditorSession(scene) { ScenePersistence.apply(scene, it, assets) }
            test(scene, session)
        }
    }

    @Test fun `create rename delete and undo restore stable ids and saved state`() =
        withSession { scene, editor ->
            val obj = GameObject(null, name = "Room")
            editor.create(obj)
            editor.markSaved()
            editor.edit {
                obj.name = "Renamed"
                obj.transform.position.x = 4f
                obj.components.add(RigidBody(ComponentFile(type = ComponentTypes.RIGID_BODY)))
            }
            assertTrue(editor.dirty)
            editor.undo()
            assertEquals("Room", editor.selected!!.name)
            assertEquals(obj.id, editor.selected!!.id)
            assertFalse(editor.dirty)
            editor.redo()
            assertEquals(
                4f,
                editor.selected!!
                    .transform.position.x,
            )
            editor.delete()
            assertTrue(scene.gameObjects.isEmpty())
            editor.undo()
            assertEquals(obj.id, scene.gameObjects.single().id)
            assertTrue(
                scene.gameObjects
                    .single()
                    .component<RigidBody>()!!
                    .config.gravity,
            )
        }

    @Test fun `timeline preview never reaches history or the saved scene`() =
        withSession { scene, editor ->
            val obj = GameObject(null, name = "Mover")
            editor.create(obj)
            editor.markSaved()
            val inspector = AnimationInspector()
            editor.restorePreview = inspector::restore
            // A previewed pose is applied by the inspector; any snapshot must put the authored transform back first.
            val clip =
                io.github.guenzelsen.ktGameForge.animation.ClipEditing.record(
                    io.github.guenzelsen.ktGameForge.animation
                        .AnimationClip("c", 1f),
                    "",
                    1f,
                    org.joml.Vector3f(9f, 0f, 0f),
                    org.joml.Vector3f(),
                    org.joml.Vector3f(1f, 1f, 1f),
                )
            obj.setComponents(listOf(ComponentFile(type = ComponentTypes.ANIMATOR, clips = listOf(clip), clip = "c", autoPlay = false)))
            editor.commit()
            editor.markSaved()
            val previewRest = ScenePersistence.capture(scene)
            val method =
                AnimationInspector::class.java.getDeclaredMethod(
                    "preview",
                    GameObject::class.java,
                    io.github.guenzelsen.ktGameForge.animation.AnimationClip::class.java,
                    Float::class.javaPrimitiveType,
                )
            method.isAccessible = true
            method.invoke(inspector, obj, clip, 1f)
            assertEquals(9f, obj.transform.position.x)
            editor.commit()
            assertEquals(0f, obj.transform.position.x)
            assertFalse(editor.dirty)
            method.invoke(inspector, obj, clip, 1f)
            assertEquals(previewRest, editor.snapshot())
        }

    @Test fun `recording a key is one undoable edit`() =
        withSession { _, editor ->
            val obj = GameObject(null, name = "Mover")
            obj.setComponents(
                listOf(
                    ComponentFile(
                        type = ComponentTypes.ANIMATOR,
                        clips =
                            listOf(
                                io.github.guenzelsen.ktGameForge.animation
                                    .AnimationClip("c", 1f),
                            ),
                        clip = "c",
                    ),
                ),
            )
            editor.create(obj)
            editor.edit {
                val animator = obj.component<io.github.guenzelsen.ktGameForge.scene.Animator>()!!
                animator.config =
                    animator.config.copy(
                        clips =
                            listOf(
                                io.github.guenzelsen.ktGameForge.animation.ClipEditing.record(
                                    animator.config.clips.single(),
                                    "",
                                    0.5f,
                                    org.joml.Vector3f(1f, 2f, 3f),
                                    org.joml.Vector3f(),
                                    org.joml.Vector3f(1f, 1f, 1f),
                                ),
                            ),
                    )
            }
            assertEquals(
                1,
                editor.selected!!
                    .component<io.github.guenzelsen.ktGameForge.scene.Animator>()!!
                    .config.clips
                    .single()
                    .tracks.size,
            )
            editor.undo()
            assertTrue(
                editor.selected!!
                    .component<io.github.guenzelsen.ktGameForge.scene.Animator>()!!
                    .config.clips
                    .single()
                    .tracks
                    .isEmpty(),
            )
            editor.redo()
            assertEquals(
                1,
                editor.selected!!
                    .component<io.github.guenzelsen.ktGameForge.scene.Animator>()!!
                    .config.clips
                    .single()
                    .tracks.size,
            )
        }

    @Test fun `duplicate subtree has unique ids and independent transforms`() =
        withSession { scene, editor ->
            val parent = GameObject(null)
            val child = GameObject(null)
            parent.addChild(child)
            editor.create(parent)
            editor.duplicate()
            val clone = editor.selected!!
            assertNotEquals(parent.id, clone.id)
            assertNotEquals(child.id, clone.children.single().id)
            assertSame(
                clone.transform,
                clone.children
                    .single()
                    .transform.parent,
            )
            clone.children
                .single()
                .transform.position.x = 5f
            assertEquals(0f, child.transform.position.x)
            editor.commit()
            editor.undo()
            editor.undo()
            assertEquals(1, scene.gameObjects.size)
        }

    @Test fun `reparent refuses cycles and undo restores root membership`() =
        withSession { scene, editor ->
            val parent = GameObject(null)
            val child = GameObject(null)
            editor.create(parent)
            editor.create(child)
            editor.reparent(parent)
            assertEquals(listOf(parent), scene.gameObjects)
            assertSame(parent.transform, child.transform.parent)
            editor.selectedId = parent.id
            assertFailsWith<IllegalArgumentException> { editor.reparent(child) }
            assertFailsWith<IllegalArgumentException> { editor.reparent(parent) }
            editor.undo()
            assertEquals(2, scene.gameObjects.size)
            assertTrue(scene.gameObjects.all { it.transform.parent == null })
            editor.redo()
            assertEquals(
                child.id,
                scene.gameObjects
                    .single()
                    .children
                    .single()
                    .id,
            )
        }

    @Test fun `play is isolated and stop restores edits and undo history`() =
        withSession { scene, editor ->
            editor.create(GameObject(null, name = "Prop"))
            val original = ScenePersistence.capture(scene)
            editor.play()
            scene.gameObjects
                .single()
                .transform.position.y = -100f
            editor.create(GameObject(null))
            assertEquals(1, scene.gameObjects.size)
            editor.pause()
            editor.step()
            assertTrue(editor.consumeStep())
            assertFalse(editor.consumeStep())
            editor.stop()
            assertEquals(original, ScenePersistence.capture(scene))
            assertEquals(RunMode.EDIT, editor.mode)
            assertTrue(editor.dirty)
            editor.undo()
            assertTrue(scene.gameObjects.isEmpty())
        }

    @Test fun `new edits discard redo and repeated drag updates coalesce`() =
        withSession { _, editor ->
            editor.create(GameObject(null))
            repeat(20) {
                editor.selected!!
                    .transform.position.x = it.toFloat()
            }
            editor.commit()
            editor.undo()
            assertEquals(
                0f,
                editor.selected!!
                    .transform.position.x,
            )
            editor.edit { editor.selected!!.name = "Branch" }
            editor.redo()
            assertEquals("Branch", editor.selected!!.name)
            assertEquals(
                0f,
                editor.selected!!
                    .transform.position.x,
            )
        }

    @Test fun `viewport picks whole imported model without adding objects or edits`() =
        withSession { scene, editor ->
            val cactus = GameObject(null, name = "Cactus")
            val parts =
                (0..1).map { index ->
                    GameObject(null, name = "Cactus mesh $index").also {
                        it.geometryRef = GeometryFile("model", "models/cactus_tall.obj", index)
                        cactus.addChild(it)
                    }
                }
            val room = GameObject(null, name = "Room").also { it.addChild(cactus) }
            editor.create(room)
            editor.markSaved()
            val before = ScenePersistence.capture(scene)
            for (part in parts) {
                editor.selectFromViewport(part)
                assertSame(cactus, editor.selected)
            }
            editor.commit()
            assertEquals(before, ScenePersistence.capture(scene))
            assertFalse(editor.dirty)
            editor.selectFromViewport(null)
            assertNull(editor.selected)
            editor.selectedId = parts.first().id
            assertSame(parts.first(), editor.selected)
        }

    @Test fun `viewport keeps standalone geometry selected inside mixed groups`() =
        withSession { _, editor ->
            val group = GameObject(null)
            val cube = GameObject(null).also { it.geometryRef = GeometryFile("cube") }
            val cactus = GameObject(null).also { it.geometryRef = GeometryFile("model", "models/cactus_tall.obj", 0) }
            group.addChild(cube)
            group.addChild(cactus)
            editor.create(group)
            editor.selectFromViewport(cube)
            assertSame(cube, editor.selected)
            editor.selectFromViewport(cactus)
            assertSame(cactus, editor.selected)
        }

    @Test fun `gizmo matrix decomposition preserves XYZ rotations and mirrored scales`() {
        for (scaleX in listOf(2f, -2f)) {
            val source =
                Transform().also {
                    it.position.set(1f, 2f, 3f)
                    it.rotation.set(25f, 40f, -15f)
                    it.scale.set(scaleX, 3f, 4f)
                }
            val result = Transform()
            EditorViewport.applyLocalMatrix(result, source.getLocalMatrix())
            assertTrue(source.getLocalMatrix().equals(result.getLocalMatrix(), 0.0001f))
            val parent = Matrix4f().translate(8f, -2f, 5f).rotateY(0.5f)
            EditorViewport.applyLocalMatrix(result, Matrix4f(parent).invert().mul(Matrix4f(parent).mul(source.getLocalMatrix())))
            assertTrue(source.getLocalMatrix().equals(result.getLocalMatrix(), 0.0001f))
        }
    }

    @Test fun `group duplicate and delete are single undo entries`() =
        withSession { scene, editor ->
            val a = GameObject(null, name = "A")
            val b = GameObject(null, name = "B")
            editor.create(a)
            editor.create(b)
            editor.selectedId = a.id
            editor.toggle(b)
            editor.duplicate()
            assertEquals(4, scene.gameObjects.size)
            assertEquals(2, editor.selection.size)
            editor.undo()
            assertEquals(2, scene.gameObjects.size)
            editor.redo()
            assertEquals(4, scene.gameObjects.size)
            editor.delete()
            assertEquals(2, scene.gameObjects.size)
            editor.undo()
            assertEquals(4, scene.gameObjects.size)
        }

    @Test fun `group movement uses shared pivot and one history entry`() =
        withSession { scene, editor ->
            val a = GameObject(null).also { it.transform.position.x = -2f }
            val b = GameObject(null).also { it.transform.position.x = 2f }
            editor.create(a)
            editor.create(b)
            editor.selectedId = a.id
            editor.toggle(b)
            editor.transformGroup(Matrix4f(), Matrix4f().translate(3f, 0f, 0f))
            editor.commit()
            assertEquals(1f, a.transform.position.x)
            assertEquals(5f, b.transform.position.x)
            editor.undo()
            assertEquals(
                -2f,
                scene.gameObjects
                    .first()
                    .transform.position.x,
            )
            assertEquals(
                2f,
                scene.gameObjects
                    .last()
                    .transform.position.x,
            )
        }

    @Test fun `preserve world reparent rejects shear without changing hierarchy`() =
        withSession { scene, editor ->
            val child = GameObject(null).also { it.transform.position.set(3f, 2f, 1f) }
            val parent =
                GameObject(null).also {
                    it.transform.position.set(5f, 0f, 0f)
                    it.transform.rotation.y = 30f
                }
            editor.create(child)
            editor.create(parent)
            val world = Matrix4f(child.transform.getWorldMatrix())
            editor.selectedId = child.id
            editor.reparent(parent, preserveWorld = true)
            assertTrue(world.equals(child.transform.getWorldMatrix(), 0.001f))
            editor.reparent(null, preserveWorld = true)
            assertTrue(world.equals(child.transform.getWorldMatrix(), 0.001f))
            val shearingParent =
                GameObject(null).also {
                    it.transform.scale.set(2f, 1f, 1f)
                    it.transform.rotation.y = 30f
                }
            editor.create(shearingParent)
            child.transform.rotation.y = 45f
            editor.selectedId = child.id
            assertFailsWith<IllegalArgumentException> { editor.reparent(shearingParent, preserveWorld = true) }
            assertNull(child.transform.parent)
            assertTrue(child in scene.gameObjects)
        }

    @Test fun `duplicated linked child becomes a local addition`() =
        withSession { scene, editor ->
            val rootId =
                Uuid
                    .random()
                    .toString()
            val childId =
                Uuid
                    .random()
                    .toString()
            val source = SceneFile(objects = listOf(ObjectFile(id = rootId, children = listOf(ObjectFile(id = childId)))))
            val linked = Prefabs.instantiate(source, "assets/room.prefab.json")
            editor.create(ScenePersistence.buildObject(linked, AssetManager(UnusedGraphicsResources)))
            val child =
                scene.gameObjects
                    .single()
                    .children
                    .single()
            editor.selectedId = child.id
            editor.duplicate()
            assertNull(editor.selected!!.prefabSourceId)
            assertEquals(
                2,
                scene.gameObjects
                    .single()
                    .children.size,
            )
        }

    @Test fun `external prefab edit follows scene undo and redo`() =
        withSession { scene, editor ->
            val path = Files.createTempFile("prefab-history", ".json")
            Files.writeString(path, "old")
            editor.create(GameObject(null, name = "Room"))
            editor.markSaved()
            editor.replaceObjects { if (it.name == "Room") it.copy(name = "Revised") else it }
            Files.writeString(path, "new")
            editor.attachExternalEdit({ Files.writeString(path, "old") }, { Files.writeString(path, "new") })
            editor.undo()
            assertEquals("old", Files.readString(path))
            assertEquals("Room", scene.gameObjects.single().name)
            editor.redo()
            assertEquals("new", Files.readString(path))
            assertEquals("Revised", scene.gameObjects.single().name)
        }

    @Test fun `recovery is dirty and never replaces the saved baseline`() =
        withSession { scene, editor ->
            editor.create(GameObject(null, name = "Saved"))
            editor.markSaved()
            val recovered =
                ScenePersistence
                    .capture(
                        scene,
                    ).copy(objects = listOf(ScenePersistence.captureObject(scene.gameObjects.first()).copy(name = "Recovered")))
            editor.recover(recovered)
            assertTrue(editor.dirty)
            assertEquals("Recovered", scene.gameObjects.first().name)
            editor.undo()
            assertFalse(editor.dirty)
            assertEquals("Saved", scene.gameObjects.first().name)
        }
}
