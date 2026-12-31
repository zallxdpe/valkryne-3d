package com.yourapp.webtv

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Tujuan gambar kubus berwarna: diisi GlRenderer (pass utama) atau pass bayangan. */
interface CubeSink {
    fun cube(model: FloatArray, color: Int, emit: Float)
}

/**
 * Model 3D blocky (gaya Minecraft/Roblox) untuk pemain, monster, NPC, peti, proyektil.
 * Semua dari kubus unit (satu VBO) + matriks transformasi. Tanpa file model/gambar.
 */
object GlModels {
    const val CUBE_VERTS = 36
    var cubeVbo = 0

    fun buildCube() {
        if (cubeVbo != 0) return
        val mb = MeshBuilder()
        val h = 0.5f
        // +z, -z, +x, -x, +y, -y
        mb.quad(-h, -h, h, h, -h, h, h, h, h, -h, h, h, 0f, 0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f)
        mb.quad(h, -h, -h, -h, -h, -h, -h, h, -h, h, h, -h, 0f, 0f, -1f, 1f, 1f, 1f, 0f, 0f, 0f)
        mb.quad(h, -h, h, h, -h, -h, h, h, -h, h, h, h, 1f, 0f, 0f, 1f, 1f, 1f, 0f, 0f, 0f)
        mb.quad(-h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h, -1f, 0f, 0f, 1f, 1f, 1f, 0f, 0f, 0f)
        mb.quad(-h, h, h, h, h, h, h, h, -h, -h, h, -h, 0f, 1f, 0f, 1f, 1f, 1f, 0f, 0f, 0f)
        mb.quad(-h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h, 0f, -1f, 0f, 1f, 1f, 1f, 0f, 0f, 0f)
        val f = FloatArray(CUBE_VERTS * Vtx.STRIDE)
        var o = 0
        for (k in 0 until CUBE_VERTS) {
            val vi = mb.idx[k] * Vtx.STRIDE
            System.arraycopy(mb.f, vi, f, o, Vtx.STRIDE)
            o += Vtx.STRIDE
        }
        val fb = ByteBuffer.allocateDirect(f.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(f).position(0)
        val hnd = IntArray(1)
        GLES20.glGenBuffers(1, hnd, 0)
        cubeVbo = hnd[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, cubeVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, f.size * 4, fb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun part(sink: CubeSink, parent: FloatArray, tx: Float, ty: Float, tz: Float,
                     sx: Float, sy: Float, sz: Float, color: Int, emit: Float = 0f,
                     ry: Float = 0f, rx: Float = 0f, rz: Float = 0f) {
        sink.cube(Mat4.rel(Mat4.tmp(), parent, tx, ty, tz, sx, sy, sz, ry, rx, rz), color, emit)
    }

    private fun sinDeg(d: Float): Float = sin(Math.toRadians(d.toDouble())).toFloat()

    // ================= PEMAIN =================
    fun drawPlayer(sink: CubeSink, root: FloatArray, p: Player, time: Float, phase: Float, amt: Float) {
        val role = p.role
        val tier = p.tier.id
        val bodyC: Int
        val legC: Int
        var accent: Int
        when (role) {
            Role.PALADIN -> { bodyC = 0xFF4E6FA8.toInt(); legC = 0xFF34445C.toInt(); accent = 0xFFB0BEC5.toInt() }
            Role.ARCHER -> { bodyC = 0xFF2F7D4F.toInt(); legC = 0xFF4E342E.toInt(); accent = 0xFF8BC34A.toInt() }
            else -> { bodyC = 0xFF5E4B8B.toInt(); legC = 0xFF3A3054.toInt(); accent = 0xFF4DD0E1.toInt() }
        }
        if (tier == 1) accent = 0xFF4FC3F7.toInt()
        if (tier == 2) accent = 0xFFFFB300.toInt()
        if (tier == 3) accent = 0xFFFFE082.toInt()
        val skinC = 0xFFE8B98F.toInt()
        val glow = if (tier == 3) 0.35f else if (tier == 2) 0.15f else 0f
        val glowAll = if (p.hasSpecial) 0.35f else 0f

        val swing = sin(phase) * 30f * amt
        val atk = p.atkAnim.coerceIn(0f, 1f)
        val skl = p.skillAnim.coerceIn(0f, 1f)
        val bob = abs(sin(phase)) * 0.035f * amt

        // kaki
        for (side in intArrayOf(-1, 1)) {
            val leg = Mat4.rel(FloatArray(16), root, side * 0.125f, 0.70f + bob * 0.4f, 0f, 1f, 1f, 1f, 0f, side * swing, 0f)
            part(sink, leg, 0f, -0.33f, 0f, 0.18f, 0.64f, 0.21f, legC)
            part(sink, leg, 0f, -0.63f, 0.045f, 0.2f, 0.14f, 0.29f, 0xFF20262B.toInt())
        }
        // badan + sabuk
        part(sink, root, 0f, 0.94f + bob, 0f, 0.46f, 0.5f, 0.27f, bodyC)
        part(sink, root, 0f, 0.71f + bob, 0f, 0.48f, 0.08f, 0.29f, accent, glow * 0.5f)
        if (tier >= 1) part(sink, root, 0f, 1.05f + bob, 0.135f, 0.3f, 0.16f, 0.03f, accent, glow * 0.6f)
        // kepala
        part(sink, root, 0f, 1.34f + bob, 0f, 0.36f, 0.36f, 0.36f, skinC)
        part(sink, root, -0.08f, 1.37f + bob, 0.185f, 0.06f, 0.06f, 0.02f, 0xFF1B1B1B.toInt())
        part(sink, root, 0.08f, 1.37f + bob, 0.185f, 0.06f, 0.06f, 0.02f, 0xFF1B1B1B.toInt())
        when (role) {
            Role.PALADIN -> {
                part(sink, root, 0f, 1.52f + bob, 0f, 0.4f, 0.14f, 0.4f, 0xFF9AA7B5.toInt())
                part(sink, root, 0f, 1.62f + bob, -0.02f, 0.1f, 0.12f, 0.34f, accent, glow * 0.7f)
            }
            Role.ARCHER -> {
                part(sink, root, 0f, 1.47f + bob, -0.02f, 0.42f, 0.2f, 0.42f, 0xFF1F5B38.toInt())
                part(sink, root, 0f, 1.42f + bob, -0.22f, 0.16f, 0.4f, 0.08f, accent, glow * 0.4f) // tudung belakang
            }
            else -> {
                part(sink, root, 0f, 1.5f + bob, 0f, 0.52f, 0.06f, 0.52f, 0xFF4A3B6B.toInt())
                part(sink, root, 0f, 1.66f + bob, 0f, 0.24f, 0.26f, 0.24f, 0xFF5E4B8B.toInt())
            }
        }
        // lengan: kiri diayun, kanan ikut ayunan + angkat saat menyerang
        val armL = Mat4.rel(FloatArray(16), root, -0.31f, 1.12f + bob, 0f, 1f, 1f, 1f, 0f, -swing, 0f)
        part(sink, armL, 0f, -0.23f, 0f, 0.15f, 0.46f, 0.18f, bodyC)
        part(sink, armL, 0f, -0.48f, 0.01f, 0.15f, 0.1f, 0.18f, skinC)

        val armR = Mat4.rel(FloatArray(16), root, 0.31f, 1.12f + bob, 0f, 1f, 1f, 1f, 0f, swing * 0.6f - 115f * atk - 100f * skl, 0f)
        part(sink, armR, 0f, -0.23f, 0f, 0.15f, 0.46f, 0.18f, bodyC)
        part(sink, armR, 0f, -0.48f, 0.01f, 0.15f, 0.1f, 0.18f, skinC)

        if (tier >= 1) {
            part(sink, root, -0.33f, 1.15f + bob, 0f, 0.22f, 0.13f, 0.28f, accent, glow * 1.2f + glowAll)
            part(sink, root, 0.33f, 1.15f + bob, 0f, 0.22f, 0.13f, 0.28f, accent, glow * 1.2f + glowAll)
        }
        // senjata per role (nempel di lengan kanan)
        when (role) {
            Role.PALADIN -> {
                part(sink, armR, 0f, -0.56f, 0.07f, 0.23f, 0.05f, 0.08f, 0xFF7A5A2E.toInt())     // gagang
                part(sink, armR, 0f, -0.60f, 0.07f, 0.07f, 0.1f, 0.07f, 0xFF5D4020.toInt())
                val bladeC = if (tier >= 2 || p.hasSpecial) 0xFFF2F7FF.toInt() else 0xFFD7E2EE.toInt()
                part(sink, armR, 0f, -1.02f, 0.07f, 0.1f, 0.8f, 0.035f, bladeC, 0.3f + glow + glowAll)
                part(sink, armR, 0f, -0.66f, 0.07f, 0.2f, 0.06f, 0.06f, accent, glow + glowAll)
            }
            Role.ARCHER -> {
                // busur di lengan kiri (depan)
                part(sink, armL, 0f, -0.5f, 0.16f, 0.06f, 0.86f, 0.06f, 0xFF8D6E63.toInt())
                part(sink, armL, 0f, -0.1f, 0.1f, 0.05f, 0.12f, 0.1f, 0xFF6D4C41.toInt())
                part(sink, armL, 0f, -0.9f, 0.1f, 0.05f, 0.12f, 0.1f, 0xFF6D4C41.toInt())
                part(sink, armR, 0f, -0.44f, 0.1f, 0.04f, 0.04f, 0.02f, accent, 0.25f + glowAll)
            }
            else -> {
                part(sink, armR, 0f, -0.42f, 0.06f, 0.055f, 1.05f, 0.055f, 0xFF7A5630.toInt())
                val orbC = if (p.hasSpecial) 0xFFFFF3B0.toInt() else accent
                part(sink, armR, 0f, 0.13f, 0.06f, 0.2f, 0.2f, 0.2f, orbC, 0.9f + glowAll)
                part(sink, armR, 0f, 0.1f, 0.06f, 0.26f, 0.05f, 0.26f, 0xFF6D4C41.toInt())
            }
        }
        // jubah tier 2 & 3
        if (tier >= 2) {
            val capeC = if (tier == 2) 0xFF7B1FA2.toInt() else 0xFFD32F2F.toInt()
            val cape = Mat4.rel(FloatArray(16), root, 0f, 1.15f + bob, -0.15f, 1f, 1f, 1f, 0f, 10f + sin(time * 2.2f) * 4f, 0f)
            part(sink, cape, 0f, -0.34f, -0.02f, 0.44f, 0.68f, 0.04f, capeC)
            part(sink, cape, 0f, -0.69f, -0.02f, 0.46f, 0.05f, 0.05f, accent, glow + glowAll)
        }
        // master: sayap + lingkaran cahaya
        if (tier == 3) {
            val wl = Mat4.rel(FloatArray(16), root, -0.24f, 1.12f + bob, -0.2f, 1f, 1f, 1f, 18f, 0f, -24f - sin(time * 2.4f) * 6f)
            part(sink, wl, -0.3f, 0f, 0f, 0.62f, 0.7f, 0.04f, 0xFFFFE082.toInt(), 0.45f)
            val wr = Mat4.rel(FloatArray(16), root, 0.24f, 1.12f + bob, -0.2f, 1f, 1f, 1f, -18f, 0f, 24f + sin(time * 2.4f) * 6f)
            part(sink, wr, 0.3f, 0f, 0f, 0.62f, 0.7f, 0.04f, 0xFFFFE082.toInt(), 0.45f)
            for (k in 0 until 4) {
                val a = time * 1.6f + k * 1.5708f
                part(sink, root, cos(a) * 0.3f, 1.82f + bob + sin(time * 3f + k) * 0.03f, sin(a) * 0.3f, 0.12f, 0.05f, 0.12f, 0xFFFFF8C0.toInt(), 1f)
            }
        }
    }

    // ================= MONSTER =================
    fun drawEnemy(sink: CubeSink, root: FloatArray, e: Enemy, time: Float) {
        val t = e.type
        val c1 = t.color
        val c2 = t.accent
        val shape = t.shape
        val anim = e.anim
        val flash = e.hitFlash > 0f
        val hit = if (flash) 0xFFFFFFFF.toInt() else 0
        val bob = sin(anim * 3f) * 0.05f
        val legSw = sin(anim * 6f) * 26f
        when (shape) {
            EnemyShape.BLOB -> {
                part(sink, root, 0f, 0.3f + bob * 0.5f, 0f, 0.86f, 0.56f, 0.86f, c1)
                part(sink, root, 0f, 0.68f + bob, 0f, 0.54f, 0.26f, 0.54f, c1)
                part(sink, root, -0.17f, 0.44f + bob, 0.43f, 0.13f, 0.15f, 0.04f, 0xFFFFFFFF.toInt(), 0.1f)
                part(sink, root, 0.17f, 0.44f + bob, 0.43f, 0.13f, 0.15f, 0.04f, 0xFFFFFFFF.toInt(), 0.1f)
                part(sink, root, -0.17f, 0.42f + bob, 0.455f, 0.06f, 0.07f, 0.03f, 0xFF111111.toInt())
                part(sink, root, 0.17f, 0.42f + bob, 0.455f, 0.06f, 0.07f, 0.03f, 0xFF111111.toInt())
                if (e.isBoss) part(sink, root, 0f, 0.95f + bob, 0f, 0.3f, 0.12f, 0.3f, 0xFFFFD54F.toInt(), 0.8f)
            }
            EnemyShape.HUMAN -> {
                part(sink, root, -0.11f, 0.27f, 0f + sin(anim * 6f) * 0.08f, 0.16f, 0.5f, 0.19f, c2)
                part(sink, root, 0.11f, 0.27f, 0f - sin(anim * 6f) * 0.08f, 0.16f, 0.5f, 0.19f, c2)
                part(sink, root, 0f, 0.76f + bob * 0.4f, 0f, 0.44f, 0.5f, 0.25f, c1)
                part(sink, root, 0f, 1.17f + bob * 0.4f, 0f, 0.31f, 0.31f, 0.31f, if (flash) hit else c1)
                part(sink, root, -0.08f, 1.2f + bob * 0.4f, 0.16f, 0.07f, 0.06f, 0.03f, 0xFFFF5252.toInt(), 0.8f)
                part(sink, root, 0.08f, 1.2f + bob * 0.4f, 0.16f, 0.07f, 0.06f, 0.03f, 0xFFFF5252.toInt(), 0.8f)
                part(sink, root, -0.29f, 0.84f, 0.02f, 0.13f, 0.44f, 0.15f, c1, 0f, 0f, -legSw * 0.5f)
                part(sink, root, 0.29f, 0.84f, 0.02f, 0.13f, 0.44f, 0.15f, c1, 0f, 0f, legSw * 0.5f)
                part(sink, root, 0.34f, 0.72f, 0.16f, 0.07f, 0.6f, 0.07f, c2)
                if (e.isBoss) {
                    part(sink, root, 0f, 1.38f, 0f, 0.36f, 0.11f, 0.36f, 0xFFFFD54F.toInt(), 0.8f)
                    part(sink, root, -0.12f, 1.48f, 0f, 0.08f, 0.14f, 0.08f, 0xFFFFD54F.toInt(), 0.8f)
                    part(sink, root, 0.12f, 1.48f, 0f, 0.08f, 0.14f, 0.08f, 0xFFFFD54F.toInt(), 0.8f)
                }
            }
            EnemyShape.BEAST -> {
                part(sink, root, 0f, 0.52f + bob * 0.3f, 0f, 0.52f, 0.46f, 1.0f, c1)
                part(sink, root, 0f, 0.6f + bob * 0.3f, 0.6f, 0.38f, 0.36f, 0.36f, c1)
                part(sink, root, 0f, 0.5f + bob * 0.3f, 0.82f, 0.2f, 0.16f, 0.18f, c2)
                part(sink, root, -0.09f, 0.68f + bob * 0.3f, 0.79f, 0.06f, 0.06f, 0.03f, 0xFFFF5252.toInt(), 0.9f)
                part(sink, root, 0.09f, 0.68f + bob * 0.3f, 0.79f, 0.06f, 0.06f, 0.03f, 0xFFFF5252.toInt(), 0.9f)
                part(sink, root, -0.13f, 0.82f + bob * 0.3f, 0.58f, 0.08f, 0.14f, 0.08f, c2)
                part(sink, root, 0.13f, 0.82f + bob * 0.3f, 0.58f, 0.08f, 0.14f, 0.08f, c2)
                for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) {
                    val sw = sx * legSw * 0.8f
                    part(sink, root, sx * 0.19f, 0.2f, sz * 0.36f, 0.14f, 0.4f, 0.16f, c2, 0f, 0f, 0f, sw)
                }
                part(sink, root, 0f, 0.66f + bob * 0.3f, -0.66f, 0.14f, 0.14f, 0.42f, c1, 0f, 0f, 28f)
                if (e.isBoss) part(sink, root, 0f, 0.88f + bob * 0.3f, 0.58f, 0.3f, 0.1f, 0.24f, 0xFFFFD54F.toInt(), 0.8f)
            }
            EnemyShape.BAT -> {
                val fl = 18f + sin(time * 14f + anim) * 34f
                part(sink, root, 0f, 0.95f + bob, 0f, 0.32f, 0.36f, 0.32f, c1)
                part(sink, root, 0f, 1.22f + bob, 0f, 0.28f, 0.26f, 0.28f, c1)
                part(sink, root, -0.08f, 1.24f + bob, 0.15f, 0.07f, 0.06f, 0.03f, 0xFFFF5252.toInt(), 1f)
                part(sink, root, 0.08f, 1.24f + bob, 0.15f, 0.07f, 0.06f, 0.03f, 0xFFFF5252.toInt(), 1f)
                part(sink, root, -0.13f, 1.38f + bob, 0f, 0.06f, 0.14f, 0.06f, c2)
                part(sink, root, 0.13f, 1.38f + bob, 0f, 0.06f, 0.14f, 0.06f, c2)
                part(sink, root, -0.62f, 1.05f + bob, 0f, 0.95f, 0.05f, 0.5f, c2, 0f, 0f, 0f, fl)
                part(sink, root, 0.62f, 1.05f + bob, 0f, 0.95f, 0.05f, 0.5f, c2, 0f, 0f, 0f, -fl)
            }
            EnemyShape.GOLEM -> {
                part(sink, root, -0.25f, 0.22f, 0f, 0.28f, 0.44f, 0.34f, c2)
                part(sink, root, 0.25f, 0.22f, 0f, 0.28f, 0.44f, 0.34f, c2)
                part(sink, root, 0f, 0.9f + bob * 0.2f, 0f, 0.9f, 0.86f, 0.62f, c1)
                part(sink, root, 0f, 1.48f + bob * 0.2f, 0.05f, 0.42f, 0.36f, 0.42f, c1)
                part(sink, root, -0.1f, 1.5f + bob * 0.2f, 0.27f, 0.09f, 0.08f, 0.03f, c2, 1f)
                part(sink, root, 0.1f, 1.5f + bob * 0.2f, 0.27f, 0.09f, 0.08f, 0.03f, c2, 1f)
                part(sink, root, 0f, 0.95f + bob * 0.2f, 0.32f, 0.26f, 0.26f, 0.05f, c2, 1f)
                part(sink, root, -0.64f, 0.82f + bob * 0.2f, 0f, 0.3f, 0.8f, 0.36f, c1, 0f, 0f, 0f, -legSw * 0.6f)
                part(sink, root, 0.64f, 0.82f + bob * 0.2f, 0f, 0.3f, 0.8f, 0.36f, c1, 0f, 0f, 0f, legSw * 0.6f)
                if (e.isBoss) part(sink, root, 0f, 1.72f + bob * 0.2f, 0f, 0.38f, 0.12f, 0.38f, 0xFFFFD54F.toInt(), 0.8f)
            }
            EnemyShape.GHOST -> {
                val w1 = sin(time * 3f + anim) * 0.08f
                part(sink, root, 0f, 1.0f + bob, 0f, 0.56f, 0.72f, 0.5f, c1, 0.25f)
                part(sink, root, 0f, 1.45f + bob, 0f, 0.62f, 0.34f, 0.56f, c1, 0.3f)
                part(sink, root, w1, 0.55f + bob, 0f, 0.34f, 0.3f, 0.32f, c1, 0.25f)
                part(sink, root, -w1, 0.3f + bob, 0f, 0.2f, 0.26f, 0.2f, c1, 0.25f)
                part(sink, root, -0.13f, 1.46f + bob, 0.285f, 0.09f, 0.1f, 0.03f, c2, 1f)
                part(sink, root, 0.13f, 1.46f + bob, 0.285f, 0.09f, 0.1f, 0.03f, c2, 1f)
                part(sink, root, -0.42f, 1.05f + bob, 0.05f, 0.14f, 0.4f, 0.18f, c1, 0.25f, 0f, 0f, 18f + w1 * 80f)
                part(sink, root, 0.42f, 1.05f + bob, 0.05f, 0.14f, 0.4f, 0.18f, c1, 0.25f, 0f, 0f, -18f - w1 * 80f)
            }
            EnemyShape.SPIDER -> {
                part(sink, root, 0f, 0.44f + bob * 0.3f, -0.26f, 0.62f, 0.48f, 0.64f, c1)
                part(sink, root, 0f, 0.58f + bob * 0.3f, -0.32f, 0.34f, 0.18f, 0.36f, c2)
                part(sink, root, 0f, 0.36f + bob * 0.3f, 0.2f, 0.38f, 0.3f, 0.4f, c1)
                part(sink, root, 0f, 0.32f + bob * 0.3f, 0.46f, 0.3f, 0.26f, 0.26f, c1)
                part(sink, root, -0.08f, 0.36f + bob * 0.3f, 0.6f, 0.06f, 0.06f, 0.03f, 0xFFFF5252.toInt(), 1f)
                part(sink, root, 0.08f, 0.36f + bob * 0.3f, 0.6f, 0.06f, 0.06f, 0.03f, 0xFFFF5252.toInt(), 1f)
                for (i in 0 until 4) {
                    val zz = -0.3f + i * 0.19f
                    val sw = sin(anim * 7f + i * 1.3f) * 12f
                    part(sink, root, -0.52f, 0.42f, zz, 0.62f, 0.08f, 0.09f, c2, 0f, 0f, 0f, 24f + i * 7f + sw)
                    part(sink, root, 0.52f, 0.42f, zz, 0.62f, 0.08f, 0.09f, c2, 0f, 0f, 0f, -24f - i * 7f - sw)
                }
                if (e.isBoss) part(sink, root, 0f, 0.92f + bob * 0.3f, 0.2f, 0.3f, 0.1f, 0.3f, 0xFFFFD54F.toInt(), 0.8f)
            }
            EnemyShape.DEMON -> {
                part(sink, root, -0.15f, 0.3f, 0f, 0.2f, 0.56f, 0.23f, c2)
                part(sink, root, 0.15f, 0.3f, 0f, 0.2f, 0.56f, 0.23f, c2)
                part(sink, root, 0f, 0.88f + bob * 0.4f, 0f, 0.58f, 0.58f, 0.36f, c1)
                part(sink, root, 0f, 1.34f + bob * 0.4f, 0f, 0.38f, 0.36f, 0.38f, c1)
                part(sink, root, -0.14f, 1.62f + bob * 0.4f, 0f, 0.08f, 0.3f, 0.08f, c2, 0.8f, 0f, 0f, 22f)
                part(sink, root, 0.14f, 1.62f + bob * 0.4f, 0.02f, 0.08f, 0.3f, 0.08f, c2, 0.8f, 0f, 0f, -22f)
                part(sink, root, -0.09f, 1.37f + bob * 0.4f, 0.19f, 0.08f, 0.07f, 0.03f, 0xFFFFEB3B.toInt(), 1f)
                part(sink, root, 0.09f, 1.37f + bob * 0.4f, 0.19f, 0.08f, 0.07f, 0.03f, 0xFFFFEB3B.toInt(), 1f)
                part(sink, root, 0f, 0.9f + bob * 0.4f, 0.18f, 0.1f, 0.34f, 0.03f, c2, 1f)
                part(sink, root, -0.42f, 0.9f + bob * 0.4f, 0.04f, 0.17f, 0.58f, 0.2f, c1, 0f, 0f, 0f, -legSw * 0.5f - 12f)
                part(sink, root, 0.42f, 0.9f + bob * 0.4f, 0.04f, 0.17f, 0.58f, 0.2f, c1, 0f, 0f, 0f, legSw * 0.5f + 12f)
                val fl = sin(time * 3.2f + anim) * 25f
                part(sink, root, -0.62f, 1.12f + bob * 0.4f, -0.2f, 0.8f, 0.56f, 0.05f, c2, 0.55f, 28f, 0f, 34f + fl)
                part(sink, root, 0.62f, 1.12f + bob * 0.4f, -0.2f, 0.8f, 0.56f, 0.05f, c2, 0.55f, -28f, 0f, -34f - fl)
                if (e.isBoss) part(sink, root, 0f, 1.86f + bob * 0.4f, 0f, 0.34f, 0.12f, 0.34f, 0xFFFFD54F.toInt(), 1f)
            }
            else -> { // DRAGON
                val fl = 12f + sin(time * 2.2f + anim) * 10f
                part(sink, root, 0f, 0.85f + bob * 0.2f, 0f, 0.8f, 0.7f, 1.5f, c1)
                part(sink, root, 0f, 1.2f + bob * 0.2f, 0.85f, 0.38f, 0.56f, 0.4f, c1, 0f, 0f, 24f)
                part(sink, root, 0f, 1.56f + bob * 0.2f, 1.18f, 0.5f, 0.4f, 0.62f, c1)
                part(sink, root, -0.14f, 1.64f + bob * 0.2f, 1.34f, 0.1f, 0.08f, 0.04f, 0xFFFFEB3B.toInt(), 1f)
                part(sink, root, 0.14f, 1.64f + bob * 0.2f, 1.34f, 0.1f, 0.08f, 0.04f, 0xFFFFEB3B.toInt(), 1f)
                part(sink, root, -0.14f, 1.86f + bob * 0.2f, 1.1f, 0.08f, 0.26f, 0.08f, c2, 0.4f, 0f, 0f, 20f)
                part(sink, root, 0.14f, 1.86f + bob * 0.2f, 1.1f, 0.08f, 0.26f, 0.08f, c2, 0.4f, 0f, 0f, -20f)
                for (i in 0 until 3) part(sink, root, 0f, 1.26f + bob * 0.2f - i * 0.04f, -0.2f - i * 0.42f, 0.1f, 0.34f - i * 0.06f, 0.14f, c2, 0.2f)
                part(sink, root, 0f, 0.7f + bob * 0.2f, -1.0f, 0.4f, 0.36f, 0.5f, c1)
                part(sink, root, 0f, 0.56f + bob * 0.2f, -1.42f, 0.26f, 0.24f, 0.44f, c1, 0f, 12f)
                part(sink, root, 0f, 0.44f + bob * 0.2f, -1.78f, 0.14f, 0.14f, 0.34f, c2, 0f, 18f)
                part(sink, root, -1.08f, 1.28f + bob * 0.2f, -0.1f, 1.5f, 0.06f, 1.0f, c2, 0.2f, 0f, 0f, fl)
                part(sink, root, 1.08f, 1.28f + bob * 0.2f, -0.1f, 1.5f, 0.06f, 1.0f, c2, 0.2f, 0f, 0f, -fl)
                for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) {
                    part(sink, root, sx * 0.42f, 0.3f, sz * 0.5f + 0.1f, 0.22f, 0.5f, 0.26f, c2, 0f, 0f, 0f, sx * legSw * 0.7f)
                }
                if (e.isBoss) part(sink, root, 0f, 1.86f + bob * 0.2f, 1.18f, 0.4f, 0.12f, 0.4f, 0xFFFFD54F.toInt(), 0.9f)
            }
        }
    }

    // ================= NPC =================
    fun drawNpc(sink: CubeSink, root: FloatArray, n: Npc, time: Float) {
        val c = n.color
        val skin = 0xFFE8B98F.toInt()
        part(sink, root, -0.11f, 0.3f, 0f, 0.17f, 0.6f, 0.2f, 0xFF37474F.toInt())
        part(sink, root, 0.11f, 0.3f, 0f, 0.17f, 0.6f, 0.2f, 0xFF37474F.toInt())
        part(sink, root, 0f, 0.86f, 0f, 0.46f, 0.52f, 0.27f, c)
        part(sink, root, 0f, 1.26f, 0f, 0.34f, 0.34f, 0.34f, skin)
        part(sink, root, -0.08f, 1.29f, 0.175f, 0.06f, 0.06f, 0.02f, 0xFF1B1B1B.toInt())
        part(sink, root, 0.08f, 1.29f, 0.175f, 0.06f, 0.06f, 0.02f, 0xFF1B1B1B.toInt())
        part(sink, root, -0.29f, 0.86f, 0f, 0.13f, 0.46f, 0.16f, c)
        part(sink, root, 0.29f, 0.86f, 0f, 0.13f, 0.46f, 0.16f, c)
        when (n.kind) {
            NpcKind.ROD -> {
                part(sink, root, 0f, 1.47f, 0f, 0.56f, 0.06f, 0.56f, 0xFFD4C27A.toInt())
                part(sink, root, 0f, 1.56f, 0f, 0.3f, 0.14f, 0.3f, 0xFFD4C27A.toInt())
                part(sink, root, 0.34f, 1.2f, 0.14f, 0.04f, 1.4f, 0.04f, 0xFF8D6E63.toInt(), 0f, 0f, 14f)
            }
            NpcKind.FISH -> {
                part(sink, root, 0f, 0.88f, 0.14f, 0.38f, 0.5f, 0.03f, 0xFFECEFF1.toInt())
                part(sink, root, 0f, 1.45f, 0f, 0.4f, 0.12f, 0.4f, 0xFF26A69A.toInt())
            }
            NpcKind.SMITH -> {
                part(sink, root, 0f, 0.88f, 0.14f, 0.36f, 0.46f, 0.03f, 0xFF3E2723.toInt())
                part(sink, root, 0f, 1.45f, 0f, 0.36f, 0.1f, 0.36f, 0xFF455A64.toInt())
                part(sink, root, 0.36f, 0.78f, 0.12f, 0.06f, 0.5f, 0.06f, 0xFF8D6E63.toInt())
                part(sink, root, 0.36f, 0.56f, 0.12f, 0.2f, 0.14f, 0.14f, 0xFF90A4AE.toInt(), 0.1f)
            }
            else -> {
                part(sink, root, 0f, 1.14f, 0.13f, 0.3f, 0.3f, 0.05f, 0xFFECEFF1.toInt())
                part(sink, root, 0f, 1.46f, 0f, 0.38f, 0.1f, 0.38f, 0xFF6D4C41.toInt())
                part(sink, root, 0.36f, 1.05f, 0.1f, 0.05f, 1.3f, 0.05f, 0xFF8D6E63.toInt(), 0f, 0f, 0f, 4f)
                part(sink, root, 0.31f, 1.74f, 0.1f, 0.15f, 0.15f, 0.15f, 0xFF80DEEA.toInt(), 0.8f)
            }
        }
    }

    // ================= PETI BERKILAU =================
    fun drawChest(sink: CubeSink, root: FloatArray, c: ShinyChest, gm: GameState, time: Float) {
        val wood = 0xFF8D5524.toInt()
        val gold = 0xFFFFD54F.toInt()
        val pulse = 0.5f + 0.5f * sin(time * 3.2f)
        if (c.opened) {
            part(sink, root, 0f, 0.17f, 0f, 0.62f, 0.34f, 0.46f, wood)
            part(sink, root, 0f, 0.34f, 0f, 0.64f, 0.04f, 0.48f, gold, 0.1f)
            val lid = Mat4.rel(FloatArray(16), root, 0f, 0.34f, -0.23f, 1f, 1f, 1f, 0f, -75f, 0f)
            part(sink, lid, 0f, 0.1f, 0.23f, 0.64f, 0.2f, 0.46f, wood)
        } else {
            part(sink, root, 0f, 0.17f, 0f, 0.62f, 0.34f, 0.46f, wood)
            part(sink, root, 0f, 0.45f, 0f, 0.66f, 0.24f, 0.5f, 0xFFA06A32.toInt())
            part(sink, root, 0f, 0.33f, 0f, 0.64f, 0.06f, 0.48f, gold, 0.35f + pulse * 0.25f)
            part(sink, root, 0f, 0.5f, 0.26f, 0.16f, 0.16f, 0.06f, Specials.colorOf(gm.player.role), 0.7f + pulse * 0.3f)
            for (k in 0 until 4) {
                val a = time * 2.0f + k * 1.5708f
                val r = 0.52f + 0.08f * sin(time * 4f + k)
                part(sink, root, cos(a) * r, 0.62f + 0.22f * sin(time * 3f + k * 2f), sin(a) * r, 0.07f, 0.07f, 0.07f, Specials.colorOf(gm.player.role), 1f)
            }
        }
    }
}
