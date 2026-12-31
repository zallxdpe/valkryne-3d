package com.yourapp.webtv

import kotlin.random.Random

/**
 * Konstanta jenis tile. File ini murni Kotlin (tanpa import Android)
 * supaya gampang dites dan dipakai ulang.
 */
object Tiles {
    const val GRASS = 0
    const val PATH = 1
    const val WATER = 2
    const val SAND = 3
    const val RICE = 4
    const val FOREST = 5
    const val TREE = 6
    const val WALL = 7
    const val STONE = 8
    const val DUNGEON_WALL = 9
    const val BRIDGE = 10
    const val DOCK = 11
    const val PORTAL = 12
    const val ROCK = 13
    const val FLOWER = 14
    const val TOWN = 15
    const val STAIRS_UP = 16

    fun isBlocked(t: Int): Boolean =
        t == TREE || t == WALL || t == WATER || t == ROCK || t == DUNGEON_WALL
}

object NpcKind {
    const val ROD = 0      // jual pancing & potion
    const val FISH = 1     // beli ikan hasil tangkapan
    const val SMITH = 2    // upgrade senjata / armor
    const val ELDER = 3    // kasih info
}

class Npc(val id: Int, val name: String, val tileX: Int, val tileY: Int,
          val kind: Int, val color: Int) {
    val x: Float get() = tileX * WorldMap.TILE + WorldMap.TILE * 0.5f
    val y: Float get() = tileY * WorldMap.TILE + WorldMap.TILE * 0.5f
}

/**
 * Dunia utama: desa, sawah, hutan, danau besar + pulau, dua kolam,
 * dan pintu masuk dungeon. Ukuran 120 x 90 tile (1 tile = 32 px dunia).
 */
object WorldMap {
    const val W = 120
    const val H = 90
    const val TILE = 32f

    const val SPAWN_TX = 18
    const val SPAWN_TY = 16
    const val PORTAL_TX = 110
    const val PORTAL_TY = 74

    const val LAKE_CX = 58
    const val LAKE_CY = 56
    const val LAKE_RX = 24
    const val LAKE_RY = 14

    val NPCS: List<Npc> = listOf(
        Npc(0, "Pedagang Pancing", 13, 17, NpcKind.ROD, 0xFF8D6E63.toInt()),
        Npc(1, "Pembeli Ikan", 23, 17, NpcKind.FISH, 0xFF26A69A.toInt()),
        Npc(2, "Pandai Besi", 29, 25, NpcKind.SMITH, 0xFF546E7A.toInt()),
        Npc(3, "Kepala Desa", 20, 20, NpcKind.ELDER, 0xFF6D4C41.toInt())
    )

    fun idx(tx: Int, ty: Int): Int = ty * W + tx

    fun tileAt(tiles: IntArray, tx: Int, ty: Int): Int {
        if (tx < 0 || ty < 0 || tx >= W || ty >= H) return Tiles.ROCK
        return tiles[ty * W + tx]
    }

    fun worldToTile(v: Float): Int = kotlin.math.floor(v / TILE).toInt()

    fun tileCenter(t: Int): Float = t * TILE + TILE * 0.5f

    fun spawnX(): Float = SPAWN_TX * TILE + TILE * 0.5f
    fun spawnY(): Float = SPAWN_TY * TILE + TILE * 0.5f

