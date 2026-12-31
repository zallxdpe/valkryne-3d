package com.yourapp.webtv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class SpawnPoint(
    var typeId: Int,
    var x: Float,
    var y: Float,
    val respawns: Boolean = true,
    val boss: Boolean = false
) {
    var alive: Boolean = true
    var respawnTimer: Float = 0f
}

/** Hasil tombol interaksi. */
object Interact {
    const val NONE = 0
    const val SHOP = 1
    const val FISH = 2
    const val ELDER = 3
    const val CHEST = 4
}

/** Peti Berkilau: dibuka pakai Kunci Peti (drop boss OP). Peluang pusaka 0,01%. */
class ShinyChest(val id: Int, val x: Float, val y: Float) {
    var opened: Boolean = false
}

/**
 * Semua state game: dunia, pemain, monster, efek, save/load.
 * GameView cuma baca/tulis lewat class ini.
 */
class GameState(private val ctx: Context) {
    val player = Player()

    var area: Int = AREA_WORLD
    var floorIndex: Int = 0
    var worldTiles: IntArray = WorldMap.generate()
    var floor: DungeonFloor? = null

    val enemies = ArrayList<Enemy>()
    val projectiles = ArrayList<Projectile>()
    val particles = ArrayList<Particle>()
    val texts = ArrayList<DamageText>()
    val slashes = ArrayList<SlashFx>()

    private val worldSpawns = ArrayList<SpawnPoint>()
    private val floorSpawns = ArrayList<SpawnPoint>()
    val npcs: List<Npc> = WorldMap.NPCS

    val bossDefeated = ArrayList<Int>()

    // peti berkilau
    val worldChests = ArrayList<ShinyChest>()
    val floorChests = ArrayList<ShinyChest>()

    var time: Float = 0f
    var dead: Boolean = false
    var message: String = ""
    var messageTimer: Float = 0f
    var portalCd: Float = 0f
    var shake: Float = 0f
    var mpAcc: Float = 0f

    private var respawnTick: Float = 0f
    private val rnd = Random(System.nanoTime())

    // 8 arah probe untuk cek tabrakan tile
    private val probeX = floatArrayOf(-1f, 1f, -1f, 1f, 1f, -1f, 0f, 0f)
    private val probeY = floatArrayOf(-1f, -1f, 1f, 1f, 0f, 0f, -1f, 1f)

    init {
        worldTiles = WorldMap.generate()
        buildWorldSpawns()
        buildWorldChests()
    }

    // ===================== TILE & TABRAKAN =====================

    fun tileW(): Int = if (area == AREA_DUNGEON) (floor?.w ?: WorldMap.W) else WorldMap.W
    fun tileH(): Int = if (area == AREA_DUNGEON) (floor?.h ?: WorldMap.H) else WorldMap.H

    fun tileAt(tx: Int, ty: Int): Int {
        val f = floor
        if (area == AREA_DUNGEON && f != null) return f.tileAt(tx, ty)
        return WorldMap.tileAt(worldTiles, tx, ty)
    }

    fun tileAtPx(x: Float, y: Float): Int =
        tileAt(WorldMap.worldToTile(x), WorldMap.worldToTile(y))

    fun walkable(x: Float, y: Float, r: Float): Boolean {
        if (Tiles.isBlocked(tileAtPx(x, y))) return false
        for (k in 0 until 8) {
            val t = tileAtPx(x + probeX[k] * r, y + probeY[k] * r)
            if (Tiles.isBlocked(t)) return false
        }
        return true
    }

    /** Proyektil berhenti kalau kena tembok/pohon/batu (air dilewati). */
    fun projectileBlocked(x: Float, y: Float): Boolean {
        val t = tileAtPx(x, y)
        return Tiles.isBlocked(t) && t != Tiles.WATER
    }

    // ===================== SPAWN MONSTER =====================

