package com.yourapp.webtv

/** Bentuk monster yang digambar prosedural di Canvas. */
object EnemyShape {
    const val BLOB = 0     // slime
    const val HUMAN = 1    // goblin, kerangka, ksatria
    const val BEAST = 2    // serigala, buaya, tikus
    const val BAT = 3      // kelelawar
    const val GOLEM = 4    // golem batu
    const val GHOST = 5    // siluman, hantu, lich
    const val SPIDER = 6   // laba-laba
    const val DEMON = 7    // iblis api, raja iblis
    const val DRAGON = 8   // naga danau
}

class EnemyType(
    val id: Int,
    val name: String,
    val maxHp: Int,
    val atk: Int,
    val def: Int,
    val speed: Float,
    val xp: Int,
    val goldMin: Int,
    val goldMax: Int,
    val radius: Float,      // ukuran tubuh (px dunia)
    val color: Int,
    val accent: Int,
    val shape: Int,
    val aggro: Float,       // jarak mulai mengejar (px dunia)
    val ranged: Boolean,    // musuh penyerang jarak jauh (nembak proyektil)
    val boss: Boolean,
    val tier: Int
)

object EnemyTypes {
    const val SLIME = 0
    const val TIKUS = 1
    const val KELELAWAR = 2
    const val GOBLIN_KECIL = 3
    const val SERIGALA = 4
    const val GOBLIN_PEJUANG = 5
    const val LABALABA = 6
    const val SILUMAN_AIR = 7
    const val BUAYA = 8
    const val KERANGKA = 9
    const val HANTU_GUA = 10
    const val GOLEM = 11
    const val IBLIS_API = 12
    const val LICH = 13
    const val RAJA_GOBLIN = 14
    const val NAGA_DANAU = 15
    const val KSATRIA_KEGELAPAN = 16
    const val RAJA_IBLIS = 17
    const val ORC_BRUTA = 18
    const val MINOTAUR = 19
    const val KALAJENGKING = 20

