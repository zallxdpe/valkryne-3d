package com.yourapp.webtv

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

/**
 * Format vertex tunggal untuk semua geometri 3D (dunia, model, awan):
 *   f[0..2]  posisi (x,y,z) dalam satuan tile (1 tile = 1.0)
 *   f[3..5]  normal
 *   f[6..9]  warna r,g,b + alpha=flag ombak air (1 = air berombak)
 *   f[10]    emit (0..1, makin besar makin ikut bloom)
 *   f[11]    sway (0..1, bagian atas ikut bergoyang angin)
 */
object Vtx {
    const val STRIDE = 12
    fun cr(c: Int): Float = ((c ushr 16) and 255) / 255f
    fun cg(c: Int): Float = ((c ushr 8) and 255) / 255f
    fun cb(c: Int): Float = (c and 255) / 255f
}

class MeshBuilder {
    var f = FloatArray(Vtx.STRIDE * 512)
    var vf = 0
    var idx = IntArray(1024)
    var ic = 0

    fun reset() { vf = 0; ic = 0 }

    private fun growV(add: Int) { if (vf + add > f.size) f = f.copyOf(maxOf(f.size * 2, vf + add)) }
    private fun growI(add: Int) { if (ic + add > idx.size) idx = idx.copyOf(maxOf(idx.size * 2, ic + add)) }

    fun vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float,
             r: Float, g: Float, b: Float, wave: Float, emit: Float, sway: Float): Int {
        growV(Vtx.STRIDE)
        val o = vf
        f[o] = x; f[o + 1] = y; f[o + 2] = z
        f[o + 3] = nx; f[o + 4] = ny; f[o + 5] = nz
        f[o + 6] = r; f[o + 7] = g; f[o + 8] = b; f[o + 9] = wave
        f[o + 10] = emit; f[o + 11] = sway
        vf += Vtx.STRIDE
        return (vf / Vtx.STRIDE) - 1
    }

    fun tri(a: Int, b: Int, c: Int) {
        growI(3); idx[ic++] = a; idx[ic++] = b; idx[ic++] = c
    }

    fun quad(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float,
             cx: Float, cy: Float, cz: Float, dx: Float, dy: Float, dz: Float,
             nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float,
             wave: Float, emit: Float, sway: Float) {
        val i0 = vert(ax, ay, az, nx, ny, nz, r, g, b, wave, emit, sway)
        val i1 = vert(bx, by, bz, nx, ny, nz, r, g, b, wave, emit, sway)
        val i2 = vert(cx, cy, cz, nx, ny, nz, r, g, b, wave, emit, sway)
        val i3 = vert(dx, dy, dz, nx, ny, nz, r, g, b, wave, emit, sway)
        tri(i0, i1, i2); tri(i0, i2, i3)
    }
}

class GlChunk {
    var vbo = 0
    var ibo = 0
    var idxCount = 0
    var cx = 0f      // pusat chunk (koordinat tile)
    var cz = 0f
    var radius = 0f
}

/**
 * Membangun mesh dunia (blok-blok ala Minecraft/Roblox) dari array tile WorldMap / DungeonFloor.
 * Semua prosedural dari kode: tidak ada file gambar.
 */
object GlWorld {
    private const val CS = 16
    private const val SEED = 20261231

    private val b = MeshBuilder()

    private fun q(b: MeshBuilder, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float,
                  cx: Float, cy: Float, cz: Float, dx: Float, dy: Float, dz: Float,
                  nx: Float, ny: Float, nz: Float, color: Int, shade: Float, emit: Float = 0f, sway: Float = 0f, wave: Float = 0f) {
        b.quad(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, nx, ny, nz,
            Vtx.cr(color) * shade, Vtx.cg(color) * shade, Vtx.cb(color) * shade, wave, emit, sway)
    }

    private fun top(b: MeshBuilder, x0: Float, z0: Float, x1: Float, z1: Float, y: Float, color: Int, shade: Float = 1f, emit: Float = 0f, sway: Float = 0f, wave: Float = 0f) {
        q(b, x0, y, z1, x1, y, z1, x1, y, z0, x0, y, z0, 0f, 1f, 0f, color, shade, emit, sway, wave)
    }

