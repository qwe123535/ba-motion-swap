package com.qwe123535.bamotionswap.render

import com.qwe123535.bamotionswap.engine.Aabb
import kotlin.math.cos
import kotlin.math.sin

/** Orbit camera around a target point. */
class Camera {
    var targetX = 0f
    var targetY = 0f
    var targetZ = 0f
    var distance = 3f
    private var zoomTarget = 3f
    private var yawVel = 0f
    private var pitchVel = 0f
    private var touching = false
    var yaw = 0f      // radians, around Y
    var pitch = 0.18f // radians, positive looks down
    var fovDegrees = 35f
    var near = 0.01f
    var far = 200f

    val view = FloatArray(16)
    val proj = FloatArray(16)
    val viewProj = FloatArray(16)
    val eye = FloatArray(3)

    fun frame(bounds: Aabb, fill: Float = 0.82f) {
        targetX = bounds.centerX
        targetY = bounds.centerY
        targetZ = bounds.centerZ
        val radius = if (bounds.isValid) maxOf(bounds.radius, 0.25f) else 1f
        val half = Math.toRadians(fovDegrees.toDouble() / 2.0)
        distance = (radius / sin(half)).toFloat() / fill
        zoomTarget = distance
        yaw = 0f
        pitch = 0.12f
        yawVel = 0f
        pitchVel = 0f
    }

    fun orbit(dx: Float, dy: Float) {
        yaw -= dx * 0.01f
        pitch += dy * 0.01f
        pitch = pitch.coerceIn(-1.45f, 1.45f)
        yawVel = -dx * 0.01f
        pitchVel = dy * 0.01f
        touching = true
    }

    fun endTouch() {
        touching = false
    }

    /** Keyboard-free camera buttons: rotate by a fixed step. */
    fun rotateBy(radians: Float) {
        yaw += radians
    }

    fun zoom(factor: Float) {
        zoomTarget = (zoomTarget * factor).coerceIn(0.15f, 60f)
    }

    fun pan(dx: Float, dy: Float, viewHeight: Float) {
        val scale = distance * 0.0016f
        val right = floatArrayOf(cos(yaw), 0f, -sin(yaw))
        val up = floatArrayOf(0f, 1f, 0f)
        targetX += (-right[0] * dx * scale) + (up[0] * dy * scale)
        targetY += (-right[1] * dx * scale) + (up[1] * dy * scale)
        targetZ += (-right[2] * dx * scale) + (up[2] * dy * scale)
    }

    fun update(aspect: Float, dt: Float = 1f / 60f) {
        // inertia + smooth zoom so dragging and pinching feel less twitchy
        if (!touching) {
            if (Math.abs(yawVel) > 1e-5f || Math.abs(pitchVel) > 1e-5f) {
                yaw += yawVel
                pitch = (pitch + pitchVel).coerceIn(-1.45f, 1.45f)
                yawVel *= 0.86f
                pitchVel *= 0.86f
                if (Math.abs(yawVel) < 1e-5f) yawVel = 0f
                if (Math.abs(pitchVel) < 1e-5f) pitchVel = 0f
            }
        }
        distance += (zoomTarget - distance) * 0.25f
        val cp = cos(pitch)
        val sp = sin(pitch)
        eye[0] = targetX + distance * cp * sin(yaw)
        eye[1] = targetY + distance * sp
        eye[2] = targetZ + distance * cp * cos(yaw)
        lookAt(view, eye, targetX, targetY, targetZ, 0f, 1f, 0f)
        perspective(proj, fovDegrees, aspect, near, far)
        Mat4x4.multiply(viewProj, proj, view)
    }

    private fun lookAt(m: FloatArray, e: FloatArray, cx: Float, cy: Float, cz: Float, ux: Float, uy: Float, uz: Float) {
        var fx = cx - e[0]; var fy = cy - e[1]; var fz = cz - e[2]
        val fl = Math.sqrt((fx * fx + fy * fy + fz * fz).toDouble()).toFloat().coerceAtLeast(1e-6f)
        fx /= fl; fy /= fl; fz /= fl
        var sx = fy * uz - fz * uy
        var sy = fz * ux - fx * uz
        var sz = fx * uy - fy * ux
        val sl = Math.sqrt((sx * sx + sy * sy + sz * sz).toDouble()).toFloat().coerceAtLeast(1e-6f)
        sx /= sl; sy /= sl; sz /= sl
        val ux2 = sy * fz - sz * fy
        val uy2 = sz * fx - sx * fz
        val uz2 = sx * fy - sy * fx
        m[0] = sx; m[4] = sy; m[8] = sz; m[12] = -(sx * e[0] + sy * e[1] + sz * e[2])
        m[1] = ux2; m[5] = uy2; m[9] = uz2; m[13] = -(ux2 * e[0] + uy2 * e[1] + uz2 * e[2])
        m[2] = -fx; m[6] = -fy; m[10] = -fz; m[14] = (fx * e[0] + fy * e[1] + fz * e[2])
        m[3] = 0f; m[7] = 0f; m[11] = 0f; m[15] = 1f
    }

    private fun perspective(m: FloatArray, fovDeg: Float, aspect: Float, near: Float, far: Float) {
        val f = 1f / Math.tan(Math.toRadians(fovDeg.toDouble() / 2.0)).toFloat()
        java.util.Arrays.fill(m, 0f)
        m[0] = f / aspect
        m[5] = f
        m[10] = (far + near) / (near - far)
        m[11] = -1f
        m[14] = 2f * far * near / (near - far)
    }
}

object Mat4x4 {
    fun multiply(out: FloatArray, a: FloatArray, b: FloatArray) {
        for (c in 0 until 4) {
            val c4 = c * 4
            val b0 = b[c4]; val b1 = b[c4 + 1]; val b2 = b[c4 + 2]; val b3 = b[c4 + 3]
            out[c4] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3
            out[c4 + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3
            out[c4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
            out[c4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
        }
    }
}
