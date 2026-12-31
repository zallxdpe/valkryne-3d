package com.yourapp.webtv

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class Projectile(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var radius: Float, var damage: Int, val fromPlayer: Boolean,
    var life: Float, val kind: Int, var splash: Float = 0f,
    val color: Int = 0xFFFFFFFF.toInt()
)

class DamageText(
    var x: Float, var y: Float, var text: String, var color: Int,
    var life: Float = 0.9f, var crit: Boolean = false
)

class Particle(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var life: Float, var maxLife: Float, var color: Int, var size: Float
)

class SlashFx(
    var x: Float, var y: Float, var angle: Float, var arc: Float,
    var radius: Float, var life: Float, var maxLife: Float,
    var color: Int, var full: Boolean = false
)

/**
 * Semua logika pertarungan real-time: serangan pemain, skill 3 role,
 * AI monster, proyektil, ledakan bom, damage number, partikel.
 */
object Battle {
    const val PROJ_ARROW = 0
    const val PROJ_BOMB = 1
    const val PROJ_ENEMY_BOLT = 2
    const val PROJ_FIREBALL = 3
    const val PROJ_SKILL_BOMB = 4

    private const val TAU = 6.2831855f
    private val rnd = Random(97531)

    // ===================== SERANGAN PEMAIN =====================

    fun playerAttack(s: GameState) {
        val p = s.player
        if (s.dead || p.attackCd > 0f) return
        p.attackCd = p.role.attackCooldown
        p.atkAnim = 0.30f
        val fx = p.facingX
        val fy = p.facingY
        when (p.role) {
            Role.PALADIN -> {
                melee(s, p.x, p.y, fx, fy, p.role.attackRange, 0.95f, p.attack, 95f, 0f)
                s.slashes.add(SlashFx(p.x + fx * 12f, p.y + fy * 12f, atan2(fy, fx), 1.9f,
                    p.role.attackRange, 0.16f, 0.16f, 0xFFE0F7FA.toInt(), false))
            }
            Role.ARCHER -> {
                spawnArrow(s, p, fx, fy, 440f, p.role.attackRange / 440f, p.attack, 0f)
            }
            Role.ALCHEMY -> {
                val sp = 285f
                s.projectiles.add(Projectile(p.x + fx * 16f, p.y + fy * 16f, fx * sp, fy * sp,
                    9f, p.attack, true, 0.60f, PROJ_BOMB, 50f, 0xFF7CB342.toInt()))
            }
        }
    }

    fun playerSkill(s: GameState) {
        val p = s.player
        if (s.dead) return
        if (p.skillCd > 0f) {
            s.showMessage("Skill masih cooldown!")
            return
        }
        if (p.mp < p.role.skillCost) {
            s.showMessage("MP kurang! Butuh ${p.role.skillCost} MP")
            return
        }
        p.mp -= p.role.skillCost
        p.skillCd = p.role.skillCooldown
        p.skillAnim = 0.55f
        p.atkAnim = 0.45f
        val fx = p.facingX
        val fy = p.facingY
        when (p.role) {
            Role.PALADIN -> {
                melee(s, p.x, p.y, 0f, 0f, 88f, 3.2f, (p.attack * 1.6f).toInt(), 175f, 0.55f, true)
                s.slashes.add(SlashFx(p.x, p.y, 0f, TAU, 88f, 0.32f, 0.32f, 0xFFFFD54F.toInt(), true))
                s.ringBurst(p.x, p.y, 14, 0xFFFFD54F.toInt(), 88f)
                s.shake = max(s.shake, 0.18f)
            }
            Role.ARCHER -> {
                for (i in -2..2) {
                    spawnArrow(s, p, fx, fy, 470f, 0.72f, (p.attack * 0.85f).toInt(), i * 0.155f)
                }
                s.ringBurst(p.x, p.y, 8, 0xFFDCEDC8.toInt(), 30f)
            }
            Role.ALCHEMY -> {
                val sp = 275f
                s.projectiles.add(Projectile(p.x + fx * 18f, p.y + fy * 18f, fx * sp, fy * sp,
                    12f, (p.attack * 2.0f).toInt(), true, 0.34f, PROJ_SKILL_BOMB, 86f, 0xFF80DEEA.toInt()))
            }
        }
    }

