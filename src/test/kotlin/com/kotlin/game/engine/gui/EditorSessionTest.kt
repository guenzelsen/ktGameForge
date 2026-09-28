package com.kotlin.game.engine.gui

import com.kotlin.game.engine.graphics.UnusedGraphicsResources
import com.kotlin.game.engine.scene.*
import com.kotlin.game.engine.math.Transform
import org.joml.Matrix4f
import org.junit.jupiter.api.Test
import kotlin.test.*

class EditorSessionTest {
    private fun withSession(test: (Scene, EditorSession) -> Unit) {
        AssetManager(UnusedGraphicsResources).use { assets ->
            val scene = Scene()
            val session = EditorSession(scene) { ScenePersistence.apply(scene, it, assets) }
            test(scene, session)
        }
    }

    @Test fun `create rename delete and undo restore stable ids and saved state`() = withSession { scene, editor ->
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
        assertEquals(4f, editor.selected!!.transform.position.x)
        editor.delete()
        assertTrue(scene.gameObjects.isEmpty())
        editor.undo()
        assertEquals(obj.id, scene.gameObjects.single().id)
        assertTrue(scene.gameObjects.single().component<RigidBody>()!!.config.gravity)
    }

    @Test fun `duplicate subtree has unique ids and independent transforms`() = withSession { scene, editor ->
        val parent = GameObject(null)
        val child = GameObject(null)
        parent.addChild(child)
        editor.create(parent)
        editor.duplicate()
        val clone = editor.selected!!
        assertNotEquals(parent.id, clone.id)
        assertNotEquals(child.id, clone.children.single().id)
        assertSame(clone.transform, clone.children.single().transform.parent)
        clone.children.single().transform.position.x = 5f
        assertEquals(0f, child.transform.position.x)
        editor.commit()
        editor.undo()
        editor.undo()
        assertEquals(1, scene.gameObjects.size)
    }

    @Test fun `reparent refuses cycles and undo restores root membership`() = withSession { scene, editor ->
        val parent = GameObject(null)
        val child = GameObject(null)
        editor.create(parent); editor.create(child)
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
        assertEquals(child.id, scene.gameObjects.single().children.single().id)
    }

    @Test fun `play is isolated and stop restores edits and undo history`() = withSession { scene, editor ->
        editor.create(GameObject(null, name = "Prop"))
        val original = ScenePersistence.capture(scene)
        editor.play()
        scene.gameObjects.single().transform.position.y = -100f
        editor.create(GameObject(null))
        assertEquals(1, scene.gameObjects.size)
        editor.pause(); editor.step()
        assertTrue(editor.consumeStep()); assertFalse(editor.consumeStep())
        editor.stop()
        assertEquals(original, ScenePersistence.capture(scene))
        assertEquals(EditorSession.Mode.EDIT, editor.mode)
        assertTrue(editor.dirty)
        editor.undo()
        assertTrue(scene.gameObjects.isEmpty())
    }

    @Test fun `new edits discard redo and repeated drag updates coalesce`() = withSession { _, editor ->
        editor.create(GameObject(null))
        repeat(20) { editor.selected!!.transform.position.x = it.toFloat() }
        editor.commit()
        editor.undo()
        assertEquals(0f, editor.selected!!.transform.position.x)
        editor.edit { editor.selected!!.name = "Branch" }
        editor.redo()
        assertEquals("Branch", editor.selected!!.name)
        assertEquals(0f, editor.selected!!.transform.position.x)
    }

    @Test fun `viewport picks whole imported model without adding objects or edits`() = withSession { scene, editor ->
        val cactus = GameObject(null, name = "Cactus")
        val parts = (0..1).map { index ->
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

    @Test fun `viewport keeps standalone geometry selected inside mixed groups`() = withSession { _, editor ->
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
            val source = Transform().also {
                it.position.set(1f, 2f, 3f); it.rotation.set(25f, 40f, -15f); it.scale.set(scaleX, 3f, 4f)
            }
            val result = Transform()
            EditorViewport.applyLocalMatrix(result, source.getLocalMatrix())
            assertTrue(source.getLocalMatrix().equals(result.getLocalMatrix(), 0.0001f))
            val parent = Matrix4f().translate(8f, -2f, 5f).rotateY(0.5f)
            EditorViewport.applyLocalMatrix(result, Matrix4f(parent).invert().mul(Matrix4f(parent).mul(source.getLocalMatrix())))
            assertTrue(source.getLocalMatrix().equals(result.getLocalMatrix(), 0.0001f))
        }
    }
}