    private fun addSpawnsInRect(typeId: Int, x0: Int, y0: Int, x1: Int, y1: Int, count: Int, r: Random) {
        var tries = 0
        var added = 0
        while (added < count && tries < count * 60) {
            tries++
            val tx = x0 + r.nextInt(x1 - x0 + 1)
            val ty = y0 + r.nextInt(y1 - y0 + 1)
            val t = WorldMap.tileAt(worldTiles, tx, ty)
            if (Tiles.isBlocked(t) || t == Tiles.WATER) continue
            if (t == Tiles.PATH || t == Tiles.PORTAL || t == Tiles.DOCK || t == Tiles.BRIDGE) continue
            val ddx = tx - WorldMap.SPAWN_TX
            val ddy = ty - WorldMap.SPAWN_TY
            if (ddx * ddx + ddy * ddy < 81) continue
            worldSpawns.add(SpawnPoint(typeId, WorldMap.tileCenter(tx), WorldMap.tileCenter(ty)))
            added++
        }
    }

    private fun buildWorldSpawns() {
        worldSpawns.clear()
        val r = Random(24680)
        // sawah
        addSpawnsInRect(EnemyTypes.SLIME, 38, 4, 74, 27, 6, r)
        addSpawnsInRect(EnemyTypes.TIKUS, 38, 4, 74, 27, 5, r)
        addSpawnsInRect(EnemyTypes.GOBLIN_KECIL, 38, 4, 74, 27, 4, r)
        // hutan
        addSpawnsInRect(EnemyTypes.SERIGALA, 78, 4, 116, 36, 5, r)
        addSpawnsInRect(EnemyTypes.GOBLIN_PEJUANG, 78, 4, 116, 36, 4, r)
        addSpawnsInRect(EnemyTypes.LABALABA, 78, 4, 116, 36, 4, r)
        addSpawnsInRect(EnemyTypes.KELELAWAR, 78, 4, 100, 20, 3, r)
        // pinggir danau & kolam
        addSpawnsInRect(EnemyTypes.SILUMAN_AIR, 20, 32, 86, 74, 6, r)
        addSpawnsInRect(EnemyTypes.BUAYA, 33, 38, 86, 73, 4, r)
        // padang antara desa dan danau
        addSpawnsInRect(EnemyTypes.SLIME, 4, 30, 33, 54, 2, r)
        addSpawnsInRect(EnemyTypes.TIKUS, 4, 30, 33, 54, 2, r)
        addSpawnsInRect(EnemyTypes.GOBLIN_KECIL, 4, 30, 33, 54, 2, r)
        // sekitar jalan dungeon
        addSpawnsInRect(EnemyTypes.SERIGALA, 96, 56, 116, 86, 2, r)
        addSpawnsInRect(EnemyTypes.GOBLIN_PEJUANG, 96, 56, 116, 86, 2, r)
        // monster 3D tambahan (tier 2): orc, minotaur, kalajengking
        addSpawnsInRect(EnemyTypes.ORC_BRUTA, 78, 4, 116, 36, 3, r)
        addSpawnsInRect(EnemyTypes.ORC_BRUTA, 96, 56, 116, 86, 3, r)
        addSpawnsInRect(EnemyTypes.MINOTAUR, 88, 10, 116, 36, 2, r)
        addSpawnsInRect(EnemyTypes.MINOTAUR, 98, 60, 116, 86, 2, r)
        addSpawnsInRect(EnemyTypes.KALAJENGKING, 38, 4, 74, 27, 3, r)
        addSpawnsInRect(EnemyTypes.KALAJENGKING, 96, 56, 116, 86, 2, r)
    }

    private fun activeSpawns(): ArrayList<SpawnPoint> =
        if (area == AREA_DUNGEON) floorSpawns else worldSpawns

    private fun spawnEnemy(sp: SpawnPoint, idx: Int, world: Boolean) {
        val type = EnemyTypes.byId(sp.typeId)
        var hpScale = 1f
        var atkBonus = 0
        if (!world) {
            hpScale = 1f + 0.14f * floorIndex
            atkBonus = floorIndex
        } else if (!type.boss) {
            hpScale = 1f + max(0, player.level - 1) * 0.06f
        }
        enemies.add(Enemy(type, sp.x, sp.y, idx, hpScale, atkBonus))
    }