    private fun spawnArrow(s: GameState, p: Player, fx: Float, fy: Float, speed: Float,
                           life: Float, dmg: Int, angleOffset: Float) {
        val ang = atan2(fy, fx) + angleOffset
        s.projectiles.add(Projectile(p.x + cos(ang) * 16f, p.y + sin(ang) * 16f,
            cos(ang) * speed, sin(ang) * speed, 6f, dmg, true, life, PROJ_ARROW, 0f,
            0xFFEFEBE9.toInt()))
    }

    private fun melee(s: GameState, cx: Float, cy: Float, fx: Float, fy: Float, range: Float,
                      arcHalf: Float, dmg: Int, knock: Float, stun: Float, full: Boolean = false) {
        val faceAng = if (fx == 0f && fy == 0f) 0f else atan2(fy, fx)
        for (e in s.enemies) {
            if (!e.alive) continue
            val dx = e.x - cx
            val dy = e.y - cy
            val dist = sqrt(dx * dx + dy * dy)
            if (dist > range + e.type.radius) continue
            if (!full && dist > 22f) {
                var diff = atan2(dy, dx) - faceAng
                while (diff > 3.14159f) diff -= TAU
                while (diff < -3.14159f) diff += TAU
                if (abs(diff) > arcHalf) continue
            }
            val inv = if (dist > 0.01f) 1f / dist else 0f
            damageEnemy(s, e, dmg, dx * inv * knock, dy * inv * knock, stun)
        }
    }

    // ===================== DAMAGE =====================

    fun damageEnemy(s: GameState, e: Enemy, raw: Int, kx: Float = 0f, ky: Float = 0f, stun: Float = 0f) {
        if (!e.alive) return
        val crit = rnd.nextFloat() < 0.12f
        var dmg = raw - (e.type.def * 0.6f).toInt()
        if (crit) dmg = (dmg * 1.5f).toInt()
        dmg = dmg.coerceAtLeast(1)
        e.hp -= dmg
        e.hitFlash = 0.16f
        e.hpBarTimer = 3f
        e.knockX += kx
        e.knockY += ky
        if (stun > 0f) {
            e.stun = max(e.stun, stun)
            e.windup = 0f
        }
        if (e.ai == 0) {
            e.ai = 1
            e.noticeTimer = 1.0f
        }
        s.texts.add(DamageText(e.x + (rnd.nextFloat() - 0.5f) * 16f,
            e.y - e.type.radius - 4f, (if (crit) "KRITIS " else "") + dmg,
            if (crit) 0xFFFFEB3B.toInt() else 0xFFFFFFFF.toInt(), 0.9f, crit))
        s.burst(e.x, e.y, 5, 0xFFEF5350.toInt(), e.type.radius * 0.9f)
        if (e.hp <= 0) killEnemy(s, e)
    }

