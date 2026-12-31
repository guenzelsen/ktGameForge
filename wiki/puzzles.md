# Build puzzles

The engine has five built-in behaviors. Add the `behavior` component to an object and pick one in the
**Behavior** list.

| Behavior | Rigid body | What it does | Settings |
| --- | --- | --- | --- |
| `pressurePlate` | `trigger` | Active while a dynamic body that is not held rests in it | **Target**: the door to open |
| `door` | `kinematic` | Rises while a plate that targets it is active | **Door travel**: height, **Sound** |
| `checkpoint` | `trigger` | Restart point once the player touches it | none |
| `exit` | `trigger` | Completes the level once the puzzles are solved | **Sound** |
| `movingPlatform` | `kinematic` | Slides back and forth along X (the parent's X axis; rotating the object does not turn it) | **Door travel**: distance |

Every object in this table needs a collider. Shapes made with **+ Create** already have one.

## A crate, a plate and a door

1. **Door:** create a Cube, scale it to fill a doorway, set its body to `kinematic` and add the `door` behavior.
2. **Plate:** create a Cube, make it flat, set its body to `trigger` and add the `pressurePlate` behavior. Set
   **Target** to the door.
3. Raise the Y value of the plate collider's **Half extents**, so that a crate resting on the floor overlaps it.
4. **Crate:** create a Cube, set its body to `dynamic`, tick **Gravity** and add the `interactable` component, so
   the player can pick it up with E.
5. Press **Play** and put the crate on the plate.

Several plates may target one door; any one of them opens it. A plate has only one target.

## The exit and objectives

Create a Cube, set its body to `trigger` and add the `exit` behavior.

Objectives are the instructions the player sees, in order. Edit them under **View → Scene settings → Scene
objectives**:

| Field | Meaning |
| --- | --- |
| **Instruction** | Text shown while this objective is open |
| **Opens after** | The objective is solved while this door is open |
| **Solved at checkpoint** | Reaching this checkpoint solves it and all earlier objectives |
| **Exit instruction** | Text shown once all objectives are solved |
| **Completion text** | Text shown after the player reaches the exit |

The exit completes the level when:

- the last objective has a door, and that door is open;
- the last objective has no door, and all earlier objectives are solved;
- there is only one objective without a door, or there are none, and a plate is active.

## Restarting

**Restart** reloads the level from its scene file and places the player at the last checkpoint. Crates and doors
return to their saved positions, so put a checkpoint where the earlier puzzles are no longer needed.