    private fun rebuildWorldEnemies() {
        enemies.clear()
        projectiles.clear()
        for (i in worldSpawns.indices) {
            val sp = worldSpawns[i]
            sp.alive = true
            sp.respawnTimer = 0f
            if (!sp.boss) spawnEnemy(sp, i, true)
        }
        val hasNaga = worldSpawns.any { it.typeId == EnemyTypes.NAGA_DANAU }
        if (!bossDefeated.contains(EnemyTypes.NAGA_DANAU) && !hasNaga) {
            worldSpawns.add(SpawnPoint(EnemyTypes.NAGA_DANAU,
                WorldMap.tileCenter(WorldMap.LAKE_CX), WorldMap.tileCenter(WorldMap.LAKE_CY),
                respawns = false, boss = true))
            val idx = worldSpawns.size - 1
            spawnEnemy(worldSpawns[idx], idx, true)
        } else if (!bossDefeated.contains(EnemyTypes.NAGA_DANAU) && hasNaga) {
            val idx = worldSpawns.indexOfFirst { it.typeId == EnemyTypes.NAGA_DANAU }
            if (idx >= 0) spawnEnemy(worldSpawns[idx], idx, true)
        }
    }

    fun onEnemyKilled(spawnIndex: Int, e: Enemy) {
        val list = activeSpawns()
        if (spawnIndex < 0 || spawnIndex >= list.size) return
        val sp = list[spawnIndex]
        sp.alive = false
        sp.respawnTimer = if (sp.boss) 99999f else 16f + rnd.nextFloat() * 12f
    }

    fun onBossKilled(typeId: Int) {
        if (typeId == EnemyTypes.NAGA_DANAU || typeId == EnemyTypes.RAJA_IBLIS) {
            if (!bossDefeated.contains(typeId)) bossDefeated.add(typeId)
        }
        // Kunci Peti Berkilau: Raja Iblis Abadi PASTI drop, boss lain 20%.
        var key = false
        if (typeId == EnemyTypes.RAJA_IBLIS) key = true
        else if (typeId == EnemyTypes.RAJA_GOBLIN || typeId == EnemyTypes.NAGA_DANAU ||
            typeId == EnemyTypes.KSATRIA_KEGELAPAN) key = rnd.nextFloat() < 0.2f
        if (key) {
            player.keys++
            showMessage("${EnemyTypes.byId(typeId).name} dikalahkan! +1 Kunci Peti Berkilau (punya ${player.keys}).", 3.2f)
        }
        save()
    }

    // ===================== NEW GAME / DUNGEON =====================

    fun newGame(role: Role) {
        player.reset(role)
        area = AREA_WORLD
        floor = null
        floorIndex = 0
        bossDefeated.clear()
        worldTiles = WorldMap.generate()
        buildWorldSpawns()
        buildWorldChests()
        rebuildWorldEnemies()
        particles.clear(); texts.clear(); slashes.clear()
        dead = false
        portalCd = 0f
        message = ""
        messageTimer = 0f
        time = 0f
        save()
    }

    fun enterDungeon() {
        area = AREA_DUNGEON
        loadFloor(0)
        showMessage("Memasuki Dungeon — Lantai 1")
    }

    private fun exitDungeonToWorld() {
        area = AREA_WORLD
        floor = null
        floorIndex = 0
        enemies.clear()
        projectiles.clear()
        rebuildWorldEnemies()
        player.x = WorldMap.tileCenter(WorldMap.PORTAL_TX)
        player.y = WorldMap.tileCenter(WorldMap.PORTAL_TY + 2)
        portalCd = 1.2f
    }

    private fun loadFloor(index: Int) {
        val idx = index.coerceIn(0, DungeonGen.FLOORS - 1)
        floorIndex = idx
        val f = DungeonGen.generate(idx)
        floor = f
        enemies.clear()
        projectiles.clear()
        floorSpawns.clear()
        for (s in f.spawns) {
            if (s.boss && bossDefeated.contains(s.typeId)) continue
            floorSpawns.add(SpawnPoint(s.typeId, WorldMap.tileCenter(s.tx), WorldMap.tileCenter(s.ty),
                respawns = !s.boss, boss = s.boss))
        }
        for (i in floorSpawns.indices) spawnEnemy(floorSpawns[i], i, false)
        buildFloorChest(f, idx)
        player.x = WorldMap.tileCenter(f.entryTx)
        player.y = WorldMap.tileCenter(f.entryTy + 1)
        portalCd = 0.7f
    }