    fun killEnemy(s: GameState, e: Enemy) {
        if (!e.alive) return
        e.alive = false
        val p = s.player
        p.totalKills++
        val gold = e.type.goldMin + rnd.nextInt(e.type.goldMax - e.type.goldMin + 1)
        p.gold += gold
        val naik = p.gainXp(e.type.xp)
        s.texts.add(DamageText(e.x, e.y - e.type.radius - 18f, "+${e.type.xp} EXP", 0xFF81C784.toInt(), 1.4f))
        s.texts.add(DamageText(e.x, e.y - e.type.radius - 36f, "+$gold G", 0xFFFFD54F.toInt(), 1.4f))
        if (rnd.nextFloat() < 0.18f) {
            p.potions++
            s.texts.add(DamageText(e.x, e.y - e.type.radius - 54f, "+1 Potion", 0xFF80DEEA.toInt(), 1.4f))
        }
        s.burst(e.x, e.y, if (e.isBoss) 44 else 14, e.type.color, if (e.isBoss) 130f else 55f)
        if (naik > 0) {
            s.showMessage("NAIK LEVEL ${p.level}! HP & MP penuh.")
            s.levelUpFx()
        }
        if (e.isBoss) {
            s.showMessage("${e.type.name} dikalahkan!")
            s.onBossKilled(e.type.id)
        }
        if (e.spawnIndex >= 0) s.onEnemyKilled(e.spawnIndex, e)
    }

    fun damagePlayer(s: GameState, raw: Int) {
        val p = s.player
        if (s.dead || p.hurtCd > 0f) return
        var dmg = raw - (p.defense * 0.55f).toInt()
        dmg = dmg.coerceAtLeast(1)
        p.hp -= dmg
        p.hurtCd = 0.35f
        s.shake = 0.22f
        s.texts.add(DamageText(p.x, p.y - 28f, "-$dmg", 0xFFFF5252.toInt(), 1.0f))
        s.burst(p.x, p.y, 4, 0xFFFF5252.toInt(), 32f)
        if (p.hp <= 0) {
            p.hp = 0
            s.onPlayerDeath()
        }
    }

    private fun explode(s: GameState, pr: Projectile) {
        for (e in s.enemies) {
            if (!e.alive) continue
            val dx = e.x - pr.x
            val dy = e.y - pr.y
            val sq = dx * dx + dy * dy
            val rr = pr.splash + e.type.radius
            if (sq <= rr * rr) {
                val dist = sqrt(sq)
                val inv = if (dist > 0.5f) 1f / dist else 0f
                damageEnemy(s, e, pr.damage, dx * inv * 120f, dy * inv * 120f, 0f)
            }
        }
        val n = if (GameSettings.quality == GameSettings.Q_LOW) 8 else 18
        for (k in 0 until n) {
            val a = k * TAU / n
            val sp = pr.splash * (0.5f + rnd.nextFloat())
            s.particles.add(Particle(pr.x, pr.y, cos(a) * sp, sin(a) * sp, 0.45f, 0.45f, pr.color, 7f))
        }
        s.slashes.add(SlashFx(pr.x, pr.y, 0f, TAU, pr.splash * 0.85f, 0.26f, 0.26f,
            0xFFFFEB3B.toInt(), true))
        s.shake = max(s.shake, 0.15f)
    }

    private fun distFromHome(x: Float, y: Float, e: Enemy): Float {
        val dx = x - e.homeX
        val dy = y - e.homeY
        return sqrt(dx * dx + dy * dy)
    }

    private fun shootEnemy(s: GameState, e: Enemy, ux: Float, uy: Float) {
        val speed = if (e.isBoss) 235f else 265f
        val r = if (e.isBoss) 11f else 7f
        val col = if (e.isBoss) 0xFFFF7043.toInt() else 0xFFCE93D8.toInt()
        val dmg = if (e.isBoss) e.atk else (e.atk * 0.8f).toInt()
        s.projectiles.add(Projectile(e.x + ux * e.type.radius * 0.6f, e.y + uy * e.type.radius * 0.6f,
            ux * speed, uy * speed, r, dmg.coerceAtLeast(1), false, 3.4f,
            if (e.isBoss) PROJ_FIREBALL else PROJ_ENEMY_BOLT, 0f, col))
    }

    // ===================== UPDATE TIAP FRAME =====================

