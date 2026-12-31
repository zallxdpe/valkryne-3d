package com.yourapp.webtv

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Matriks 4x4 column-major (format OpenGL) + helper transformasi.
 * Tanpa alokasi berlebih: rel() memakai ring buffer 12 array sementara.
 */
object Mat4 {
    private val ring = Array(12) { FloatArray(16) }
    private var ringIdx = 0

    /** Ambil array sementara dari ring (jangan disimpan lama, cuma untuk 1 rantai transformasi). */
    fun tmp(): FloatArray {
        ringIdx = (ringIdx + 1) % ring.size
        return ring[ringIdx]
    }

    fun identity(o: FloatArray): FloatArray {
        java.util.Arrays.fill(o, 0f)
        o[0] = 1f; o[5] = 1f; o[10] = 1f; o[15] = 1f
        return o
    }

    fun perspective(o: FloatArray, fovYDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
        java.util.Arrays.fill(o, 0f)
        val f = 1f / tan(Math.toRadians(fovYDeg.toDouble()) * 0.5).toFloat()
        o[0] = f / aspect
        o[5] = f
        o[10] = (far + near) / (near - far)
        o[11] = -1f
        o[14] = 2f * far * near / (near - far)
        return o
    }

    fun ortho(o: FloatArray, l: Float, r: Float, b: Float, t: Float, n: Float, f: Float): FloatArray {
        java.util.Arrays.fill(o, 0f)
        o[0] = 2f / (r - l)
        o[5] = 2f / (t - b)
        o[10] = -2f / (f - n)
        o[12] = -(r + l) / (r - l)
        o[13] = -(t + b) / (t - b)
        o[14] = -(f + n) / (f - n)
        o[15] = 1f
        return o
    }

    fun lookAt(o: FloatArray, ex: Float, ey: Float, ez: Float, cx: Float, cy: Float, cz: Float,
               ux: Float, uy: Float, uz: Float): FloatArray {
        var fx = cx - ex; var fy = cy - ey; var fz = cz - ez
        val fl = 1f / kotlin.math.sqrt(fx * fx + fy * fy + fz * fz)
        fx *= fl; fy *= fl; fz *= fl
        var sx = fy * uz - fz * uy
        var sy = fz * ux - fx * uz
        var sz = fx * uy - fy * ux
        val sl = 1f / kotlin.math.sqrt(sx * sx + sy * sy + sz * sz)
        sx *= sl; sy *= sl; sz *= sl
        val tx = sy * fz - sz * fy
        val ty = sz * fx - sx * fz
        val tz = sx * fy - sy * fx
        java.util.Arrays.fill(o, 0f)
        o[0] = sx; o[1] = tx; o[2] = -fx
        o[4] = sy; o[5] = ty; o[6] = -fy
        o[8] = sz; o[9] = tz; o[10] = -fz
        o[12] = -(sx * ex + sy * ey + sz * ez)
        o[13] = -(tx * ex + ty * ey + tz * ez)
        o[14] = fx * ex + fy * ey + fz * ez
        o[15] = 1f
        return o
    }

    /** o = a * b */
    fun mul(o: FloatArray, a: FloatArray, b: FloatArray): FloatArray {
        val t = tmp()
        for (col in 0 until 4) {
            val b0 = b[col * 4]; val b1 = b[col * 4 + 1]; val b2 = b[col * 4 + 2]; val b3 = b[col * 4 + 3]
            for (row in 0 until 4) {
                t[col * 4 + row] = a[row] * b0 + a[4 + row] * b1 + a[8 + row] * b2 + a[12 + row] * b3
            }
        }
        System.arraycopy(t, 0, o, 0, 16)
        return o
    }

    /** out = parent * T(tx,ty,tz) * Ry(ry) * Rx(rx) * Rz(rz) * S(sx,sy,sz) */
    fun rel(out: FloatArray, parent: FloatArray?, tx: Float, ty: Float, tz: Float,
            sx: Float, sy: Float, sz: Float, ry: Float = 0f, rx: Float = 0f, rz: Float = 0f): FloatArray {
        val ryA = Math.toRadians(ry.toDouble()).toFloat()
        val rxA = Math.toRadians(rx.toDouble()).toFloat()
        val rzA = Math.toRadians(rz.toDouble()).toFloat()
        val cy = cos(ryA); val sy2 = sin(ryA)
        val cx = cos(rxA); val sx2 = sin(rxA)
        val cz = cos(rzA); val sz2 = sin(rzA)
        // R = Ry * Rx * Rz  (baris x kolom, lalu disimpan column-major)
        val r00 = cy * cz + sy2 * sx2 * sz2
        val r01 = -cy * sz2 + sy2 * sx2 * cz
        val r02 = sy2 * cx
        val r10 = cx * sz2
        val r11 = cx * cz
        val r12 = -sx2
        val r20 = -sy2 * cz + cy * sx2 * sz2
        val r21 = sy2 * sz2 + cy * sx2 * cz
        val r22 = cy * cx
        val l = tmp()
        l[0] = r00 * sx; l[1] = r10 * sx; l[2] = r20 * sx; l[3] = 0f
        l[4] = r01 * sy; l[5] = r11 * sy; l[6] = r21 * sy; l[7] = 0f
        l[8] = r02 * sz; l[9] = r12 * sz; l[10] = r22 * sz; l[11] = 0f
        l[12] = tx; l[13] = ty; l[14] = tz; l[15] = 1f
        if (parent == null) {
            System.arraycopy(l, 0, out, 0, 16)
        } else {
            mul(out, parent, l)
        }
        return out
    }
}

/** State kamera 3D + proyeksi dunia -> piksel (buat HUD overlay: bar HP monster, angka damage). */
object Cam3D {
    var yaw: Float = 0f            // radian, putar kiri/kanan (geser sisi kanan layar)
    var pitch: Float = 0.72f       // radian, elevasi kamera 0.32..1.15
    var dist: Float = 9.8f         // jarak kamera ke pemain (tile)

    // Diisi GlRenderer tiap frame
    var vp: FloatArray = FloatArray(16)
    var screenW: Int = 0
    var screenH: Int = 0
    var valid: Boolean = false

    /**
     * Proyeksikan titik dunia (koordinat px dunia seperti state.player.x/y, plus tinggi dunia 0..3)
     * ke piksel layar. Hasil di out[0], out[1]. False kalau di belakang kamera.
     */
    fun project(px: Float, py: Float, hWorld: Float, out: FloatArray): Boolean {
        if (!valid || screenW <= 0 || screenH <= 0) return false
        val x = px / WorldMap.TILE
        val z = py / WorldMap.TILE
        val m = vp
        val cx = m[0] * x + m[4] * hWorld + m[8] * z + m[12]
        val cy = m[1] * x + m[5] * hWorld + m[9] * z + m[13]
        val cw = m[3] * x + m[7] * hWorld + m[11] * z + m[15]
        if (cw <= 0.08f) return false
        out[0] = ((cx / cw) * 0.5f + 0.5f) * screenW
        out[1] = (1f - ((cy / cw) * 0.5f + 0.5f)) * screenH
        return true
    }
}