    private fun onPortal() {
        if (area == AREA_WORLD) {
            enterDungeon()
            return
        }
        if (floorIndex >= DungeonGen.FLOORS - 1) {
            val bossAlive = enemies.any { it.alive && it.type.id == EnemyTypes.RAJA_IBLIS }
            if (bossAlive) {
                showMessage("Kalahkan Raja Iblis Abadi dulu!")
                portalCd = 1.0f
                return
            }
            exitDungeonToWorld()
            showMessage("Dungeon selesai! Kau kembali ke dunia.")
            return
        }
        loadFloor(floorIndex + 1)
        showMessage("Turun ke Lantai ${floorIndex + 1}")
    }

    private fun onStairsUp() {
        if (area != AREA_DUNGEON) return
        if (floorIndex <= 0) {
            exitDungeonToWorld()
            showMessage("Keluar dari dungeon")
        } else {
            loadFloor(floorIndex - 1)
            showMessage("Naik ke Lantai ${floorIndex + 1}")
        }
    }

    // ===================== INTERAKSI =====================

    fun nearestNpc(maxDist: Float = 62f): Npc? {
        if (area != AREA_WORLD) return null
        var best: Npc? = null
        var bestD = maxDist * maxDist
        for (n in npcs) {
            val dx = n.x - player.x
            val dy = n.y - player.y
            val d = dx * dx + dy * dy
            if (d <= bestD) {
                bestD = d
                best = n
            }
        }
        return best
    }

    fun nearWater(maxDist: Float = 40f): Boolean {
        if (area != AREA_WORLD) return false
        for (k in 0 until 12) {
            val a = k * 6.2832f / 12f
            val t = tileAtPx(player.x + cos(a) * maxDist, player.y + sin(a) * maxDist)
            if (t == Tiles.WATER) return true
        }
        return false
    }

    fun onDock(): Boolean = area == AREA_WORLD && tileAtPx(player.x, player.y) == Tiles.DOCK

    fun canFishHere(): Boolean = nearWater(40f) || onDock()

    fun fishingDockBonus(): Float = if (onDock()) 0.9f else 0f

    /** 0 = ga ada, 1 = toko, 2 = mancing, 3 = kepala desa */
    fun interact(): Int {
        val npc = nearestNpc()
        if (npc != null) return if (npc.kind == NpcKind.ELDER) Interact.ELDER else Interact.SHOP
        if (nearestChest() != null) return Interact.CHEST
        if (canFishHere()) return Interact.FISH
        return Interact.NONE
    }

    // ===================== PETI BERKILAU =====================

    private fun chestSpot(tx: Int, ty: Int): FloatArray {
        val ok = { x: Int, y: Int ->
            x in 2 until WorldMap.W - 2 && y in 2 until WorldMap.H - 2 &&
                !Tiles.isBlocked(worldTiles[y * WorldMap.W + x]) &&
                worldTiles[y * WorldMap.W + x] != Tiles.WATER &&
                worldTiles[y * WorldMap.W + x] != Tiles.PORTAL
        }
        if (ok(tx, ty)) return floatArrayOf(WorldMap.tileCenter(tx), WorldMap.tileCenter(ty))
        for (r in 1..16) {
            for (dy in -r..r) for (dx in -r..r) {
                if (max(kotlin.math.abs(dx), kotlin.math.abs(dy)) != r) continue
                if (ok(tx + dx, ty + dy)) return floatArrayOf(WorldMap.tileCenter(tx + dx), WorldMap.tileCenter(ty + dy))
            }
        }
        return floatArrayOf(WorldMap.tileCenter(tx), WorldMap.tileCenter(ty))
    }

    /** 4 peti berkilau di dunia: hutan, pulau danau, kolam timur, plaza dungeon. */
    private fun buildWorldChests() {
        worldChests.clear()
        val spots = arrayOf(intArrayOf(108, 24), intArrayOf(WorldMap.LAKE_CX, WorldMap.LAKE_CY),
            intArrayOf(92, 47), intArrayOf(107, 76))
        for (i in spots.indices) {
            val pos = chestSpot(spots[i][0], spots[i][1])
            val c = ShinyChest(i, pos[0], pos[1])
            c.opened = player.chestOpen[i]
            worldChests.add(c)
        }
    }

