/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Pose do Mascote — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale

class MascotPose {

    @Volatile var rotation: Rotation = Rotation(0f, 0f, 0f)
    @Volatile var scale: Scale = Scale(1f, 1f, 1f)
    @Volatile var position: Position = Position(0f, 0f, 0f)

    @Volatile var currentClip: String = "Idle"
        private set

    fun playAnimation(name: String, speed: Float = 1f, loop: Boolean = true) {
        if (name.isNotBlank()) currentClip = name
    }

    fun playAnimation(index: Int, speed: Float = 1f, loop: Boolean = true) {
        currentClip = if (index == 0) "Idle" else "Walk"
    }

    fun reset() {
        rotation = Rotation(0f, 0f, 0f)
        scale = Scale(1f, 1f, 1f)
        position = Position(0f, 0f, 0f)
        currentClip = "Idle"
    }
}