    fun update(s: GameState, dt: Float) {
        val p = s.player

        if (p.attackCd > 0f) p.attackCd -= dt
        if (p.skillCd > 0f) p.skillCd -= dt
        if (p.hurtCd > 0f) p.hurtCd -= dt
        if (p.potionCd > 0f) p.potionCd -= dt
        if (p.atkAnim > 0f) p.atkAnim -= dt
        if (p.skillAnim > 0f) p.skillAnim -= dt

        // regen MP pelan-pelan
        s.mpAcc += 2.2f * dt
        while (s.mpAcc >= 1f) {
            s.mpAcc -= 1f
            if (p.mp < p.maxMp) p.mp++
        }

        // ---------------- Proyektil ----------------
        var i = 0
        while (i < s.projectiles.size) {
            val pr = s.projectiles[i]
            pr.x += pr.vx * dt
            pr.y += pr.vy * dt
            pr.life -= dt
            var remove = false
            if (pr.fromPlayer) {
                for (e in s.enemies) {
                    if (!e.alive) continue
                    val dx = e.x - pr.x
                    val dy = e.y - pr.y
                    val rr = pr.radius + e.type.radius
                    if (dx * dx + dy * dy <= rr * rr) {
                        if (pr.splash > 0f) explode(s, pr)
                        else damageEnemy(s, e, pr.damage, pr.vx * 0.10f, pr.vy * 0.10f, 0f)
                        remove = true
                        break
                    }
                }
            } else {
                val dx = p.x - pr.x
                val dy = p.y - pr.y
                val rr = pr.radius + 10f
                if (dx * dx + dy * dy <= rr * rr) {
                    damagePlayer(s, pr.damage)
                    remove = true
                }
            }
            if (!remove && pr.life <= 0f) {
                if (pr.splash > 0f) explode(s, pr)
                remove = true
            }
            if (!remove && s.projectileBlocked(pr.x, pr.y)) {
                if (pr.splash > 0f) explode(s, pr) else s.burst(pr.x, pr.y, 3, 0xFFBDBDBD.toInt(), 20f)
                remove = true
            }
            if (remove) s.projectiles.removeAt(i) else i++
        }

        // ---------------- Monster (AI) ----------------
        for (e in s.enemies) {
            if (!e.alive) continue
            e.anim += dt * 3f
            if (e.hitFlash > 0f) e.hitFlash -= dt
            if (e.hpBarTimer > 0f) e.hpBarTimer -= dt
            if (e.noticeTimer > 0f) e.noticeTimer -= dt
            if (e.attackTimer > 0f) e.attackTimer -= dt

            // efek knockback
            if (abs(e.knockX) + abs(e.knockY) > 2f) {
                val nx = e.x + e.knockX * dt
                val ny = e.y + e.knockY * dt
                if (s.walkable(nx, e.y, e.type.radius * 0.4f)) e.x = nx
                if (s.walkable(e.x, ny, e.type.radius * 0.4f)) e.y = ny
                val decay = max(0f, 1f - 7f * dt)
                e.knockX *= decay
                e.knockY *= decay
            }
            if (e.stun > 0f) {
                e.stun -= dt
                continue
            }
            if (s.dead) {
                e.ai = 0
                continue
            }

            // pukulan yang lagi di-ayunkan
            if (e.windup > 0f) {
                e.windup -= dt
                if (e.windup <= 0f) {
                    val dx = p.x - e.x
                    val dy = p.y - e.y
                    val reach = e.type.radius + 34f
                    if (dx * dx + dy * dy <= reach * reach) damagePlayer(s, e.atk)
                    s.slashes.add(SlashFx(e.x + e.windupDirX * e.type.radius * 0.6f,
                        e.y + e.windupDirY * e.type.radius * 0.6f,
                        atan2(e.windupDirY, e.windupDirX), 1.6f, e.type.radius + 20f,
                        0.18f, 0.18f, e.type.accent, false))
                }
                continue
            }

            val dx = p.x - e.x
            val dy = p.y - e.y
            val dist = sqrt(dx * dx + dy * dy)

            when (e.ai) {
                0 -> { // santai berkeliaran
                    if (dist < e.type.aggro) {
                        e.ai = 1
                        e.noticeTimer = 1.0f
                    } else {
                        e.wanderTimer -= dt
                        if (e.wanderTimer <= 0f) {
                            e.wanderTimer = 1.2f + rnd.nextFloat() * 2.2f
                            e.wanderAngle = rnd.nextFloat() * TAU
                        }
                        val sp = e.type.speed * 0.35f
                        val nx = e.x + cos(e.wanderAngle) * sp * dt
                        val ny = e.y + sin(e.wanderAngle) * sp * dt
                        if (s.walkable(nx, ny, e.type.radius * 0.5f) &&
                            distFromHome(nx, ny, e) < 130f) {
                            e.x = nx
                            e.y = ny
                        } else {
                            e.wanderTimer = 0f
                        }
                    }
                }
                1 -> { // mengejar & menyerang
                    if (dist > e.type.aggro * 2.1f) {
                        e.ai = 2
                        e.windup = 0f
                    } else if (dist > 1f) {
                        val ux = dx / dist
                        val uy = dy / dist
                        e.facing = if (ux >= 0f) 1f else -1f
                        val stopAt = if (e.type.ranged) 120f else e.type.radius + 14f
                        if (dist > stopAt) {
                            val sp = e.type.speed
                            val nx = e.x + ux * sp * dt
                            val ny = e.y + uy * sp * dt
                            if (s.walkable(nx, e.y, e.type.radius * 0.45f)) e.x = nx
                            if (s.walkable(e.x, ny, e.type.radius * 0.45f)) e.y = ny
                        }
                        if (e.attackTimer <= 0f) {
                            if (e.type.ranged) {
                                if (dist < 330f) {
                                    shootEnemy(s, e, ux, uy)
                                    e.attackTimer = if (e.isBoss) 1.6f else 2.4f
                                }
                            } else if (dist < e.type.radius + 30f) {
                                e.windup = 0.32f
                                e.windupDirX = ux
                                e.windupDirY = uy
                                e.attackTimer = if (e.isBoss) 1.0f else 1.25f
                            }
                        }
                    }
                }
                else -> { // balik ke sarang
                    val hx = e.homeX - e.x
                    val hy = e.homeY - e.y
                    val hd = sqrt(hx * hx + hy * hy)
                    if (hd < 8f) {
                        e.ai = 0
                    } else {
                        val ux = hx / hd
                        val uy = hy / hd
                        val sp = e.type.speed * 0.7f
                        val nx = e.x + ux * sp * dt
                        val ny = e.y + uy * sp * dt
                        if (s.walkable(nx, ny, e.type.radius * 0.45f)) {
                            e.x = nx
                            e.y = ny
                        } else {
                            e.ai = 0
                        }
                    }
                    if (dist < e.type.aggro) e.ai = 1
                }
            }
        }

        // ---------------- Efek visual ----------------
        var j = 0
        while (j < s.particles.size) {
            val pa = s.particles[j]
            pa.life -= dt
            pa.x += pa.vx * dt
            pa.y += pa.vy * dt
            pa.vx *= max(0f, 1f - 3f * dt)
            pa.vy *= max(0f, 1f - 3f * dt)
            if (pa.life <= 0f) s.particles.removeAt(j) else j++
        }
        val maxP = GameSettings.maxParticles()
        while (s.particles.size > maxP) s.particles.removeAt(0)

        j = 0
        while (j < s.texts.size) {
            val t = s.texts[j]
            t.life -= dt
            t.y -= 26f * dt
            if (t.life <= 0f) s.texts.removeAt(j) else j++
        }
        j = 0
        while (j < s.slashes.size) {
            val sl = s.slashes[j]
            sl.life -= dt
            if (sl.life <= 0f) s.slashes.removeAt(j) else j++
        }
        if (s.shake > 0f) s.shake -= dt
    }
}