    /** 1 peti berkilau per lantai dungeon, di tile STONE terjauh dari pintu masuk. */
    private fun buildFloorChest(f: DungeonFloor, idx: Int) {
        floorChests.clear()
        var bestTx = f.entryTx
        var bestTy = f.entryTy
        var bestD = -1f
        for (ty in 0 until f.h) for (tx in 0 until f.w) {
            if (f.tileAt(tx, ty) != Tiles.STONE) continue
            val dx = (tx - f.entryTx).toFloat()
            val dy = (ty - f.entryTy).toFloat()
            val d = dx * dx + dy * dy
            if (d > bestD) { bestD = d; bestTx = tx; bestTy = ty }
        }
        val id = 10 + idx
        val c = ShinyChest(id, WorldMap.tileCenter(bestTx), WorldMap.tileCenter(bestTy))
        c.opened = player.chestOpen[id]
        floorChests.add(c)
    }

    fun chestsHere(): List<ShinyChest> = if (area == AREA_DUNGEON) floorChests else worldChests

    fun nearestChest(maxDist: Float = 58f): ShinyChest? {
        var best: ShinyChest? = null
        var bestD = maxDist * maxDist
        for (c in chestsHere()) {
            val dx = c.x - player.x
            val dy = c.y - player.y
            val d = dx * dx + dy * dy
            if (d <= bestD) { bestD = d; best = c }
        }
        return best
    }

    fun nearUnopenedChest(maxDist: Float = 58f): ShinyChest? = nearestChest(maxDist)?.takeIf { !it.opened }

    fun openChest(c: ShinyChest) {
        val p = player
        if (c.opened) { showMessage("Peti ini sudah terbuka kosong.", 1.6f); return }
        if (p.keys <= 0) {
            showMessage("Peti Berkilau butuh Kunci Peti! Drop dari Raja Iblis Abadi (Peluang pusaka 0,01%).", 3.2f)
            return
        }
        p.keys--
        c.opened = true
        p.chestOpen[c.id] = true
        p.chestsOpened++
        if (!p.hasSpecial && rnd.nextFloat() < Specials.DROP_RATE) {
            p.hasSpecial = true
            hpFull()
            showMessage("PUSAKA ${Specials.nameOf(p.role)} DIDAPAT! (0,01%) ATK+45% HP+20% DEF+25%", 5f)
            ringBurst(c.x, c.y, 30, Specials.colorOf(p.role), 95f)
            ringBurst(c.x, c.y, 18, 0xFFFFF59D.toInt(), 60f)
        } else if (p.hasSpecial) {
            val g = 150 + rnd.nextInt(250)
            p.gold += g + 2000
            p.potions += 1
            showMessage("Peti terbuka. Pusaka sudah dimiliki → dilebur: +${g + 2000} G, +1 Potion.", 3.5f)
        } else {
            val g = 150 + rnd.nextInt(250)
            p.gold += g
            p.potions += 1
            showMessage("Peti terbuka! Pusaka 0,01% belum beruntung. Dapat +$g G & +1 Potion.", 3.5f)
        }
        burst(c.x, c.y, 40, 0xFFFFD54F.toInt(), 95f)
        save()
    }

    private fun hpFull() {
        player.hp = player.maxHp
        player.mp = player.maxMp
    }

    // ===================== EFEK =====================

    fun showMessage(text: String, duration: Float = 2.5f) {
        message = text
        messageTimer = duration
    }

    fun burst(x: Float, y: Float, count: Int, color: Int, speed: Float) {
        val n = if (GameSettings.quality == GameSettings.Q_LOW) max(2, count / 3) else count
        for (k in 0 until n) {
            val a = rnd.nextFloat() * 6.2832f
            val sp = speed * (0.35f + rnd.nextFloat() * 0.75f)
            val life = 0.35f + rnd.nextFloat() * 0.35f
            particles.add(Particle(x, y, cos(a) * sp, sin(a) * sp, life, life, color, 4f + rnd.nextFloat() * 3f))
        }
    }

    fun ringBurst(x: Float, y: Float, count: Int, color: Int, radius: Float) {
        for (k in 0 until count) {
            val a = k * 6.2832f / count
            particles.add(Particle(x + cos(a) * radius * 0.6f, y + sin(a) * radius * 0.6f,
                cos(a) * radius * 2.2f, sin(a) * radius * 2.2f, 0.4f, 0.4f, color, 6f))
        }
    }

    fun levelUpFx() {
        ringBurst(player.x, player.y, 18, 0xFFFFEB3B.toInt(), 60f)
        ringBurst(player.x, player.y, 12, 0xFF80DEEA.toInt(), 40f)
    }

    // ===================== UPDATE =====================