    val ALL: List<EnemyType> = listOf(
        // ================= TIER 0: sekitar desa / sawah =================
        EnemyType(SLIME, "Slime Hijau", 26, 5, 0, 55f, 9, 3, 8, 14f,
            0xFF66BB6A.toInt(), 0xFF2E7D32.toInt(), EnemyShape.BLOB, 150f, false, false, 0),
        EnemyType(TIKUS, "Tikus Sawah", 20, 6, 0, 96f, 10, 2, 6, 12f,
            0xFF8D6E63.toInt(), 0xFFD7CCC8.toInt(), EnemyShape.BEAST, 170f, false, false, 0),
        EnemyType(KELELAWAR, "Kelelawar Gua", 22, 7, 1, 106f, 12, 4, 9, 13f,
            0xFF5C6BC0.toInt(), 0xFF9FA8DA.toInt(), EnemyShape.BAT, 180f, false, false, 0),
        EnemyType(GOBLIN_KECIL, "Goblin Kecil", 34, 8, 2, 74f, 15, 6, 14, 15f,
            0xFF558B2F.toInt(), 0xFF33691E.toInt(), EnemyShape.HUMAN, 160f, false, false, 0),

        // ================= TIER 1: hutan & pinggir danau =================
        EnemyType(SERIGALA, "Serigala Abu", 52, 12, 3, 102f, 26, 10, 22, 16f,
            0xFF78909C.toInt(), 0xFFCFD8DC.toInt(), EnemyShape.BEAST, 190f, false, false, 1),
        EnemyType(GOBLIN_PEJUANG, "Goblin Pejuang", 70, 14, 5, 78f, 32, 16, 32, 17f,
            0xFF43A047.toInt(), 0xFF1B5E20.toInt(), EnemyShape.HUMAN, 180f, false, false, 1),
        EnemyType(LABALABA, "Laba-laba Raksasa", 60, 15, 3, 88f, 34, 12, 28, 18f,
            0xFF5E35B1.toInt(), 0xFFB39DDB.toInt(), EnemyShape.SPIDER, 170f, false, false, 1),
        EnemyType(SILUMAN_AIR, "Siluman Air", 75, 14, 4, 82f, 38, 18, 36, 17f,
            0xFF26C6DA.toInt(), 0xFFE0F7FA.toInt(), EnemyShape.GHOST, 170f, false, false, 1),
        EnemyType(BUAYA, "Buaya Rawa", 95, 18, 6, 74f, 46, 22, 44, 20f,
            0xFF2E7D32.toInt(), 0xFF8BC34A.toInt(), EnemyShape.BEAST, 180f, false, false, 1),

        // ================= TIER 2: dungeon =================
        EnemyType(KERANGKA, "Kerangka Prajurit", 85, 18, 6, 86f, 44, 20, 40, 16f,
            0xFFECEFF1.toInt(), 0xFF90A4AE.toInt(), EnemyShape.HUMAN, 190f, false, false, 2),
        EnemyType(HANTU_GUA, "Hantu Gua", 70, 22, 3, 96f, 50, 26, 48, 16f,
            0xFF9575CD.toInt(), 0xFFEDE7F6.toInt(), EnemyShape.GHOST, 200f, false, false, 2),
        EnemyType(GOLEM, "Golem Batu", 150, 24, 12, 56f, 70, 34, 60, 23f,
            0xFF8D6E63.toInt(), 0xFF5D4037.toInt(), EnemyShape.GOLEM, 160f, false, false, 2),
        EnemyType(IBLIS_API, "Iblis Api", 105, 28, 6, 92f, 80, 40, 70, 18f,
            0xFFE64A19.toInt(), 0xFFFFC107.toInt(), EnemyShape.DEMON, 190f, false, false, 2),
        EnemyType(LICH, "Lich Bayangan", 120, 32, 7, 88f, 95, 50, 85, 18f,
            0xFF4527A0.toInt(), 0xFFB388FF.toInt(), EnemyShape.GHOST, 210f, true, false, 2),

        // ================= BOSS =================
        EnemyType(RAJA_GOBLIN, "Raja Goblin", 420, 26, 9, 82f, 260, 150, 220, 32f,
            0xFF2E7D32.toInt(), 0xFFFFD54F.toInt(), EnemyShape.HUMAN, 260f, false, true, 1),
        EnemyType(NAGA_DANAU, "Naga Danau", 700, 34, 14, 80f, 480, 300, 450, 40f,
            0xFF00897B.toInt(), 0xFF80CBC4.toInt(), EnemyShape.DRAGON, 280f, true, true, 2),
        EnemyType(KSATRIA_KEGELAPAN, "Ksatria Kegelapan", 560, 38, 16, 94f, 420, 260, 380, 28f,
            0xFF37474F.toInt(), 0xFF7E57C2.toInt(), EnemyShape.HUMAN, 260f, false, true, 2),
        EnemyType(RAJA_IBLIS, "Raja Iblis Abadi", 1400, 52, 22, 88f, 1500, 900, 1500, 46f,
            0xFFB71C1C.toInt(), 0xFFFFC107.toInt(), EnemyShape.DEMON, 320f, true, true, 3),
        // ================= TAMBAHAN 3D: monster tier 2 =================
        EnemyType(ORC_BRUTA, "Orc Bruta", 190, 27, 9, 80f, 92, 45, 80, 21f,
            0xFF558B2F.toInt(), 0xFF795548.toInt(), EnemyShape.HUMAN, 195f, false, false, 2),
        EnemyType(MINOTAUR, "Minotaur Bertanduk", 240, 31, 11, 86f, 125, 60, 105, 27f,
            0xFF6D4C41.toInt(), 0xFFFFE0B2.toInt(), EnemyShape.BEAST, 205f, false, false, 2),
        EnemyType(KALAJENGKING, "Kalajengking Padang", 135, 25, 6, 104f, 78, 32, 62, 18f,
            0xFF4A148C.toInt(), 0xFFFF7043.toInt(), EnemyShape.SPIDER, 175f, false, false, 2)
    )

    fun byId(id: Int): EnemyType = ALL[id.coerceIn(0, ALL.size - 1)]
}

/** Monster yang hidup di dunia/dungeon. Posisi & state AI-nya diurus Battle.kt. */
class Enemy(
    val type: EnemyType,
    var x: Float,
    var y: Float,
    val spawnIndex: Int,
    hpScale: Float = 1f,
    atkBonus: Int = 0
) {
    val homeX: Float = x
    val homeY: Float = y
    var maxHp: Int = (type.maxHp * hpScale).toInt().coerceAtLeast(1)
    var hp: Int = maxHp
    val atk: Int = type.atk + atkBonus
    var alive: Boolean = true

    // state: 0 = berkeliaran santai, 1 = mengejar, 2 = balik ke sarang
    var ai: Int = 0
    var facing: Float = 1f          // 1 = hadap kanan, -1 = hadap kiri
    var attackTimer: Float = 0f
    var windup: Float = 0f         // jeda sebelum pukulan mendarat
    var windupDirX: Float = 0f
    var windupDirY: Float = 0f
    var stun: Float = 0f
    var hitFlash: Float = 0f
    var hpBarTimer: Float = 0f
    var wanderTimer: Float = 0f
    var wanderAngle: Float = 0f
    var knockX: Float = 0f
    var knockY: Float = 0f
    var anim: Float = (spawnIndex * 0.37f) % 6.28f
    var noticeTimer: Float = 0f   // tanda seru saat mulai mengejar

    val isBoss: Boolean get() = type.boss
}