    /** Bikin peta dunia. Deterministik (seed tetap) jadi bentuk pulau selalu sama. */
    fun generate(): IntArray {
        val tiles = IntArray(W * H) { Tiles.GRASS }
        val rnd = Random(20261231)

        fun set(tx: Int, ty: Int, t: Int) {
            if (tx in 0 until W && ty in 0 until H) tiles[ty * W + tx] = t
        }

        fun fill(x0: Int, y0: Int, x1: Int, y1: Int, t: Int) {
            for (ty in y0..y1) for (tx in x0..x1) set(tx, ty, t)
        }

        // Lingkaran/elips tile. mult > 1 bikin area lebih lebar (buat pasir pinggir).
        fun ellipse(cx: Int, cy: Int, rx: Float, ry: Float, mult: Float, t: Int) {
            for (ty in 0 until H) for (tx in 0 until W) {
                val dx = (tx - cx) / (rx * mult)
                val dy = (ty - cy) / (ry * mult)
                if (dx * dx + dy * dy <= 1f) tiles[ty * W + tx] = t
            }
        }

        // 1. Hutan (kanan atas)
        fill(78, 4, 116, 36, Tiles.FOREST)
        for (ty in 5 until 36) for (tx in 79 until 116) {
            val r = rnd.nextFloat()
            if (r < 0.15f) set(tx, ty, Tiles.TREE)
            else if (r < 0.17f) set(tx, ty, Tiles.ROCK)
        }

        // 2. Desa (kiri atas)
        fill(4, 5, 34, 28, Tiles.TOWN)
        // rumah-rumah (blok WALL)
        fill(7, 7, 11, 10, Tiles.WALL)
        fill(22, 7, 26, 10, Tiles.WALL)
        fill(27, 7, 31, 10, Tiles.WALL)
        fill(7, 21, 10, 24, Tiles.WALL)
        fill(27, 21, 32, 24, Tiles.WALL)

        // 3. Sawah (tengah atas)
        fill(38, 4, 74, 27, Tiles.RICE)

        // 4. Danau besar + pantai + pulau + jembatan
        ellipse(LAKE_CX, LAKE_CY, LAKE_RX + 3f, LAKE_RY + 3f, 1f, Tiles.SAND)
        ellipse(LAKE_CX, LAKE_CY, LAKE_RX.toFloat(), LAKE_RY.toFloat(), 1f, Tiles.WATER)
        // pulau kecil di tengah (sarang Naga Danau)
        ellipse(LAKE_CX, LAKE_CY, 4f, 3.5f, 1f, Tiles.SAND)
        set(LAKE_CX, LAKE_CY + 4, Tiles.GRASS)
        // jembatan kayu dari pulau ke pantai selatan
        for (ty in 60..72) set(LAKE_CX, ty, Tiles.BRIDGE)
        // dermaga (pier) mancing: tiap dermaga memanjang dari pantai ke air
        for (ty in 42..44) set(56, ty, Tiles.DOCK)        // utara
        for (tx in 34..36) set(tx, 56, Tiles.DOCK)        // barat
        for (tx in 80..82) set(tx, 56, Tiles.DOCK)        // timur
        for (ty in 67..68) set(46, ty, Tiles.DOCK)        // barat daya
        for (ty in 67..68) set(70, ty, Tiles.DOCK)        // tenggara

        // 5. Dua kolam kecil
        ellipse(26, 40, 8f, 6f, 1f, Tiles.SAND)
        ellipse(26, 40, 6f, 4f, 1f, Tiles.WATER)
        for (ty in 36..37) set(26, ty, Tiles.DOCK)

        ellipse(92, 44, 7f, 5f, 1f, Tiles.SAND)
        ellipse(92, 44, 5f, 3f, 1f, Tiles.WATER)
        for (ty in 41..42) set(92, ty, Tiles.DOCK)

        // 6. Plaza dungeon (kanan bawah) + portal
        fill(106, 70, 114, 78, Tiles.STONE)
        set(PORTAL_TX, PORTAL_TY, Tiles.PORTAL)
        for (ty in 69..79) { set(105, ty, Tiles.ROCK); set(115, ty, Tiles.ROCK) }
        for (tx in 105..115) { set(tx, 69, Tiles.ROCK); set(tx, 79, Tiles.ROCK) }

        // 7. Jalan (dibuat paling akhir biar selalu nyambung & menimpa rintangan)
        fill(4, 14, 102, 15, Tiles.PATH)
        fill(17, 5, 18, 28, Tiles.PATH)
        fill(17, 28, 18, 56, Tiles.PATH)
        fill(18, 55, 33, 56, Tiles.PATH)
        fill(100, 15, 101, 61, Tiles.PATH)
        fill(100, 60, 112, 61, Tiles.PATH)
        fill(110, 60, 111, 70, Tiles.PATH)
        fill(56, 4, 57, 27, Tiles.PATH)
        fill(38, 20, 74, 21, Tiles.PATH)
        fill(66, 15, 67, 40, Tiles.PATH)
        fill(66, 38, 78, 39, Tiles.PATH)

        // 8. Bunga-bunga di rumput yang tersisa
        for (ty in 0 until H) for (tx in 0 until W) {
            if (tiles[ty * W + tx] == Tiles.GRASS && rnd.nextFloat() < 0.035f) {
                tiles[ty * W + tx] = Tiles.FLOWER
            }
        }

        // 9. Pagar batu di tepi dunia
        for (tx in 0 until W) for (ty in 0 until H) {
            if (tx < 2 || ty < 2 || tx >= W - 2 || ty >= H - 2) {
                tiles[ty * W + tx] = Tiles.ROCK
            }
        }
        return tiles
    }
}
