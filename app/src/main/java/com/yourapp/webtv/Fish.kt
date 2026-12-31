package com.yourapp.webtv

import kotlin.random.Random

/** Satu jenis ikan di katalog. rarity: 0 umum, 1 tak umum, 2 langka, 3 epik, 4 legendaris. */
class FishType(
    val id: Int,
    val name: String,
    val rarity: Int,
    val price: Int,      // harga jual di toko (gold)
    val color: Int,
    val shape: Int,      // 0 = ikan bulat, 1 = oval, 2 = memanjang
    val minRod: Int      // rod minimum yang bisa dapat ikan ini
)

/** Pancing. Harga murah, tapi zona tangkapannya sempit. */
class Rod(
    val id: Int,
    val name: String,
    val price: Int,
    val zone: Float,      // lebar zona hijau (0..1 dari panjang bar)
    val rareBonus: Float, // bonus peluang ikan langka
    val speed: Float,     // kecepatan penanda di bar
    val desc: String
)

object FishCatalog {
    const val R_COMMON = 0
    const val R_UNCOMMON = 1
    const val R_RARE = 2
    const val R_EPIC = 3
    const val R_LEGEND = 4

    val RARITY_NAME = arrayOf("Umum", "Tak Umum", "Langka", "Epik", "Legendaris")
    val RARITY_COLOR = intArrayOf(
        0xFFBDBDBD.toInt(), 0xFF81C784.toInt(), 0xFF64B5F6.toInt(),
        0xFFFFB74D.toInt(), 0xFFE040FB.toInt()
    )

    val FISH: List<FishType> = listOf(
        // --- Umum: harga murah, gampang didapat pancing bambu ---
        FishType(0, "Lele Kecil", R_COMMON, 7, 0xFF6D4C41.toInt(), 1, 0),
        FishType(1, "Nila", R_COMMON, 9, 0xFF7CB342.toInt(), 1, 0),
        FishType(2, "Mujair", R_COMMON, 11, 0xFF90A4AE.toInt(), 1, 0),
        FishType(3, "Belut Sawah", R_COMMON, 14, 0xFF5D4037.toInt(), 2, 0),
        // --- Tak umum ---
        FishType(4, "Gurame", R_UNCOMMON, 28, 0xFFBCAAA4.toInt(), 1, 0),
        FishType(5, "Bawal", R_UNCOMMON, 36, 0xFFB0BEC5.toInt(), 1, 0),
        FishType(6, "Kakap Merah", R_UNCOMMON, 48, 0xFFE53935.toInt(), 1, 0),
        FishType(7, "Patin Raksasa", R_UNCOMMON, 62, 0xFF78909C.toInt(), 0, 0),
        // --- Langka: butuh pancing Karbon ke atas, harganya mahal ---
        FishType(8, "Koi Mas", R_RARE, 130, 0xFFFF7043.toInt(), 1, 1),
        FishType(9, "Salmon Perak", R_RARE, 170, 0xFFFF8A80.toInt(), 1, 1),
        FishType(10, "Tuna Biru", R_RARE, 230, 0xFF1565C0.toInt(), 0, 1),
        FishType(11, "Belut Listrik", R_RARE, 280, 0xFF00ACC1.toInt(), 2, 1),
        // --- Epik: butuh pancing Mithril ke atas ---
        FishType(12, "Arwana Emas", R_EPIC, 520, 0xFFFFD600.toInt(), 2, 2),
        FishType(13, "Ikan Emas Purba", R_EPIC, 680, 0xFFFFB300.toInt(), 1, 2),
        FishType(14, "Ikan Naga Danau", R_EPIC, 950, 0xFF00E676.toInt(), 2, 2),
        // --- Legendaris: cuma pancing Naga ---
        FishType(15, "Ikan Roh Danau", R_LEGEND, 1600, 0xFFE040FB.toInt(), 0, 3)
    )

    val RODS: List<Rod> = listOf(
        Rod(0, "Pancing Bambu", 50, 0.16f, 0.0f, 0.85f,
            "Pancing murah. Zona hijau sempit, cuma dapat ikan umum & tak umum."),
        Rod(1, "Pancing Karbon", 220, 0.24f, 0.8f, 0.72f,
            "Zona lebih lebar + bisa dapat ikan Langka."),
        Rod(2, "Pancing Mithril", 650, 0.32f, 1.6f, 0.62f,
            "Zona lebar, bonus ikan langka besar, bisa dapat ikan Epik."),
        Rod(3, "Pancing Naga", 1800, 0.42f, 2.8f, 0.52f,
            "Pancing terbaik: penanda lambat, zona sangat lebar, bisa dapat ikan Legendaris.")
    )

    fun fish(id: Int): FishType = FISH[id.coerceIn(0, FISH.size - 1)]

    fun rod(id: Int): Rod = RODS[id.coerceIn(0, RODS.size - 1)]

    /** Kocok ikan yang dapat. Rod mahal + dermaga + hasil "Sempurna" menaikkan peluang ikan mahal. */
    fun pickFish(rnd: Random, rod: Rod, bonusRare: Float, perfect: Boolean): FishType {
        val base = floatArrayOf(60f, 26f, 10f, 4f, 1f)
        val rareMul = 1f + rod.rareBonus + bonusRare + (if (perfect) 0.6f else 0f)
        var total = 0f
        val weights = FloatArray(FISH.size)
        for (f in FISH) {
            if (f.minRod > rod.id) continue
            val w = if (f.rarity >= R_RARE) base[f.rarity] * rareMul else base[f.rarity]
            weights[f.id] = w
            total += w
        }
        if (total <= 0f) return FISH[0]
        var roll = rnd.nextFloat() * total
        for (f in FISH) {
            if (weights[f.id] <= 0f) continue
            roll -= weights[f.id]
            if (roll <= 0f) return f
        }
        return FISH[0]
    }
}
