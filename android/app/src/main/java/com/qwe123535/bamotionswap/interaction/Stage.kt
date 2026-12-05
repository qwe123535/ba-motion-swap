package com.qwe123535.bamotionswap.interaction

import com.qwe123535.bamotionswap.engine.AnimationPlayer
import com.qwe123535.bamotionswap.engine.Clip
import com.qwe123535.bamotionswap.engine.LoadedModel
import com.qwe123535.bamotionswap.engine.Mat4

/** One model taking part in a stage, with the transform that places it in the scene. */
class StageActor(
    val model: LoadedModel,
    val transform: FloatArray,
    val segments: List<Segment> = emptyList(),
    val label: String = model.name,
    /** Animation-only model (the interaction motion file) that drives [model] through a motion swap. */
    val motionModel: LoadedModel? = null,
) {
    val player = AnimationPlayer()
    var currentClipName: String? = null

    fun advanceAndPose(globalTime: Float, dtSeconds: Float) {
        if (segments.isEmpty()) {
            player.advance(dtSeconds)
            poseWithCurrentClip()
            return
        }
        val t = globalTime
        var seg = segments.firstOrNull { t >= it.start && t < it.end }
        if (seg == null) {
            // between segments (or past the end): hold the nearest one
            seg = segments.lastOrNull { it.start <= t } ?: segments.firstOrNull() ?: return
        }
        val clip = model.clips.firstOrNull { it.name == seg.clip }
            ?: model.clips.firstOrNull { it.name.endsWith(seg.clip, ignoreCase = true) }
            ?: return
        if (currentClipName != clip.name) {
            player.setClip(clip)
            currentClipName = clip.name
        }
        player.scrubTime = seg.clipIn + (t - seg.start).coerceAtLeast(0f) * seg.timeScale
    }

    private fun poseWithCurrentClip() {
        player.scrubTime = null
    }
}

/** A group of actors sharing one timeline (furniture interaction or a victory group). */
class Stage(
    val actors: List<StageActor>,
    val duration: Float,
    val loop: Boolean,
    val title: String,
) {
    var time = 0f

    fun advance(dtSeconds: Float, speed: Float): Float {
        if (duration <= 0f) return 0f
        time += dtSeconds * speed
        if (loop) {
            while (time >= duration) time -= duration
            while (time < 0f) time += duration
        } else {
            if (time > duration) time = duration
            if (time < 0f) time = 0f
        }
        return time
    }

    fun seek(fraction: Float) {
        if (duration > 0f) time = (fraction * duration).coerceIn(0f, duration)
    }

    companion object {
        fun ofSingle(model: LoadedModel): Stage {
            val identity = FloatArray(16).also { Mat4.identity(it) }
            return Stage(listOf(StageActor(model, identity)), 0f, false, model.name)
        }

        fun fromInteraction(
            interaction: Interaction,
            furniture: LoadedModel?,
            participants: List<Participant>,
        ): Stage {
            val actors = ArrayList<StageActor>()
            if (furniture != null) {
                val identity = FloatArray(16).also { Mat4.identity(it) }
                actors.add(StageActor(furniture, identity, interaction.furnitureTracks.firstOrNull()?.segments ?: emptyList(), "家具"))
            }
            for (p in participants) {
                val m = FloatArray(16)
                Mat4.compose(m, p.slot.anchorPosition, p.slot.anchorRotation, p.slot.anchorScale)
                actors.add(StageActor(p.model, m, p.slot.segments, p.slot.studentCode, p.motion))
            }
            return Stage(actors, interaction.duration, interaction.loop, interaction.id)
        }

        /**
         * Victory groups stand on the game's stage: slots 1-4 in a shallow arc from left to right,
         * each turned slightly inward; slots 5 and 6 share the spots of 2 and 3.
         */
        fun fromVictory(group: VictoryGroup, models: List<Pair<VictorySlot, LoadedModel>>): Stage {
            val actors = ArrayList<StageActor>()
            var duration = 0f
            for ((slot, model) in models) {
                val p = when (slot.position) {
                    5 -> 2
                    6 -> 3
                    else -> slot.position
                }.coerceIn(1, 4)
                val x = (p - 2.5f) * 1.15f
                val z = -0.18f * kotlin.math.abs(p - 2.5f)
                val yaw = -(p - 2.5f) * 0.22f
                val position = floatArrayOf(x, 0f, z)
                val rotation = FloatArray(4)
                com.qwe123535.bamotionswap.engine.Quat.fromAxisAngle(rotation, 0f, 1f, 0f, yaw)
                val scale = floatArrayOf(1f, 1f, 1f)
                val m = FloatArray(16)
                Mat4.compose(m, position, rotation, scale)
                val segments = listOf(
                    Segment(slot.startClip, 0f, slot.startDuration, 0f, 1f),
                    Segment(slot.endClip, slot.startDuration, slot.endDuration, 0f, 1f),
                )
                actors.add(StageActor(model, m, segments, slot.model))
                val total = slot.startDuration + slot.endDuration
                if (total > duration) duration = total
            }
            return Stage(actors, duration, true, group.id)
        }
    }
}

/** A rendered student plus the animation-only file that poses it. */
class Participant(
    val slot: StudentSlot,
    val model: LoadedModel,
    val motion: LoadedModel,
)

/** Finds the clip to show for a given global time, used by the stage UI. */
fun Stage.clipAt(index: Int, time: Float): Clip? {
    val actor = actors.getOrNull(index) ?: return null
    val seg = actor.segments.firstOrNull { time >= it.start && time < it.end } ?: return null
    return actor.model.clips.firstOrNull { it.name == seg.clip }
}
