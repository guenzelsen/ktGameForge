package com.kotlin.game.engine.sample

import com.kotlin.game.engine.scene.ObjectFile

/** The rooms' ids and the objects that replace the sample's original finish area. */
class GeneratedRooms(
    val objects: List<ObjectFile>,
    val hallCheckpointId: String,
    val roomCheckpointIds: List<String>,
    val doorIds: List<String>,
)