    private fun box(b: MeshBuilder, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, color: Int,
                    shade: Float = 1f, emit: Float = 0f, sway: Float = 0f, topOnly: Boolean = false) {
        top(b, x0, z0, x1, z1, y1, color, shade * 1.08f, emit, sway)
        if (topOnly) return
        q(b, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, color, shade * 0.98f, emit, sway)
        q(b, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, color, shade * 0.9f, emit, sway)
        q(b, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, color, shade * 0.94f, emit, sway)
        q(b, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, color, shade * 0.86f, emit, sway)
    }

    private fun isWater(ts: IntArray, w: Int, h: Int, tx: Int, ty: Int): Boolean {
        if (tx < 0 || ty < 0 || tx >= w || ty >= h) return false
        return ts[ty * w + tx] == Tiles.WATER
    }

    private fun emitTile(x0: Float, z0: Float, t: Int, tx: Int, ty: Int, ts: IntArray, w: Int, h: Int, dungeon: Boolean) {
        val x1 = x0 + 1f; val z1 = z0 + 1f
        val mx = x0 + 0.5f; val mz = z0 + 0.5f
        val seed = (tx * 73856093) xor (ty * 19349663) xor (if (dungeon) 991 else 7)
        val r = Random(seed)
        val v = 0.93f + r.nextFloat() * 0.14f
        val density = GameSettings.grassDensity()

        // lantai dasar (semua tile kecuali AIR)
        val base = when (t) {
            Tiles.GRASS, Tiles.FLOWER, Tiles.TREE -> 0xFF62A83E.toInt()
            Tiles.FOREST -> 0xFF3E7A34.toInt()
            Tiles.PATH -> 0xFFB78C5B.toInt()
            Tiles.SAND -> 0xFFE8D291.toInt()
            Tiles.RICE -> 0xFFA9BB3C.toInt()
            Tiles.STONE -> if (dungeon) (if (((tx + ty) and 1) == 0) 0xFF716D8A.toInt() else 0xFF625E7A.toInt()) else 0xFF8D9399.toInt()
            Tiles.TOWN -> if (((tx + ty) and 1) == 0) 0xFFA7ADB2.toInt() else 0xFF9BA1A7.toInt()
            Tiles.BRIDGE, Tiles.DOCK -> if (((tx + ty) and 1) == 0) 0xFFB07B43.toInt() else 0xFF9C6B39.toInt()
            Tiles.WALL -> 0xFFCDBFA8.toInt()
            Tiles.ROCK -> 0xFF8D949B.toInt()
            Tiles.PORTAL -> 0xFF6E63B8.toInt()
            Tiles.STAIRS_UP -> 0xFF7C7890.toInt()
            Tiles.DUNGEON_WALL -> -1
            else -> 0xFF62A83E.toInt()
        }
        if (t == Tiles.WATER) {
            top(b, x0, z0, x1, z1, -0.18f, 0xFF2F86C8.toInt(), 1f, 0f, 0f, 1f)
        } else if (base != -1) {
            val y = if (t == Tiles.BRIDGE || t == Tiles.DOCK) 0.04f else 0f
            top(b, x0, z0, x1, z1, y, base, v)
        }

        // skirt tanah menghadap air biar ga bocor kalau dilihat dari samping
        if (t != Tiles.WATER && t != Tiles.BRIDGE && t != Tiles.DOCK && t != Tiles.DUNGEON_WALL && !dungeon) {
            val skirt = 0xFF6E5C48.toInt()
            if (isWater(ts, w, h, tx, ty - 1)) q(b, x0, -0.4f, z0, x1, -0.4f, z0, x1, 0f, z0, x0, 0f, z0, 0f, 0f, -1f, skirt, 0.85f)
            if (isWater(ts, w, h, tx, ty + 1)) q(b, x0, -0.4f, z1, x1, -0.4f, z1, x1, 0f, z1, x0, 0f, z1, 0f, 0f, 1f, skirt, 1f)
            if (isWater(ts, w, h, tx - 1, ty)) q(b, x0, -0.4f, z0, x0, -0.4f, z1, x0, 0f, z1, x0, 0f, z0, -1f, 0f, 0f, skirt, 0.85f)
            if (isWater(ts, w, h, tx + 1, ty)) q(b, x1, -0.4f, z0, x1, -0.4f, z1, x1, 0f, z1, x1, 0f, z0, 1f, 0f, 0f, skirt, 1f)
        }

        when (t) {
            Tiles.GRASS -> {
                if (r.nextFloat() < density * 0.6f) {
                    val n = 1 + r.nextInt(2)
                    for (k in 0 until n) {
                        val bx = x0 + 0.12f + r.nextFloat() * 0.76f
                        val bz = z0 + 0.12f + r.nextFloat() * 0.76f
                        val hh = 0.24f + r.nextFloat() * 0.18f
                        val ww = 0.055f
                        val c = if (r.nextBoolean()) 0xFF7CC24E.toInt() else 0xFF58A036.toInt()
                        if (r.nextBoolean()) q(b, bx - ww, 0f, bz, bx + ww, 0f, bz, bx + ww, hh, bz, bx - ww, hh, bz, 0f, 1f, 0f, c, 1f, 0f, 1f)
                        else q(b, bx, 0f, bz - ww, bx, 0f, bz + ww, bx, hh, bz + ww, bx, hh, bz - ww, 0f, 1f, 0f, c, 1f, 0f, 1f)
                    }
                }
            }
            Tiles.FOREST -> {
                if (r.nextFloat() < density * 0.45f) {
                    val bx = x0 + 0.2f + r.nextFloat() * 0.6f
                    val bz = z0 + 0.2f + r.nextFloat() * 0.6f
                    val ww = 0.16f + r.nextFloat() * 0.1f
                    val hh = 0.22f + r.nextFloat() * 0.16f
                    box(b, bx - ww, 0f, bz - ww, bx + ww, hh, bz + ww, 0xFF2E6B2C.toInt(), 0.9f + r.nextFloat() * 0.25f, 0f, 0f)
                }
            }
            Tiles.RICE -> {
                val n = if (r.nextFloat() < density * 0.9f) 2 + r.nextInt(2) else 0
                for (k in 0 until n) {
                    val bx = x0 + 0.2f + k * 0.26f + r.nextFloat() * 0.08f
                    val bz = z0 + 0.25f + r.nextFloat() * 0.5f
                    box(b, bx - 0.07f, 0f, bz - 0.07f, bx + 0.07f, 0.3f + r.nextFloat() * 0.1f, bz + 0.07f, 0xFFCBD95E.toInt(), 1f, 0f, 1f)
                }
            }
            Tiles.FLOWER -> {
                if (r.nextFloat() < 0.65f) {
                    val fx = x0 + 0.2f + r.nextFloat() * 0.6f
                    val fz = z0 + 0.2f + r.nextFloat() * 0.6f
                    val pal = intArrayOf(0xFFE53935.toInt(), 0xFFFFEB3B.toInt(), 0xFFF06292.toInt(), 0xFFFFFFFF.toInt(), 0xFF9575CD.toInt())
                    val fc = pal[r.nextInt(pal.size)]
                    box(b, fx - 0.03f, 0f, fz - 0.03f, fx + 0.03f, 0.22f, fz + 0.03f, 0xFF3F8F35.toInt(), 1f, 0f, 0f)
                    box(b, fx - 0.09f, 0.22f, fz - 0.09f, fx + 0.09f, 0.32f, fz + 0.09f, fc, 1f, 0.08f, 1f)
                }
            }
            Tiles.TREE -> {
                box(b, mx - 0.11f, 0f, mz - 0.11f, mx + 0.11f, 1.3f, mz + 0.11f, 0xFF6B4A2B.toInt(), v, 0f, 0f)
                val g = 0.9f + r.nextFloat() * 0.2f
                box(b, mx - 0.38f, 1.1f, mz - 0.38f, mx + 0.38f, 1.95f, mz + 0.38f, 0xFF2F7D32.toInt(), g, 0.02f, 1f)
                box(b, mx - 0.26f, 1.95f, mz - 0.26f, mx + 0.26f, 2.65f, mz + 0.26f, 0xFF3E9142.toInt(), g, 0.02f, 1f)
                box(b, mx - 0.13f, 2.65f, mz - 0.13f, mx + 0.13f, 3.0f, mz + 0.13f, 0xFF57A84B.toInt(), g, 0.02f, 1f)
            }
            Tiles.ROCK -> {
                val g = 0.9f + r.nextFloat() * 0.22f
                box(b, x0 + 0.06f, 0f, z0 + 0.08f, x0 + 0.94f, 0.62f + r.nextFloat() * 0.15f, z0 + 0.92f, 0xFF7E868D.toInt(), g)
                box(b, x0 + 0.24f, 0.66f, z0 + 0.26f, x0 + 0.72f, 0.98f, z0 + 0.74f, 0xFF9AA1A8.toInt(), g)
            }
            Tiles.WALL -> {
                val tone = 0.95f + r.nextFloat() * 0.1f
                box(b, x0 + 0.03f, 0f, z0 + 0.03f, x1 - 0.03f, 2.05f, z1 - 0.03f, 0xFFEADFCB.toInt(), tone)
                val roof = if (((tx + ty) and 1) == 0) 0xFF9C3B2C.toInt() else 0xFF8A3226.toInt()
                box(b, x0 - 0.06f, 2.05f, z0 - 0.06f, x1 + 0.06f, 2.58f, z1 + 0.06f, roof, 0.94f + r.nextFloat() * 0.14f)
                box(b, x0 + 0.14f, 2.58f, z0 + 0.14f, x1 - 0.14f, 2.9f, z1 - 0.14f, 0xFFB04C3B.toInt(), 0.98f)
            }
            Tiles.DUNGEON_WALL -> {
                val c = if (((tx * 3 + ty) and 3) == 0) 0xFF4A4468.toInt() else 0xFF3F3A5C.toInt()
                box(b, x0, 0f, z0, x1, 3.0f, z1, c, 0.92f + r.nextFloat() * 0.14f)
                if (((tx * 7 + ty * 5) % 11) == 0) {
                    // obor ungu di dinding (emissive, ikut bloom)
                    box(b, mx - 0.06f, 1.25f, mz - 0.06f, mx + 0.06f, 1.6f, mz + 0.06f, 0xFFBE8CFF.toInt(), 1f, 0.95f)
                }
            }
            Tiles.BRIDGE, Tiles.DOCK -> {
                // pagar kayu tipis di sisi kiri-kanan jembatan/dermaga
                if (((tx + ty) and 1) == 0) {
                    box(b, x0 + 0.02f, 0.04f, z0 + 0.04f, x0 + 0.1f, 0.42f, z0 + 0.1f, 0xFF7A5630.toInt(), 1f)
                    box(b, x0 + 0.9f, 0.04f, z0 + 0.04f, x0 + 0.98f, 0.42f, z0 + 0.1f, 0xFF7A5630.toInt(), 1f)
                }
            }
            Tiles.PORTAL -> {
                val glow = 1f
                top(b, x0 + 0.12f, z0 + 0.12f, x1 - 0.12f, z1 - 0.12f, 0.05f, 0xFF8E4DFF.toInt(), 1f, 0.85f)
                box(b, x0 + 0.02f, 0f, z0 + 0.02f, x0 + 0.16f, 1.7f, z0 + 0.16f, 0xFF9C6BFF.toInt(), 1f, 0.8f)
                box(b, x1 - 0.16f, 0f, z0 + 0.02f, x1 - 0.02f, 1.7f, z0 + 0.16f, 0xFF9C6BFF.toInt(), 1f, 0.8f)
                box(b, x0 + 0.02f, 0f, z1 - 0.16f, x0 + 0.16f, 1.7f, z1 - 0.02f, 0xFF9C6BFF.toInt(), 1f, 0.8f)
                box(b, x1 - 0.16f, 0f, z1 - 0.16f, x1 - 0.02f, 1.7f, z1 - 0.02f, 0xFF9C6BFF.toInt(), 1f, 0.8f)
                box(b, mx - 0.22f, 0.7f, mz - 0.22f, mx + 0.22f, 0.9f, mz + 0.22f, 0xFFE6D2FF.toInt(), 1f, 1f * glow)
            }
            Tiles.STAIRS_UP -> {
                for (s in 0 until 3) {
                    val ins = 0.08f + s * 0.26f
                    box(b, x0 + ins, 0f, z0 + ins, x1 - ins, 0.14f + s * 0.16f, z1 - ins, 0xFF8B86A6.toInt(), 1f + s * 0.05f, if (s == 2) 0.35f else 0f)
                }
            }
        }
    }

