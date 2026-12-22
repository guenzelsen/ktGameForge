# Linked rooms sample

The sample has two levels. Level 1 (`scenes/main.scene.json`) teaches the plate and gate in rooms 1 and 2 and ends at the blue exit in the finish hall. Level 2 (`scenes/rooms.scene.json`) has you throw a crate over a fence onto the plate in room 3, stack crates to climb the ledge in room 4, and ride the platform up the ramp to the exit in room 5. Its textured rooms use glTF props and normal maps, and distance fog hides the far rooms. `./gradlew generateSample` rewrites level 2 and the end of level 1's hall.

Open with `--editor --project=<this folder>` or play with `--game --project=<this folder>`. Gold checkpoints sit past the first gate and, in level 2, past the gate and the ledge. Restart resets the crates and gates and places the player at the last checkpoint.

Behind the first room (past its open back edge) is a movement course: walk up the ramp, climb the three steps, and ride the sliding platform. Edit mode shows the player overlays during Play.