    fun update(dt: Float, moveX: Float, moveY: Float) {
        time += dt
        if (messageTimer > 0f) {
            messageTimer -= dt
            if (messageTimer <= 0f) message = ""
        }
        if (portalCd > 0f) portalCd -= dt

        val p = player
        if (!dead) {
            val mag0 = sqrt(moveX * moveX + moveY * moveY)
            if (mag0 > 0.12f) {
                val ux = moveX / mag0
                val uy = moveY / mag0
                val scale = if (mag0 > 1f) 1f else mag0
                val stepX = ux * p.role.speed * scale * dt
                val stepY = uy * p.role.speed * scale * dt
                if (walkable(p.x + stepX, p.y, 9f)) p.x += stepX
                if (walkable(p.x, p.y + stepY, 9f)) p.y += stepY
                p.facingX = ux
                p.facingY = uy
                p.walkAnim += dt * 9f
            }
        }

        Battle.update(this, dt)

        // buang monster mati dari list
        val it = enemies.iterator()
        while (it.hasNext()) if (!it.next().alive) it.remove()

        // respawn berkala (cuma kalau pemain lagi jauh)
        respawnTick -= dt
        if (respawnTick <= 0f) {
            respawnTick = 1f
            val list = activeSpawns()
            val world = area == AREA_WORLD
            for (i in list.indices) {
                val sp = list[i]
                if (sp.alive || !sp.respawns) continue
                sp.respawnTimer -= 1f
                if (sp.respawnTimer <= 0f) {
                    val dx = sp.x - p.x
                    val dy = sp.y - p.y
                    if (dx * dx + dy * dy < 300f * 300f) {
                        sp.respawnTimer = 3f
                        continue
                    }
                    sp.alive = true
                    spawnEnemy(sp, i, world)
                }
            }
        }

        // trigger portal / tangga
        if (!dead && portalCd <= 0f) {
            val t = tileAtPx(p.x, p.y)
            if (t == Tiles.PORTAL) onPortal()
            else if (t == Tiles.STAIRS_UP) onStairsUp()
        }
    }

    fun onPlayerDeath() {
        if (dead) return
        dead = true
    }

    fun respawn() {
        val p = player
        val lost = (p.gold * 0.15f).toInt()
        p.gold -= lost
        p.hp = p.maxHp
        p.mp = p.maxMp
        dead = false
        if (area == AREA_DUNGEON) exitDungeonToWorld()
        p.x = WorldMap.spawnX()
        p.y = WorldMap.spawnY()
        portalCd = 1.0f
        showMessage("Bangkit di desa. Kehilangan $lost gold.")
        save()
    }

    fun areaName(): String {
        if (area == AREA_DUNGEON) return "Dungeon Lantai ${floorIndex + 1}/${DungeonGen.FLOORS}"
        val tx = WorldMap.worldToTile(player.x)
        val ty = WorldMap.worldToTile(player.y)
        return when {
            tx < 35 && ty < 29 -> "Desa"
            tx in 35..77 && ty < 32 -> "Sawah"
            tx >= 77 && ty < 40 -> "Hutan"
            tx >= 100 && ty >= 56 -> "Lereng Dungeon"
            else -> "Pinggir Danau"
        }
    }

    // ===================== SAVE / LOAD =====================

    fun save() {
        try {
            val p = player
            val o = JSONObject()
            o.put("v", 1)
            o.put("role", p.role.id)
            o.put("level", p.level)
            o.put("xp", p.xp)
            o.put("hp", p.hp)
            o.put("mp", p.mp)
            o.put("gold", p.gold)
            o.put("x", p.x.toDouble())
            o.put("y", p.y.toDouble())
            o.put("weaponLv", p.weaponLv)
            o.put("armorLv", p.armorLv)
            o.put("potions", p.potions)
            o.put("rodIndex", p.rodIndex)
            o.put("totalFished", p.totalFished)
            o.put("totalKills", p.totalKills)
            o.put("fish", JSONArray(p.fish.toList()))
            o.put("rods", JSONArray(p.rods.toList()))
            o.put("boss", JSONArray(bossDefeated.toList()))
            o.put("tiers", JSONArray(p.tiers.toList()))
            o.put("special", p.hasSpecial)
            o.put("keys", p.keys)
            o.put("chestsOpened", p.chestsOpened)
            val cb = StringBuilder()
            for (b in p.chestOpen) cb.append(if (b) '1' else '0')
            o.put("chestOpen", cb.toString())
            ctx.getSharedPreferences(SAVE_PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_SAVE, o.toString()).apply()
        } catch (e: Exception) {
            // gagal save gak boleh bikin game crash
        }
    }