    /** Bangun semua chunk VBO untuk satu peta. Harus dipanggil di thread GL. */
    fun build(tiles: IntArray, w: Int, h: Int, dungeon: Boolean): ArrayList<GlChunk> {
        val out = ArrayList<GlChunk>()
        val cols = (w + CS - 1) / CS
        val rows = (h + CS - 1) / CS
        for (cy in 0 until rows) {
            for (cx in 0 until cols) {
                b.reset()
                val tx0 = cx * CS; val ty0 = cy * CS
                val tx1 = minOf(w, tx0 + CS); val ty1 = minOf(h, ty0 + CS)
                for (ty in ty0 until ty1) {
                    for (tx in tx0 until tx1) {
                        emitTile(tx.toFloat(), ty.toFloat(), tiles[ty * w + tx], tx, ty, tiles, w, h, dungeon)
                    }
                }
                if (b.ic == 0) continue
                val ch = GlChunk()
                ch.idxCount = b.ic
                ch.cx = (tx0 + tx1) * 0.5f
                ch.cz = (ty0 + ty1) * 0.5f
                ch.radius = CS * 0.75f + 2.5f

                val vCount = b.vf / Vtx.STRIDE
                val vb = ByteBuffer.allocateDirect(b.vf * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                vb.put(b.f, 0, b.vf).position(0)
                val ib = ByteBuffer.allocateDirect(b.ic * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
                for (i in 0 until b.ic) ib.put(b.idx[i].toShort())
                ib.position(0)

                val hnd = IntArray(2)
                GLES20.glGenBuffers(2, hnd, 0)
                ch.vbo = hnd[0]; ch.ibo = hnd[1]
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ch.vbo)
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, b.vf * 4, vb, GLES20.GL_STATIC_DRAW)
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ch.ibo)
                GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, b.ic * 2, ib, GLES20.GL_STATIC_DRAW)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
                out.add(ch)
            }
        }
        return out
    }

    /** Mesh awan: gumpalan kotak putih yang melayang di langit. Dipakai di dunia (bukan dungeon). */
    fun buildClouds(): GlChunk {
        b.reset()
        val r = Random(555)
        for (c in 0 until 16) {
            val cxp = -14f + r.nextFloat() * 152f
            val czp = -14f + r.nextFloat() * 116f
            val cyp = 15f + r.nextFloat() * 4f
            val parts = 4 + r.nextInt(3)
            for (k in 0 until parts) {
                val w = 4f + r.nextFloat() * 4f
                val d = 3f + r.nextFloat() * 3.5f
                val hh = 1.6f + r.nextFloat() * 1.2f
                val ox = (r.nextFloat() - 0.5f) * 6f
                val oz = (r.nextFloat() - 0.5f) * 5f
                box(b, cxp + ox - w * 0.5f, cyp, czp + oz - d * 0.5f, cxp + ox + w * 0.5f, cyp + hh, czp + oz + d * 0.5f,
                    0xFFF6FBFF.toInt(), 0.97f + r.nextFloat() * 0.05f, 0.18f, 0f, topOnly = false)
            }
        }
        val ch = GlChunk()
        ch.idxCount = b.ic
        val vCount = b.vf / Vtx.STRIDE
        if (vCount > 65000) ch.idxCount = 0
        val vb = ByteBuffer.allocateDirect(b.vf * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        vb.put(b.f, 0, b.vf).position(0)
        val ib = ByteBuffer.allocateDirect(b.ic * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (i in 0 until b.ic) ib.put(b.idx[i].toShort())
        ib.position(0)
        val hnd = IntArray(2)
        GLES20.glGenBuffers(2, hnd, 0)
        ch.vbo = hnd[0]; ch.ibo = hnd[1]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ch.vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, b.vf * 4, vb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ch.ibo)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, b.ic * 2, ib, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        return ch
    }
}
