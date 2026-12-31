package com.yourapp.webtv

import kotlin.random.Random

class DungeonSpawn(val tx: Int, val ty: Int, val typeId: Int, val boss: Boolean)

class DungeonFloor(
    val index: Int,
    val w: Int,
    val h: Int,
    val tiles: IntArray,
    val entryTx: Int,
    val entryTy: Int,
    val exitTx: Int,
    val exitTy: Int,
    val spawns: List<DungeonSpawn>
) {
    fun tileAt(tx: Int, ty: Int): Int {
        if (tx < 0 || ty < 0 || tx >= w || ty >= h) return Tiles.DUNGEON_WALL
        return tiles[ty * w + tx]
    }
}

/**
 * Generator dungeon: grid 4x4 ruangan yang disambung lorong 2 tile.
 * Tiap lantai beda layout (seed beda), ada tangga naik (entry),
 * portal keluar (exit), dan monster yang makin kuat tiap lantai.
 */
object DungeonGen {
    const val FLOORS = 5
    const val COLS = 4
    const val ROWS = 4
    private const val CELL_W = 15
    private const val CELL_H = 12

    private val POOLS: Array<IntArray> = arrayOf(
        intArrayOf(9, 9, 10, 10, 6),     // lantai 1
        intArrayOf(9, 10, 11, 10, 13),   // lantai 2
        intArrayOf(10, 11, 12, 13, 12),  // lantai 3
        intArrayOf(11, 12, 13, 13, 10),  // lantai 4
        intArrayOf(12, 13, 13, 11)       // lantai 5
    )

    /** id boss di ruang terakhir: -1 = tidak ada. 14 Raja Goblin, 16 Ksatria Kegelapan, 17 Raja Iblis. */
    private val BOSSES: IntArray = intArrayOf(-1, 14, 16, -1, 17)

    const val FINAL_BOSS_ID = 17

    fun generate(index: Int): DungeonFloor {
        val idx = index.coerceIn(0, FLOORS - 1)
        val rnd = Random(7001 + idx * 131)
        val w = COLS * CELL_W + 2
        val h = ROWS * CELL_H + 2
        val tiles = IntArray(w * h) { Tiles.DUNGEON_WALL }

        fun carve(tx: Int, ty: Int) {
            if (tx in 1 until w - 1 && ty in 1 until h - 1) tiles[ty * w + tx] = Tiles.STONE
        }

        // rooms[cx, cy] = [rx, ry, rw, rh, centerX, centerY]
        val rooms = Array(COLS * ROWS) { IntArray(6) }

        for (cy in 0 until ROWS) for (cx in 0 until COLS) {
            val rw = 10 + rnd.nextInt(3)
            val rh = 6 + rnd.nextInt(3)
            val rx = cx * CELL_W + 1 + rnd.nextInt(CELL_W - rw - 2)
            val ry = cy * CELL_H + 1 + rnd.nextInt(CELL_H - rh - 2)
            val r = rooms[cy * COLS + cx]
            r[0] = rx; r[1] = ry; r[2] = rw; r[3] = rh
            r[4] = rx + rw / 2; r[5] = ry + rh / 2
            for (ty in ry until ry + rh) for (tx in rx until rx + rw) carve(tx, ty)
        }

        fun carveH(x1: Int, x2: Int, y: Int) {
            val a = minOf(x1, x2); val b = maxOf(x1, x2)
            for (tx in a..b) { carve(tx, y); carve(tx, y + 1) }
        }

        fun carveV(x: Int, y1: Int, y2: Int) {
            val a = minOf(y1, y2); val b = maxOf(y1, y2)
            for (ty in a..b) { carve(x, ty); carve(x + 1, ty) }
        }

        // sambung tiap ruangan dengan kanan & bawahnya (pola L) -> semua ruangan pasti nyambung
        for (cy in 0 until ROWS) for (cx in 0 until COLS) {
            val a = rooms[cy * COLS + cx]
            if (cx < COLS - 1) {
                val b = rooms[cy * COLS + cx + 1]
                carveH(a[4], b[4], a[5])
                carveV(b[4], a[5], b[5])
            }
            if (cy < ROWS - 1) {
                val b = rooms[(cy + 1) * COLS + cx]
                carveV(a[4], a[5], b[5])
                carveH(a[4], b[4], b[5])
            }
        }

        val entryRoom = rooms[0]
        val exitRoom = rooms[(ROWS - 1) * COLS + (COLS - 1)]
        val entryTx = entryRoom[4]; val entryTy = entryRoom[5]
        val exitTx = exitRoom[4]; val exitTy = exitRoom[5]
        tiles[entryTy * w + entryTx] = Tiles.STAIRS_UP
        tiles[exitTy * w + exitTx] = Tiles.PORTAL

        val spawns = ArrayList<DungeonSpawn>()
        val pool = POOLS[idx]
        for (i in 1 until COLS * ROWS - 1) {
            val r = rooms[i]
            val count = 1 + rnd.nextInt(2)
            for (n in 0 until count) {
                val tx = r[0] + 1 + rnd.nextInt(r[2] - 2)
                val ty = r[1] + 1 + rnd.nextInt(r[3] - 2)
                spawns.add(DungeonSpawn(tx, ty, pool[rnd.nextInt(pool.size)], false))
            }
        }

        val bossId = BOSSES[idx]
        if (bossId >= 0) {
            spawns.add(DungeonSpawn(exitTx, exitTy - 2, bossId, true))
        }

        return DungeonFloor(idx, w, h, tiles, entryTx, entryTy, exitTx, exitTy, spawns)
    }
}
