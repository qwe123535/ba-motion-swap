package com.qwe123535.bamotionswap.engine

/** Column-major 4x4 matrix helpers, matching the layout OpenGL expects. */
object Mat4 {
    fun identity(m: FloatArray) {
        java.util.Arrays.fill(m, 0f)
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
    }

    /** out = a * b */
    fun multiply(out: FloatArray, a: FloatArray, b: FloatArray) {
        val t = if (out === a || out === b) FloatArray(16) else out
        for (c in 0 until 4) {
            val c4 = c * 4
            val b0 = b[c4]; val b1 = b[c4 + 1]; val b2 = b[c4 + 2]; val b3 = b[c4 + 3]
            t[c4] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3
            t[c4 + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3
            t[c4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
            t[c4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
        }
        if (t !== out) System.arraycopy(t, 0, out, 0, 16)
    }

    /** out = T * R * S */
    fun compose(out: FloatArray, t: FloatArray, q: FloatArray, s: FloatArray) {
        val x = q[0]; val y = q[1]; val z = q[2]; val w = q[3]
        val x2 = x + x; val y2 = y + y; val z2 = z + z
        val xx = x * x2; val xy = x * y2; val xz = x * z2
        val yy = y * y2; val yz = y * z2; val zz = z * z2
        val wx = w * x2; val wy = w * y2; val wz = w * z2
        val sx = s[0]; val sy = s[1]; val sz = s[2]
        out[0] = (1f - (yy + zz)) * sx
        out[1] = (xy + wz) * sx
        out[2] = (xz - wy) * sx
        out[3] = 0f
        out[4] = (xy - wz) * sy
        out[5] = (1f - (xx + zz)) * sy
        out[6] = (yz + wx) * sy
        out[7] = 0f
        out[8] = (xz + wy) * sz
        out[9] = (yz - wx) * sz
        out[10] = (1f - (xx + yy)) * sz
        out[11] = 0f
        out[12] = t[0]
        out[13] = t[1]
        out[14] = t[2]
        out[15] = 1f
    }

    fun invert(out: FloatArray, m: FloatArray): Boolean {
        val a00 = m[0]; val a01 = m[1]; val a02 = m[2]; val a03 = m[3]
        val a10 = m[4]; val a11 = m[5]; val a12 = m[6]; val a13 = m[7]
        val a20 = m[8]; val a21 = m[9]; val a22 = m[10]; val a23 = m[11]
        val a30 = m[12]; val a31 = m[13]; val a32 = m[14]; val a33 = m[15]

        val b00 = a00 * a11 - a01 * a10
        val b01 = a00 * a12 - a02 * a10
        val b02 = a00 * a13 - a03 * a10
        val b03 = a01 * a12 - a02 * a11
        val b04 = a01 * a13 - a03 * a11
        val b05 = a02 * a13 - a03 * a12
        val b06 = a20 * a31 - a21 * a30
        val b07 = a20 * a32 - a22 * a30
        val b08 = a20 * a33 - a23 * a30
        val b09 = a21 * a32 - a22 * a31
        val b10 = a21 * a33 - a23 * a31
        val b11 = a22 * a33 - a23 * a32

        var det = b00 * b11 - b01 * b10 + b02 * b09 + b03 * b08 - b04 * b07 + b05 * b06
        if (det == 0f) return false
        det = 1f / det

        out[0] = (a11 * b11 - a12 * b10 + a13 * b09) * det
        out[1] = (a02 * b10 - a01 * b11 - a03 * b09) * det
        out[2] = (a31 * b05 - a32 * b04 + a33 * b03) * det
        out[3] = (a22 * b04 - a21 * b05 - a23 * b03) * det
        out[4] = (a12 * b08 - a10 * b11 - a13 * b07) * det
        out[5] = (a00 * b11 - a02 * b08 + a03 * b07) * det
        out[6] = (a32 * b02 - a30 * b05 - a33 * b01) * det
        out[7] = (a20 * b05 - a22 * b02 + a23 * b01) * det
        out[8] = (a10 * b10 - a11 * b08 + a13 * b06) * det
        out[9] = (a01 * b08 - a00 * b10 - a03 * b06) * det
        out[10] = (a30 * b04 - a31 * b02 + a33 * b00) * det
        out[11] = (a21 * b02 - a20 * b04 - a23 * b00) * det
        out[12] = (a11 * b07 - a10 * b09 - a12 * b06) * det
        out[13] = (a00 * b09 - a01 * b07 + a02 * b06) * det
        out[14] = (a31 * b01 - a30 * b03 - a32 * b00) * det
        out[15] = (a20 * b03 - a21 * b01 + a22 * b00) * det
        return true
    }

    fun transformPoint(out: FloatArray, m: FloatArray, x: Float, y: Float, z: Float) {
        val w = m[3] * x + m[7] * y + m[11] * z + m[15]
        val iw = if (w != 0f) 1f / w else 1f
        out[0] = (m[0] * x + m[4] * y + m[8] * z + m[12]) * iw
        out[1] = (m[1] * x + m[5] * y + m[9] * z + m[13]) * iw
        out[2] = (m[2] * x + m[6] * y + m[10] * z + m[14]) * iw
    }

    fun transformDirection(out: FloatArray, m: FloatArray, x: Float, y: Float, z: Float) {
        out[0] = m[0] * x + m[4] * y + m[8] * z
        out[1] = m[1] * x + m[5] * y + m[9] * z
        out[2] = m[2] * x + m[6] * y + m[10] * z
    }

    /** Reads the rotation part of [m] into a quaternion. */
    fun toQuat(out: FloatArray, m: FloatArray) {
        val m00 = m[0]; val m01 = m[4]; val m02 = m[8]
        val m10 = m[1]; val m11 = m[5]; val m12 = m[9]
        val m20 = m[2]; val m21 = m[6]; val m22 = m[10]
        val trace = m00 + m11 + m22
        if (trace > 0f) {
            val s = Math.sqrt((trace + 1.0).toDouble()).toFloat() * 2f
            out[3] = 0.25f * s
            out[0] = (m21 - m12) / s
            out[1] = (m02 - m20) / s
            out[2] = (m10 - m01) / s
        } else if (m00 > m11 && m00 > m22) {
            val s = Math.sqrt((1.0 + m00 - m11 - m22).toDouble()).toFloat() * 2f
            out[3] = (m21 - m12) / s
            out[0] = 0.25f * s
            out[1] = (m01 + m10) / s
            out[2] = (m02 + m20) / s
        } else if (m11 > m22) {
            val s = Math.sqrt((1.0 + m11 - m00 - m22).toDouble()).toFloat() * 2f
            out[3] = (m02 - m20) / s
            out[0] = (m01 + m10) / s
            out[1] = 0.25f * s
            out[2] = (m12 + m21) / s
        } else {
            val s = Math.sqrt((1.0 + m22 - m00 - m11).toDouble()).toFloat() * 2f
            out[3] = (m10 - m01) / s
            out[0] = (m02 + m20) / s
            out[1] = (m12 + m21) / s
            out[2] = 0.25f * s
        }
        Quat.normalize(out, out)
    }

    fun scale(out: FloatArray, x: Float, y: Float, z: Float) {
        identity(out)
        out[0] = x; out[5] = y; out[10] = z
    }
}

object Quat {
    val IDENTITY = floatArrayOf(0f, 0f, 0f, 1f)

    fun normalize(out: FloatArray, q: FloatArray) {
        val len = Math.sqrt((q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]).toDouble()).toFloat()
        if (len <= 1e-8f) { out[0] = 0f; out[1] = 0f; out[2] = 0f; out[3] = 1f; return }
        val inv = 1f / len
        out[0] = q[0] * inv; out[1] = q[1] * inv; out[2] = q[2] * inv; out[3] = q[3] * inv
    }

    /** out = a * b (apply b, then a). */
    fun multiply(out: FloatArray, a: FloatArray, b: FloatArray) {
        val ax = a[0]; val ay = a[1]; val az = a[2]; val aw = a[3]
        val bx = b[0]; val by = b[1]; val bz = b[2]; val bw = b[3]
        out[0] = aw * bx + ax * bw + ay * bz - az * by
        out[1] = aw * by - ax * bz + ay * bw + az * bx
        out[2] = aw * bz + ax * by - ay * bx + az * bw
        out[3] = aw * bw - ax * bx - ay * by - az * bz
    }

    fun conjugate(out: FloatArray, q: FloatArray) {
        out[0] = -q[0]; out[1] = -q[1]; out[2] = -q[2]; out[3] = q[3]
    }

    fun slerp(out: FloatArray, a: FloatArray, b: FloatArray, t: Float) {
        var bx = b[0]; var by = b[1]; var bz = b[2]; var bw = b[3]
        var cos = a[0] * bx + a[1] * by + a[2] * bz + a[3] * bw
        if (cos < 0f) { cos = -cos; bx = -bx; by = -by; bz = -bz; bw = -bw }
        if (cos > 0.9995f) {
            out[0] = a[0] + (bx - a[0]) * t
            out[1] = a[1] + (by - a[1]) * t
            out[2] = a[2] + (bz - a[2]) * t
            out[3] = a[3] + (bw - a[3]) * t
            normalize(out, out)
            return
        }
        val theta = Math.acos(cos.toDouble())
        val sinTheta = Math.sin(theta)
        val w1 = Math.sin((1.0 - t) * theta) / sinTheta
        val w2 = Math.sin(t * theta) / sinTheta
        out[0] = (a[0] * w1 + bx * w2).toFloat()
        out[1] = (a[1] * w1 + by * w2).toFloat()
        out[2] = (a[2] * w1 + bz * w2).toFloat()
        out[3] = (a[3] * w1 + bw * w2).toFloat()
    }

    fun fromAxisAngle(out: FloatArray, axisX: Float, axisY: Float, axisZ: Float, angle: Float) {
        val half = angle * 0.5f
        val s = Math.sin(half.toDouble()).toFloat()
        out[0] = axisX * s; out[1] = axisY * s; out[2] = axisZ * s
        out[3] = Math.cos(half.toDouble()).toFloat()
    }

    /** Rotation that takes [from] to [to] (both unit vectors). */
    fun fromTo(out: FloatArray, fx: Float, fy: Float, fz: Float, tx: Float, ty: Float, tz: Float) {
        val d = fx * tx + fy * ty + fz * tz
        if (d > 0.999999f) { out[0] = 0f; out[1] = 0f; out[2] = 0f; out[3] = 1f; return }
        if (d < -0.999999f) {
            // opposite: pick any perpendicular axis
            var ax = 1f; var ay = 0f; var az = 0f
            if (Math.abs(fx) > 0.9f) { ax = 0f; ay = 1f }
            out[0] = ay * fz - az * fy
            out[1] = az * fx - ax * fz
            out[2] = ax * fy - ay * fx
            out[3] = 0f
            normalize(out, out)
            return
        }
        out[0] = fy * tz - fz * ty
        out[1] = fz * tx - fx * tz
        out[2] = fx * ty - fy * tx
        out[3] = 1f + d
        normalize(out, out)
    }
}

object Vec3 {
    fun set(out: FloatArray, x: Float, y: Float, z: Float) { out[0] = x; out[1] = y; out[2] = z }

    fun cross(out: FloatArray, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float) {
        out[0] = ay * bz - az * by
        out[1] = az * bx - ax * bz
        out[2] = ax * by - ay * bx
    }

    fun normalize(out: FloatArray) {
        val len = Math.sqrt((out[0] * out[0] + out[1] * out[1] + out[2] * out[2]).toDouble()).toFloat()
        if (len <= 1e-8f) { out[0] = 0f; out[1] = 1f; out[2] = 0f; return }
        val inv = 1f / len
        out[0] *= inv; out[1] *= inv; out[2] *= inv
    }

    fun distance(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Float {
        val dx = ax - bx; val dy = ay - by; val dz = az - bz
        return Math.sqrt((dx * dx + dy * dy + dz * dz).toDouble()).toFloat()
    }
}

object Mathf {
    fun clamp(v: Float, lo: Float, hi: Float) = if (v < lo) lo else if (v > hi) hi else v
    fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}
