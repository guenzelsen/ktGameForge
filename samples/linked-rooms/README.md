# Linked rooms sample

Rooms 1 and 2 teach the plate and gate. Rooms 3 to 5 follow the finish hall: throw a crate over the fence onto the plate in room 3, stack crates to climb the ledge in room 4, and ride the platform up the ramp to the blue exit in room 5. Checkpoints sit past each gate and the ledge. The textured rooms use glTF props and normal maps, and distance fog hides the far rooms. Regenerate rooms 3 to 5 with `./gradlew generateSample`.

Open with `--editor --project=<this folder>` or play with `--game --project=<this folder>`. Solve two plate puzzles by moving each crate onto its green plate. Walk through the first gate to reach the gold checkpoint. Restart resets the crates and gates and places the player at that checkpoint; solve room 2 again, then reach the blue exit.

Behind the first room (past its open back edge) is a movement course: walk up the ramp, climb the three steps, and ride the sliding platform. Edit mode shows the player overlays during Play.
