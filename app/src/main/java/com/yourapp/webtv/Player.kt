package com.yourapp.webtv

import kotlin.math.max
import kotlin.math.min

/** Data pemain: statistik, tier, pusaka, inventory ikan, pancing, equipment, dan timer combat. */
class Player {
    var role: Role = Role.PALADIN
    var level: Int = 1
    var xp: Int = 0
    var hp: Int = 100
    var mp: Int = 40
    var gold: Int = 50

    var x: Float = 0f
    var y: Float = 0f
    var facingX: Float = 0f
    var facingY: Float = 1f

    // equipment: level upgrade (0 = belum pernah upgrade), maksimal 10
    var weaponLv: Int = 0
    var armorLv: Int = 0

    var potions: Int = 2
    val rods: ArrayList<Int> = ArrayList()   // id pancing yang dimiliki
    var rodIndex: Int = 0                    // index ke FishCatalog.RODS yang dipakai
    val fish: IntArray = IntArray(FishCatalog.FISH.size)

    // tier per role (0=Newbie, 1=Student, 2=Teacher, 3=Master). [role.id] = tier tertinggi yang dimiliki.
    val tiers: IntArray = IntArray(3)

    // pusaka special (0,01% dari Peti Berkilau) & kunci peti (drop boss OP)
    var hasSpecial: Boolean = false
    var keys: Int = 0

    // peti berkilau yang sudah dibuka (id 0..3 dunia, 10..14 dungeon lantai 0..4)
    val chestOpen: BooleanArray = BooleanArray(24)
    var chestsOpened: Int = 0

    // timer combat
    var attackCd: Float = 0f
    var skillCd: Float = 0f
    var hurtCd: Float = 0f
    var potionCd: Float = 0f
    var walkAnim: Float = 0f
    var atkAnim: Float = 0f      // >0 saat baru menyerang (dipakai animasi 3D)
    var skillAnim: Float = 0f    // >0 saat baru pakai skill

    // statistik
    var totalFished: Int = 0
    var totalKills: Int = 0

    /** Tier aktif = tier tertinggi yang sudah dimiliki untuk role saat ini. */
    val tier: Tier get() = Tier.byId(tiers[role.id])

    private val specialMul: Float get() = if (hasSpecial) 1f + Specials.HP_BONUS else 1f
    private val specialAtk: Float get() = if (hasSpecial) 1f + Specials.ATK_BONUS else 1f
    private val specialDef: Float get() = if (hasSpecial) 1f + Specials.DEF_BONUS else 1f

    val maxHp: Int get() = ((role.baseHp + (level - 1) * 14 + armorLv * 8) * tier.hpMul * specialMul).toInt()
    val maxMp: Int get() = ((role.baseMp + (level - 1) * 5 + weaponLv * 2) * tier.mpMul).toInt()
    val attack: Int get() = ((role.baseAtk + (level - 1) * 3 + weaponLv * 4) * tier.atkMul * specialAtk).toInt()
    val defense: Int get() = ((role.baseDef + (level - 1) * 2 + armorLv * 3) * tier.defMul * specialDef).toInt()
    val xpNeeded: Int get() = 40 + level * 26

    val currentRod: Rod get() = FishCatalog.rod(rodIndex)

    fun reset(r: Role) {
        role = r
        level = 1
        xp = 0
        gold = 50
        weaponLv = 0
        armorLv = 0
        potions = 2
        rods.clear()
        rods.add(0)
        rodIndex = 0
        fish.fill(0)
        tiers.fill(0)
        hasSpecial = false
        keys = 0
        chestOpen.fill(false)
        chestsOpened = 0
        hp = maxHp
        mp = maxMp
        attackCd = 0f; skillCd = 0f; hurtCd = 0f; potionCd = 0f
        atkAnim = 0f; skillAnim = 0f; walkAnim = 0f
        totalFished = 0
        totalKills = 0
        facingX = 0f; facingY = 1f
        x = WorldMap.spawnX()
        y = WorldMap.spawnY()
    }

