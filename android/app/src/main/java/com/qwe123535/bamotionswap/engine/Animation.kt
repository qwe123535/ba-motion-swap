package com.qwe123535.bamotionswap.engine

enum class TrackPath { TRANSLATION, ROTATION, SCALE, WEIGHTS }

enum class Interpolation { LINEAR, STEP, CUBICSPLINE }

class Track(
    val node: Int,
    val path: TrackPath,
    val times: FloatArray,
    val values: FloatArray,
    val components: Int,
    val interpolation: Interpolation,
) {
    /** Index of the keyframe at or before [t]. */
    fun findIndex(t: Float): Int {
        var lo = 0
        var hi = times.size - 1
        if (hi < 0) return -1
        if (t <= times[0]) return 0
        if (t >= times[hi]) return hi
        while (lo < hi - 1) {
            val mid = (lo + hi) ushr 1
            if (times[mid] <= t) lo = mid else hi = mid
        }
        return lo
    }
}

class Clip(val name: String, val duration: Float, val tracks: List<Track>)

/**
 * Plays one clip at a time on a [Scene]. Mirrors the viewer's behaviour: the pose is
 * reset to rest each frame and the clip's tracks are then applied.
 */
class AnimationPlayer {
    var clip: Clip? = null
        private set
    var time = 0f
    var speed = 1f
    var loop = true
    var playing = false
    var duration = 0f
        private set

    /** When set, tracks are applied at this fixed time instead of advancing (scrubbing). */
    var scrubTime: Float? = null

    private val tmpValues = FloatArray(64)

    fun setClip(newClip: Clip?, keepTime: Boolean = false) {
        clip = newClip
        duration = newClip?.duration ?: 0f
        if (!keepTime) time = 0f
        if (time > duration) time = 0f
    }

    fun advance(dtSeconds: Float) {
        if (!playing || clip == null) return
        time += dtSeconds * speed
        if (duration > 0f) {
            if (loop) {
                while (time > duration) time -= duration
                while (time < 0f) time += duration
            } else {
                if (time > duration) { time = duration; playing = false }
                if (time < 0f) { time = 0f; playing = false }
            }
        }
    }

    fun apply(scene: Scene) {
        val c = clip ?: return
        val t = scrubTime ?: time
        for (track in c.tracks) {
            val node = scene.nodes[track.node]
            if (!node.visible && track.path != TrackPath.WEIGHTS) {
                // still animate hidden nodes: cheap and keeps the pose correct when shown again
            }
            when (track.path) {
                TrackPath.TRANSLATION -> sampleVec3(track, t, node.translation)
                TrackPath.SCALE -> sampleVec3(track, t, node.scale)
                TrackPath.ROTATION -> sampleQuat(track, t, node.rotation)
                TrackPath.WEIGHTS -> sampleWeights(track, t, node)
            }
        }
    }

    private fun sampleWeights(track: Track, t: Float, node: Node) {
        if (node.morphWeights.size < track.components) node.morphWeights = FloatArray(track.components)
        sampleLinear(track, t, node.morphWeights, track.components)
    }

    private fun sampleVec3(track: Track, t: Float, out: FloatArray) {
        when (track.interpolation) {
            Interpolation.STEP -> {
                val i = track.findIndex(t)
                val o = i * 3
                out[0] = track.values[o]; out[1] = track.values[o + 1]; out[2] = track.values[o + 2]
            }
            Interpolation.CUBICSPLINE -> sampleCubic(track, t, out, 3)
            Interpolation.LINEAR -> {
                if (track.times.size == 1) {
                    out[0] = track.values[0]; out[1] = track.values[1]; out[2] = track.values[2]
                    return
                }
                val i = track.findIndex(t)
                val i2 = (i + 1).coerceAtMost(track.times.size - 1)
                val t0 = track.times[i]
                val t1 = track.times[i2]
                val f = if (t1 > t0) Mathf.clamp((t - t0) / (t1 - t0), 0f, 1f) else 0f
                val o0 = i * 3
                val o1 = i2 * 3
                out[0] = Mathf.lerp(track.values[o0], track.values[o1], f)
                out[1] = Mathf.lerp(track.values[o0 + 1], track.values[o1 + 1], f)
                out[2] = Mathf.lerp(track.values[o0 + 2], track.values[o1 + 2], f)
            }
        }
    }

    private fun sampleQuat(track: Track, t: Float, out: FloatArray) {
        when (track.interpolation) {
            Interpolation.STEP -> {
                val i = track.findIndex(t)
                val o = i * 4
                out[0] = track.values[o]; out[1] = track.values[o + 1]
                out[2] = track.values[o + 2]; out[3] = track.values[o + 3]
            }
            Interpolation.CUBICSPLINE -> sampleCubic(track, t, out, 4)
            Interpolation.LINEAR -> {
                if (track.times.size == 1) {
                    out[0] = track.values[0]; out[1] = track.values[1]
                    out[2] = track.values[2]; out[3] = track.values[3]
                    return
                }
                val i = track.findIndex(t)
                val i2 = (i + 1).coerceAtMost(track.times.size - 1)
                val t0 = track.times[i]
                val t1 = track.times[i2]
                val f = if (t1 > t0) Mathf.clamp((t - t0) / (t1 - t0), 0f, 1f) else 0f
                Quat.slerp(out, slice(track.values, i * 4), slice(track.values, i2 * 4), f)
            }
        }
    }

    private fun slice(values: FloatArray, offset: Int): FloatArray {
        val a = FloatArray(4)
        System.arraycopy(values, offset, a, 0, 4)
        return a
    }

    private fun sampleLinear(track: Track, t: Float, out: FloatArray, comps: Int) {
        if (track.times.isEmpty()) return
        if (track.times.size == 1) {
            System.arraycopy(track.values, 0, out, 0, comps)
            return
        }
        val i = track.findIndex(t)
        val i2 = (i + 1).coerceAtMost(track.times.size - 1)
        val t0 = track.times[i]
        val t1 = track.times[i2]
        val f = if (t1 > t0) Mathf.clamp((t - t0) / (t1 - t0), 0f, 1f) else 0f
        for (c in 0 until comps) {
            out[c] = Mathf.lerp(track.values[i * comps + c], track.values[i2 * comps + c], f)
        }
    }

    /** CUBICSPLINE values are stored as (inTangent, value, outTangent) per key. */
    private fun sampleCubic(track: Track, t: Float, out: FloatArray, comps: Int) {
        if (track.times.isEmpty()) return
        val i = track.findIndex(t)
        val i2 = (i + 1).coerceAtMost(track.times.size - 1)
        val t0 = track.times[i]
        val t1 = track.times[i2]
        val dt = if (t1 > t0) t1 - t0 else 0f
        val f = if (dt > 0f) Mathf.clamp((t - t0) / dt, 0f, 1f) else 0f
        val stride = comps * 3
        for (c in 0 until comps) {
            val v0 = track.values[i * stride + comps + c]
            val outTan = track.values[i * stride + 2 * comps + c]
            val v1 = track.values[i2 * stride + comps + c]
            val inTan = track.values[i2 * stride + c]
            val f2 = f * f
            val f3 = f2 * f
            val h00 = 2f * f3 - 3f * f2 + 1f
            val h10 = f3 - 2f * f2 + f
            val h01 = -2f * f3 + 3f * f2
            val h11 = f3 - f2
            out[c] = h00 * v0 + h10 * dt * outTan + h01 * v1 + h11 * dt * inTan
        }
    }
}
