package com.yourapp.webtv

/**
 * 3 role yang bisa dipilih pemain.
 *  - PALADIN  : melee tank, tebasan pedang, skill tebasan 360 derajat.
 *  - ARCHER   : jarak jauh, panah cepat, skill hujan panah.
 *  - ALCHEMY  : bom area + ramuan, potion penyembuhannya 1.5x lebih kuat.
 */
enum class Role(
    val id: Int,
    val title: String,
    val tagline: String,
    val baseHp: Int,
    val baseMp: Int,
    val baseAtk: Int,
    val baseDef: Int,
    val speed: Float,          // px dunia / detik
    val attackRange: Float,    // jangkauan serangan biasa (px dunia)
    val attackCooldown: Float, // detik
    val attackName: String,
    val skillName: String,
    val skillDesc: String,
    val skillCost: Int,
    val skillCooldown: Float,
    val potionPower: Float,    // pengali heal potion
    val bodyColor: Int,
    val accentColor: Int
) {
    PALADIN(
        0, "Paladin / Swordman", "Petarung pedang: HP tebal, tahan pukulan, cocok buat pemula.",
        150, 40, 16, 11, 118f, 60f, 0.42f, "Tebasan Pedang",
        "Tebasan Suci", "Putaran pedang 360 derajat, damage 1.6x + musuh terlempar & tertegun.",
        14, 5f, 1.0f, 0xFFB0BEC5.toInt(), 0xFFFFD54F.toInt()
    ),
    ARCHER(
        1, "Archer", "Penembak jarak jauh, lincah, tapi HP tipis. Jago mancing jarak jauh.",
        95, 55, 15, 5, 138f, 270f, 0.38f, "Panah",
        "Hujan Panah", "Tembak 5 panah kipas sekaligus, tiap panah 0.85x damage.",
        16, 5f, 1.0f, 0xFF66BB6A.toInt(), 0xFFFFF176.toInt()
    ),
    ALCHEMY(
        2, "Alchemy", "Alkemis: lempar bom area & ramuan penyembuh kuat. MP paling banyak.",
        105, 70, 14, 6, 124f, 230f, 0.60f, "Lempar Bom",
        "Hujan Ledakan", "Bom besar radius luas, damage 2x ke semua musuh di area ledakan.",
        18, 6f, 1.5f, 0xFF9C27B0.toInt(), 0xFF80DEEA.toInt()
    );

    companion object {
        fun byId(id: Int): Role {
            for (r in values()) if (r.id == id) return r
            return PALADIN
        }
    }
}

/**
 * Tier (kelas) untuk tiap role. NEWBIE gratis; STUDENT/TEACHER/MASTER dibeli pakai gold.
 * Stat dikali tier.hpMul/atkMul/defMul/mpMul dan tampilan 3D karakter ikut berubah.
 */
enum class Tier(
    val id: Int,
    val title: String,
    val price: Int,
    val hpMul: Float,
    val atkMul: Float,
    val defMul: Float,
    val mpMul: Float,
    val desc: String
) {
    NEWBIE(0, "Newbie", 0, 1.00f, 1.00f, 1.00f, 1.00f, "Pakaian dasar. Gratis untuk semua role."),
    STUDENT(1, "Student", 350, 1.15f, 1.12f, 1.15f, 1.10f, "Pelindung bahu & selempang latihan. Stat +12-15%."),
    TEACHER(2, "Teacher", 1400, 1.32f, 1.25f, 1.30f, 1.20f, "Jubah guru, cape, dan aura tipis. Stat +25-32%."),
    MASTER(3, "Master", 4200, 1.55f, 1.42f, 1.50f, 1.35f, "Armor emas, mahkota, aura penuh. Stat +42-55%.");

    companion object {
        fun byId(id: Int): Tier = values()[id.coerceIn(0, values().size - 1)]
    }
}

/** Item pusaka special: satu per role, hanya keluar dari Peti Berkilau dengan peluang 0,01%. */
object Specials {
    const val DROP_RATE = 0.0001f          // 0,01%
    const val DROP_TEXT = "0,01%"
    const val ATK_BONUS = 0.45f
    const val HP_BONUS = 0.20f
    const val DEF_BONUS = 0.25f

    val NAMES = arrayOf(
        "Pedang Fajar Pusaka",
        "Busur Angin Pusaka",
        "Inti Alkimia Pusaka"
    )
    val COLORS = intArrayOf(0xFFFFD54F.toInt(), 0xFF80DEEA.toInt(), 0xFFCE93D8.toInt())
    val DESCS = arrayOf(
        "Pedang bercahaya emas milik Paladin. ATK +45%, HP +20%, DEF +25%.",
        "Busur dari angin langit milik Archer. ATK +45%, HP +20%, DEF +25%.",
        "Kristal abadi milik Alchemy. ATK +45%, HP +20%, DEF +25%."
    )

    fun nameOf(r: Role): String = NAMES[r.id.coerceIn(0, 2)]
    fun colorOf(r: Role): Int = COLORS[r.id.coerceIn(0, 2)]
    fun descOf(r: Role): String = DESCS[r.id.coerceIn(0, 2)]
}