    fun clampVitals() {
        hp = hp.coerceIn(1, maxHp)
        mp = mp.coerceIn(0, maxMp)
    }

    /** Tambah EXP. Balikin jumlah level yang naik. Level-up full heal HP & MP. */
    fun gainXp(amount: Int): Int {
        xp += amount
        var naik = 0
        while (xp >= xpNeeded && level < 99) {
            xp -= xpNeeded
            level++
            naik++
        }
        if (naik > 0) {
            hp = maxHp
            mp = maxMp
        }
        return naik
    }

    fun xpProgress(): Float = (xp.toFloat() / xpNeeded).coerceIn(0f, 1f)

    // ---------------- Tier (Newbie / Student / Teacher / Master) ----------------
    /** Tier berikutnya yang bisa dibeli untuk role ini, atau null kalau sudah Master. */
    fun nextTier(): Tier? {
        val next = tiers[role.id] + 1
        return if (next < Tier.values().size) Tier.byId(next) else null
    }

    fun canBuyNextTier(): Boolean {
        val t = nextTier() ?: return false
        return gold >= t.price
    }

    /** Beli tier berikutnya. Langsung naik dan HP/MP diisi penuh. */
    fun buyNextTier(): Boolean {
        val t = nextTier() ?: return false
        if (gold < t.price) return false
        gold -= t.price
        tiers[role.id] = t.id
        hp = maxHp
        mp = maxMp
        return true
    }

    // ---------------- Equipment ----------------
    fun weaponUpgradeCost(): Int = 60 + weaponLv * 70
    fun armorUpgradeCost(): Int = 50 + armorLv * 60

    fun canUpgradeWeapon(): Boolean = weaponLv < MAX_EQUIP && gold >= weaponUpgradeCost()
    fun canUpgradeArmor(): Boolean = armorLv < MAX_EQUIP && gold >= armorUpgradeCost()

    fun upgradeWeapon(): Boolean {
        if (!canUpgradeWeapon()) return false
        gold -= weaponUpgradeCost()
        weaponLv++
        return true
    }

    fun upgradeArmor(): Boolean {
        if (!canUpgradeArmor()) return false
        gold -= armorUpgradeCost()
        armorLv++
        return true
    }

    // ---------------- Pancing ----------------
    fun ownsRod(id: Int): Boolean = rods.contains(id)

    fun buyRod(id: Int): Boolean {
        if (ownsRod(id)) return false
        val r = FishCatalog.rod(id)
        if (gold < r.price) return false
        gold -= r.price
        rods.add(id)
        return true
    }

    fun equipRod(id: Int): Boolean {
        if (!ownsRod(id)) return false
        rodIndex = id
        return true
    }

    fun buyPotion(): Boolean {
        if (gold < GameState.POTION_PRICE) return false
        gold -= GameState.POTION_PRICE
        potions++
        return true
    }

    fun usePotion(): Boolean {
        if (potions <= 0 || hp >= maxHp || potionCd > 0f) return false
        potions--
        val heal = max(1, (maxHp * 0.35f * role.potionPower).toInt())
        hp = min(maxHp, hp + heal)
        potionCd = 0.8f
        return true
    }

    // ---------------- Ikan ----------------
    fun addFish(id: Int, n: Int = 1) {
        fish[id] += n
        totalFished += n
    }

    fun sellFish(id: Int, n: Int = 1): Int {
        val count = min(n, fish[id])
        if (count <= 0) return 0
        fish[id] -= count
        val g = count * FishCatalog.fish(id).price
        gold += g
        return g
    }

    fun totalFishValue(): Int {
        var g = 0
        for (i in fish.indices) g += fish[i] * FishCatalog.FISH[i].price
        return g
    }

    fun sellAllFish(): Int {
        val g = totalFishValue()
        if (g > 0) {
            for (i in fish.indices) fish[i] = 0
            gold += g
        }
        return g
    }

    companion object {
        const val MAX_EQUIP = 10
    }
}