    fun hasSave(): Boolean {
        val s = ctx.getSharedPreferences(SAVE_PREFS, Context.MODE_PRIVATE).getString(KEY_SAVE, null)
        return s != null && s.length > 2
    }

    fun load(): Boolean {
        try {
            val s = ctx.getSharedPreferences(SAVE_PREFS, Context.MODE_PRIVATE).getString(KEY_SAVE, null)
                ?: return false
            val o = JSONObject(s)
            val p = player
            p.reset(Role.byId(o.optInt("role", 0)))
            p.level = o.optInt("level", 1).coerceAtLeast(1)
            p.xp = o.optInt("xp", 0)
            p.gold = o.optInt("gold", 0)
            p.weaponLv = o.optInt("weaponLv", 0).coerceIn(0, Player.MAX_EQUIP)
            p.armorLv = o.optInt("armorLv", 0).coerceIn(0, Player.MAX_EQUIP)
            p.potions = o.optInt("potions", 0)
            p.totalFished = o.optInt("totalFished", 0)
            p.totalKills = o.optInt("totalKills", 0)

            val fishArr = o.optJSONArray("fish")
            if (fishArr != null) {
                for (i in p.fish.indices) if (i < fishArr.length()) p.fish[i] = fishArr.optInt(i, 0)
            }
            val rodsArr = o.optJSONArray("rods")
            p.rods.clear()
            if (rodsArr != null) {
                for (i in 0 until rodsArr.length()) {
                    val id = rodsArr.optInt(i, 0)
                    if (id in FishCatalog.RODS.indices && !p.rods.contains(id)) p.rods.add(id)
                }
            }
            if (p.rods.isEmpty()) p.rods.add(0)
            p.rodIndex = o.optInt("rodIndex", 0).coerceIn(0, FishCatalog.RODS.size - 1)
            if (!p.ownsRod(p.rodIndex)) p.rodIndex = p.rods[0]

            bossDefeated.clear()
            val bossArr = o.optJSONArray("boss")
            if (bossArr != null) {
                for (i in 0 until bossArr.length()) bossDefeated.add(bossArr.optInt(i, 0))
            }
            val tiersArr = o.optJSONArray("tiers")
            if (tiersArr != null) {
                for (i in 0 until min(3, tiersArr.length())) p.tiers[i] = tiersArr.optInt(i, 0).coerceIn(0, Tier.values().size - 1)
            }
            p.hasSpecial = o.optBoolean("special", false)
            p.keys = o.optInt("keys", 0).coerceAtLeast(0)
            p.chestsOpened = o.optInt("chestsOpened", 0).coerceAtLeast(0)
            val co = o.optString("chestOpen", "")
            for (i in 0 until min(p.chestOpen.size, co.length)) p.chestOpen[i] = co[i] == '1'

            p.hp = o.optInt("hp", p.maxHp).coerceIn(1, p.maxHp)
            p.mp = o.optInt("mp", p.maxMp).coerceIn(0, p.maxMp)

            val sx = o.optDouble("x", WorldMap.spawnX().toDouble()).toFloat()
            val sy = o.optDouble("y", WorldMap.spawnY().toDouble()).toFloat()

            area = AREA_WORLD
            floor = null
            floorIndex = 0
            worldTiles = WorldMap.generate()
            buildWorldSpawns()
            buildWorldChests()
            rebuildWorldEnemies()
            dead = false
            message = ""
            portalCd = 1.0f
            particles.clear(); texts.clear(); slashes.clear()
            if (walkable(sx, sy, 9f)) {
                p.x = sx
                p.y = sy
            } else {
                p.x = WorldMap.spawnX()
                p.y = WorldMap.spawnY()
            }
            return true
        } catch (e: Exception) {
            return false
        }
    }

    companion object {
        const val SAVE_PREFS = "rpg_fantasi_save"
        const val KEY_SAVE = "save"
        const val POTION_PRICE = 25
        const val AREA_WORLD = 0
        const val AREA_DUNGEON = 1
    }
}
