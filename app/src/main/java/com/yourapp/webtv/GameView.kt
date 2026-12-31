package com.yourapp.webtv

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * GameView: custom View untuk seluruh game (game loop, input, render semua layar).
 * Tanpa library eksternal: cuma Canvas + Paint.
 */
class GameView(context: Context) : View(context) {

    companion object {
        const val SCR_TITLE = 0
        const val SCR_ROLE = 1
        const val SCR_SETTINGS = 2
        const val SCR_PLAY = 3
        const val SCR_PAUSE = 4
        const val SCR_SHOP = 5
        const val SCR_FISH = 6
        const val SCR_DEAD = 7
        const val SCR_TIER = 8

        private const val B_NEW = 10
        private const val B_CONTINUE = 11
        private const val B_SETTINGS = 12
        private const val B_BACK = 13
        private const val B_Q0 = 20
        private const val B_Q1 = 21
        private const val B_Q2 = 22
        private const val B_FPS30 = 23
        private const val B_FPS60 = 24
        private const val B_ROLE0 = 30
        private const val B_START = 40
        private const val B_PAUSE = 41
        private const val B_RESUME = 42
        private const val B_SAVE = 43
        private const val B_TITLE = 44
        private const val B_SETTINGS_FROM_PAUSE = 45
        private const val B_RESPAWN = 46
        private const val B_SHOP_CLOSE = 47
        private const val B_TAB = 50
        private const val B_ROD = 60
        private const val B_SELLFISH = 70
        private const val B_SELLALL = 90
        private const val B_POTION = 91
        private const val B_WEAPON = 92
        private const val B_ARMOR = 93
        private const val B_TIER_SCREEN = 94
        private const val B_TIER_BUY = 95
        private const val B_TIER_BACK = 96
    }

    private class Hit(val id: Int, val l: Float, val t: Float, val r: Float, val b: Float)

    val state = GameState(context)

    private var screen = SCR_TITLE
    private var prevScreen = SCR_TITLE
    private var roleSel = Role.PALADIN.id
    private var shopTab = 0
    private var shopNpcName = "Toko"
    private var fishing: FishingSession? = null
    private var fishingApplied = false
    private var uiMsg = ""
    private var uiMsgTimer = 0f

    // ukuran & layout
    private var density = 2f
    private var W = 0f
    private var H = 0f
    private var joyCx = 0f
    private var joyCy = 0f
    private var joyR = 0f
    private var btnAx = 0f
    private var btnAy = 0f
    private var btnAr = 0f
    private var btnBx = 0f
    private var btnBy = 0f
    private var btnBr = 0f
    private var btnCx = 0f
    private var btnCy = 0f
    private var btnCr = 0f
    private var btnPx = 0f
    private var btnPy = 0f
    private var btnPr = 0f

    // input
    private var joyId = -1
    private var joyX = 0f
    private var joyY = 0f
    private var tapId = -1
    private var tapX = 0f
    private var tapY = 0f
    private var tapMoved = false
    private var camId = -1
    private var camX = 0f
    private var camY = 0f

    /** true kalau layar saat ini butuh render 3D di belakang HUD (overlay transparan). */
    val isGlActive: Boolean get() = screen == SCR_PLAY || screen == SCR_PAUSE || screen == SCR_DEAD

    // gambar
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val hits = ArrayList<Hit>()

    init {
        GameSettings.load(context)
        isFocusable = true
        // Paksa lanskap walau Activity pemanggil tidak mengatur orientasi
        // (mis. MainActivity bawaan Sketchware). Kalau Manifest sudah mengunci
        // landscape, baris ini cuma memastikan sekali lagi.
        val act = context as? Activity
        if (act != null && act.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    /** true kalau layar lanskap (lebar lebih besar dari tinggi). */
    private val isLandscape: Boolean
        get() = W > H * 1.05f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        W = w.toFloat()
        H = h.toFloat()
        density = resources.displayMetrics.density
        val d = density
        joyR = 62f * d
        joyCx = joyR + 24f * d
        joyCy = H - joyR - 30f * d
        btnAr = 34f * d
        btnAx = W - btnAr - 14f * d
        btnAy = H - btnAr - 46f * d
        btnBr = 27f * d
        btnBx = W - btnBr - 78f * d
        btnBy = H - btnBr - 58f * d
        btnCr = 27f * d
        btnCx = W - btnCr - 16f * d
        btnCy = H - btnCr - 126f * d
        btnPr = 22f * d
        btnPx = W - btnPr - 120f * d
        btnPy = H - btnPr - 12f * d
    }

    // ================= GAME LOOP =================
    private var lastFrameNanos = 0L

    private val frameRunnable = object : Runnable {
        override fun run() {
            val now = System.nanoTime()
            val elapsed = now - lastFrameNanos
            if (lastFrameNanos == 0L || elapsed >= GameSettings.targetNanos()) {
                var dt = (now - lastFrameNanos) / 1000000000f
                if (lastFrameNanos == 0L) dt = 0f
                dt = dt.coerceIn(0f, 0.10f)
                lastFrameNanos = now
                update(dt)
                invalidate()
            }
            postOnAnimation(this)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrameNanos = 0L
        postOnAnimation(frameRunnable)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(frameRunnable)
        if (screen == SCR_PLAY || screen == SCR_PAUSE || screen == SCR_TIER) state.save()
    }

    private fun update(dt: Float) {
        if (uiMsgTimer > 0f) {
            uiMsgTimer -= dt
            if (uiMsgTimer <= 0f) uiMsg = ""
        }
        when (screen) {
            SCR_PLAY -> {
                // joystick bebas 8 arah, arah gerak relatif terhadap kamera 3D
                val yaw = Cam3D.yaw
                val wx = cos(yaw) * joyX + sin(yaw) * joyY
                val wy = -sin(yaw) * joyX + cos(yaw) * joyY
                state.update(dt, wx, wy)
                if (state.dead) {
                    screen = SCR_DEAD
                    joyBatal()
                    state.save()
                }
            }
            SCR_FISH -> {
                val f = fishing
                if (f == null) {
                    screen = SCR_PLAY
                    return
                }
                f.update(dt)
                if (f.result == FishingSession.RESULT_CAUGHT && !fishingApplied) {
                    fishingApplied = true
                    val fish = f.caught
                    if (fish != null) {
                        state.player.addFish(fish.id, 1)
                        state.save()
                        showUi("Dapat ${fish.name} (${FishCatalog.RARITY_NAME[fish.rarity]}) senilai ${fish.price} G!")
                    }
                }
                if (f.finished) {
                    screen = SCR_PLAY
                    fishing = null
                    joyBatal()
                }
            }
        }
    }

    private fun showUi(s: String) {
        uiMsg = s
        uiMsgTimer = 2.4f
    }

    private fun joyBatal() {
        joyId = -1
        joyX = 0f
        joyY = 0f
    }

    private fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        return sqrt(dx * dx + dy * dy)
    }

    // ================= INPUT =================
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x
                val y = event.y
                tapId = event.getPointerId(0)
                tapX = x
                tapY = y
                tapMoved = false
                if (screen == SCR_PLAY) {
                    if (tryActionButtons(x, y)) return true
                    if (x < W * 0.55f && y > H * 0.42f) {
                        joyId = event.getPointerId(0)
                        updateJoy(x, y)
                        return true
                    }
                    if (x >= W * 0.55f) {
                        // geser di sisi kanan = putar kamera 3D
                        camId = event.getPointerId(0)
                        camX = x
                        camY = y
                        return true
                    }
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val x = event.getX(idx)
                val y = event.getY(idx)
                if (screen == SCR_PLAY) {
                    if (tryActionButtons(x, y)) return true
                    if (joyId < 0 && x < W * 0.55f && y > H * 0.42f) {
                        joyId = event.getPointerId(idx)
                        updateJoy(x, y)
                    } else if (camId < 0 && x >= W * 0.55f) {
                        camId = event.getPointerId(idx)
                        camX = x
                        camY = y
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (joyId >= 0) {
                    val ji = event.findPointerIndex(joyId)
                    if (ji >= 0) updateJoy(event.getX(ji), event.getY(ji))
                }
                if (camId >= 0) {
                    val ci = event.findPointerIndex(camId)
                    if (ci >= 0) {
                        val nx = event.getX(ci)
                        val ny = event.getY(ci)
                        Cam3D.yaw -= (nx - camX) * 0.009f
                        Cam3D.pitch = (Cam3D.pitch + (ny - camY) * 0.004f).coerceIn(0.32f, 1.15f)
                        camX = nx
                        camY = ny
                    }
                }
                if (tapId >= 0) {
                    val ti = event.findPointerIndex(tapId)
                    if (ti >= 0 && dist(event.getX(ti), event.getY(ti), tapX, tapY) > 22f * density) tapMoved = true
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                val idx = event.actionIndex
                val id = event.getPointerId(idx)
                if (id == joyId) {
                    joyId = -1
                    joyX = 0f
                    joyY = 0f
                }
                if (id == camId) camId = -1
                if (id == tapId) {
                    if (!tapMoved) onTapUp(event.getX(idx), event.getY(idx))
                    tapId = -1
                }
            }
        }
        return true
    }

    private fun updateJoy(x: Float, y: Float) {
        var dx = (x - joyCx) / joyR
        var dy = (y - joyCy) / joyR
        val m = sqrt(dx * dx + dy * dy)
        if (m > 1f) {
            dx /= m
            dy /= m
        }
        joyX = dx
        joyY = dy
    }

    private fun tryActionButtons(x: Float, y: Float): Boolean {
        val slop = 10f * density
        if (dist(x, y, btnAx, btnAy) <= btnAr + slop) {
            Battle.playerAttack(state)
            return true
        }
        if (dist(x, y, btnBx, btnBy) <= btnBr + slop) {
            Battle.playerSkill(state)
            return true
        }
        if (dist(x, y, btnCx, btnCy) <= btnCr + slop) {
            doInteract()
            return true
        }
        if (dist(x, y, btnPx, btnPy) <= btnPr + slop) {
            if (!state.player.usePotion()) state.showMessage("Potion habis / HP sudah penuh", 1.5f)
            return true
        }
        return false
    }

    private fun doInteract() {
        when (state.interact()) {
            Interact.SHOP -> {
                val npc = state.nearestNpc()
                shopNpcName = npc?.name ?: "Toko"
                shopTab = when (npc?.kind) {
                    NpcKind.ROD -> 0
                    NpcKind.FISH -> 1
                    NpcKind.SMITH -> 3
                    else -> 0
                }
                joyBatal()
                screen = SCR_SHOP
            }
            Interact.FISH -> startFishing()
            Interact.CHEST -> {
                val c = state.nearestChest()
                if (c != null) state.openChest(c)
            }
            Interact.ELDER -> {
                state.showMessage("Kepala Desa: Mancing di kolam atau danau (dekat air). Kalahkan Raja Iblis Abadi buat Kunci Peti, buka Peti Berkilau buat pusaka 0,01%. Upgrade tier di menu Jeda!", 5f)
            }
            else -> state.showMessage("Ga ada yang bisa diajak interaksi di sini", 1.2f)
        }
    }

    private fun startFishing() {
        val p = state.player
        fishing = FishingSession(p.currentRod, state.fishingDockBonus())
        fishingApplied = false
        joyBatal()
        screen = SCR_FISH
    }

    // ================= RENDER =================
    override fun onDraw(canvas: Canvas) {
        hits.clear()
        when (screen) {
            SCR_TITLE -> drawTitle(canvas)
            SCR_ROLE -> drawRoleSelect(canvas)
            SCR_SETTINGS -> drawSettings(canvas)
            SCR_PLAY -> {
                // Dunia 3D digambar oleh GLSurfaceView di belakang; di sini cuma HUD transparan.
                drawHud(canvas)
                drawControls(canvas)
            }
            SCR_PAUSE -> {
                drawHud(canvas)
                drawPause(canvas)
            }
            SCR_SHOP -> drawShop(canvas)
            SCR_FISH -> drawFishing(canvas)
            SCR_TIER -> drawTier(canvas)
            SCR_DEAD -> {
                drawHud(canvas)
                drawDead(canvas)
            }
        }
        if (uiMsgTimer > 0f && uiMsg.isNotEmpty()) drawToast(canvas, uiMsg)
    }

    // ---- helper gambar ----
    private fun rect(c: Canvas, l: Float, t: Float, r: Float, b: Float, color: Int) {
        fill.color = color
        c.drawRect(l, t, r, b, fill)
    }

    private fun rrect(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, color: Int) {
        fill.color = color
        c.drawRoundRect(RectF(l, t, r, b), rad, rad, fill)
    }

    private fun circ(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill.color = color
        c.drawCircle(x, y, r, fill)
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.CENTER) {
        tp.textSize = size
        tp.color = color
        tp.textAlign = align
        c.drawText(s, x, y, tp)
    }

    private fun wrap(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, maxW: Float, lineH: Float): Float {
        tp.textSize = size
        tp.color = color
        tp.textAlign = Paint.Align.LEFT
        val words = s.split(" ")
        var line = ""
        var yy = y
        for (w in words) {
            val tryLine = if (line.isEmpty()) w else "$line $w"
            if (tp.measureText(tryLine) > maxW && line.isNotEmpty()) {
                c.drawText(line, x, yy, tp)
                yy += lineH
                line = w
            } else {
                line = tryLine
            }
        }
        if (line.isNotEmpty()) {
            c.drawText(line, x, yy, tp)
            yy += lineH
        }
        return yy
    }

    private fun button(c: Canvas, id: Int, l: Float, t: Float, r: Float, b: Float, label: String, color: Int = 0xFF2E4A62.toInt(), fs: Float = 13f) {
        rrect(c, l, t, r, b, 8f * density, color)
        stroke.color = 0x99A0B4C0.toInt()
        stroke.strokeWidth = 1.5f * density
        c.drawRoundRect(RectF(l, t, r, b), 8f * density, 8f * density, stroke)
        text(c, label, (l + r) / 2f, (t + b) / 2f + fs * density * 0.36f, fs * density, Color.WHITE)
        hits.add(Hit(id, l, t, r, b))
    }

    private fun banner(c: Canvas, s: String, x: Float, y: Float) {
        val d = density
        tp.textSize = 10.5f * d
        tp.textAlign = Paint.Align.CENTER
        val tw = tp.measureText(s) + 20f * d
        rrect(c, x - tw / 2f, y - 13f * d, x + tw / 2f, y + 8f * d, 8f * d, 0xCC0F1B26.toInt())
        text(c, s, x, y, 10.5f * d, 0xFFFFF59D.toInt())
    }

    private fun bar(c: Canvas, x: Float, y: Float, w: Float, h: Float, frac: Float, fg: Int, bg: Int) {
        rrect(c, x, y, x + w, y + h, h / 2f, bg)
        val fw = w * frac.coerceIn(0f, 1f)
        if (fw > 1f) rrect(c, x, y, x + fw, y + h, h / 2f, fg)
    }

    private fun mixColor(c1: Int, c2: Int, f: Float): Int {
        val r = (Color.red(c1) * (1f - f) + Color.red(c2) * f).toInt()
        val g = (Color.green(c1) * (1f - f) + Color.green(c2) * f).toInt()
        val b = (Color.blue(c1) * (1f - f) + Color.blue(c2) * f).toInt()
        return Color.rgb(r, g, b)
    }

    // ---- layar judul ----
    private fun drawTitle(c: Canvas) {
        if (isLandscape) {
            drawTitleLandscape(c)
            return
        }

        val d = density
        rect(c, 0f, 0f, W, H, 0xFF16243B.toInt())
        circ(c, W * 0.8f, H * 0.15f, H * 0.06f, 0xFFF5E6A8.toInt())
        fill.color = 0xFF1D3B2F.toInt()
        c.drawOval(RectF(-W * 0.3f, H * 0.5f, W * 0.6f, H * 0.76f), fill)
        fill.color = 0xFF25503E.toInt()
        c.drawOval(RectF(W * 0.4f, H * 0.46f, W * 1.4f, H * 0.74f), fill)
        rect(c, 0f, H * 0.68f, W, H * 0.80f, 0xFF2E86C9.toInt())
        rect(c, 0f, H * 0.80f, W, H, 0xFF1D3B2F.toInt())
        for (i in 0 until 4) {
            val bx = W * (0.12f + i * 0.24f)
            rect(c, bx, H * 0.755f, bx + W * 0.07f, H * 0.80f, 0xFF8D6E63.toInt())
            rrect(c, bx - W * 0.02f, H * 0.738f, bx + W * 0.09f, H * 0.762f, 4f * d, 0xFF6D4C41.toInt())
        }
        text(c, "RPG FANTASI", W / 2f, H * 0.24f, 34f * d, 0xFFFFE082.toInt())
        text(c, "Alchemy  •  Paladin  •  Archer", W / 2f, H * 0.30f, 14f * d, 0xFFB0BEC5.toInt())
        text(c, "Mancing, dungeon, monster, dan harta", W / 2f, H * 0.345f, 12f * d, 0xFF90A4AE.toInt())
        val bw = min(W * 0.74f, 300f * d)
        val bh = 46f * d
        val x0 = (W - bw) / 2f
        var y = H * 0.43f
        button(c, B_NEW, x0, y, x0 + bw, y + bh, "GAME BARU", 0xFF2E7D32.toInt())
        y += bh + 12f * d
        if (state.hasSave()) {
            button(c, B_CONTINUE, x0, y, x0 + bw, y + bh, "LANJUTKAN", 0xFF1565C0.toInt())
            y += bh + 12f * d
        }
        button(c, B_SETTINGS, x0, y, x0 + bw, y + bh, "PENGATURAN", 0xFF455A64.toInt())
        text(c, "Grafik: ${GameSettings.qualityLabel()}   •   FPS: ${GameSettings.fps}", W / 2f, H * 0.93f, 11f * d, 0xFF78909C.toInt())
    }

    // ---- pilih role ----
    private fun drawRoleSelect(c: Canvas) {
        if (isLandscape) {
            drawRoleSelectLandscape(c)
            return
        }

        val d = density
        rect(c, 0f, 0f, W, H, 0xFF141E2B.toInt())
        text(c, "PILIH ROLE", W / 2f, H * 0.07f, 20f * d, 0xFFFFE082.toInt())
        button(c, B_BACK, 10f * d, H * 0.045f, 82f * d, H * 0.045f + 28f * d, "< Kembali", 0xFF455A64.toInt(), 10f)
        val roles = Role.values()
        val top = H * 0.115f
        val bottomReserve = 84f * d
        val gap = 10f * d
        val chh = ((H - top - bottomReserve) - gap * 2f) / 3f
        for (i in roles.indices) {
            val role = roles[i]
            val sel = roleSel == role.id
            val l = 14f * d
            val r = W - 14f * d
            val t = top + i * (chh + gap)
            rrect(c, l, t, r, t + chh, 12f * d, if (sel) 0xFF29435C.toInt() else 0xFF1D2A3A.toInt())
            stroke.color = if (sel) role.accentColor else 0xFF2A3B4D.toInt()
            stroke.strokeWidth = if (sel) 3f * d else 1.5f * d
            c.drawRoundRect(RectF(l, t, r, t + chh), 12f * d, 12f * d, stroke)
            circ(c, l + 36f * d, t + chh * 0.30f, 17f * d, role.bodyColor)
            stroke.color = role.accentColor
            c.drawCircle(l + 36f * d, t + chh * 0.30f, 17f * d, stroke)
            text(c, role.title, l + 62f * d, t + 26f * d, 15f * d, role.accentColor, Paint.Align.LEFT)
            wrap(c, role.tagline, l + 62f * d, t + 46f * d, 11f * d, 0xFFB0BEC5.toInt(), r - l - 74f * d, 14f * d)
            text(c, "HP ${role.baseHp}  MP ${role.baseMp}  ATK ${role.baseAtk}  DEF ${role.baseDef}  SPD ${role.speed.toInt()}", l + 12f * d, t + chh - 10f * d, 10f * d, 0xFFB0BEC5.toInt(), Paint.Align.LEFT)
            if (sel) text(c, "DIPILIH", r - 14f * d, t + 26f * d, 10f * d, 0xFFFFE082.toInt(), Paint.Align.RIGHT)
            hits.add(Hit(B_ROLE0 + role.id, l, t, r, t + chh))
        }
        val bw = min(W * 0.74f, 300f * d)
        val bh = 46f * d
        val x0 = (W - bw) / 2f
        val y = H - bottomReserve + 20f * d
        button(c, B_START, x0, y, x0 + bw, y + bh, "MULAI PETUALANGAN", 0xFF2E7D32.toInt())
    }

    // ---- pengaturan grafik & fps ----
    private fun drawSettings(c: Canvas) {
        if (isLandscape) {
            drawSettingsLandscape(c)
            return
        }

        val d = density
        rect(c, 0f, 0f, W, H, 0xFF141E2B.toInt())
        text(c, "PENGATURAN", W / 2f, H * 0.09f, 24f * d, 0xFFFFE082.toInt())
        val m = 16f * d
        val gap = 8f * d
        text(c, "GRAFIS (QUALITY)", m, H * 0.19f, 12f * d, 0xFFB0BEC5.toInt(), Paint.Align.LEFT)
        val bw = (W - m * 2f - gap * 2f) / 3f
        val labels = arrayOf("LOW", "MEDIUM", "HIGH")
        for (i in 0 until 3) {
            val l = m + i * (bw + gap)
            val sel = GameSettings.quality == i
            button(c, B_Q0 + i, l, H * 0.22f, l + bw, H * 0.22f + 44f * d, labels[i], if (sel) 0xFF2E7D32.toInt() else 0xFF455A64.toInt())
        }
        val desc = when (GameSettings.quality) {
            GameSettings.Q_LOW -> "3D ringan: tanpa bayangan, tanpa bloom/god ray, rumput tipis, jarak pandang 22 tile, partikel minim, tanpa minimap. Paling aman buat Galaxy A02s."
            GameSettings.Q_MED -> "3D sedang: bayangan 512, bloom, air berombak, rumput sedang, jarak 34 tile, minimap. Render 72% resolusi biar tetap kencang."
            else -> "3D penuh: bayangan 1024 (PCF), bloom + god rays matahari, rumput penuh, jarak 48 tile, partikel banyak, detail penuh."
        }
        wrap(c, desc, m, H * 0.265f, 11f * d, 0xFFB0BEC5.toInt(), W - m * 2f, 15f * d)
        text(c, "FPS (FRAME RATE)", m, H * 0.42f, 12f * d, 0xFFB0BEC5.toInt(), Paint.Align.LEFT)
        val bw2 = (W - m * 2f - gap) / 2f
        button(c, B_FPS30, m, H * 0.45f, m + bw2, H * 0.45f + 44f * d, "30 FPS", if (GameSettings.fps == 30) 0xFF2E7D32.toInt() else 0xFF455A64.toInt())
        button(c, B_FPS60, m + bw2 + gap, H * 0.45f, W - m, H * 0.45f + 44f * d, "60 FPS", if (GameSettings.fps == 60) 0xFF2E7D32.toInt() else 0xFF455A64.toInt())
        wrap(c, "30 FPS disarankan untuk HP hemat (Galaxy A02s). 60 FPS lebih mulus tapi lebih boros baterai.", m, H * 0.50f, 11f * d, 0xFFB0BEC5.toInt(), W - m * 2f, 15f * d)
        text(c, "Partikel maks: ${GameSettings.maxParticles()}", m, H * 0.575f, 11f * d, 0xFF78909C.toInt(), Paint.Align.LEFT)
        val bh = 46f * d
        button(c, B_BACK, m, H - bh - 28f * d, W - m, H - 28f * d, "KEMBALI", 0xFF455A64.toInt())
    }

    // ---- layar tier & pusaka (dibuka dari menu Jeda) ----
    private fun drawTier(c: Canvas) {
        val d = density
        val p = state.player
        rect(c, 0f, 0f, W, H, 0xFF101C28.toInt())
        val m = 12f * d
        text(c, "TIER & PUSAKA", W / 2f, 24f * d, 17f * d, 0xFFFFE082.toInt())
        text(c, "${p.role.title}  •  Tier aktif: ${p.tier.title}  •  Gold: ${p.gold}", W / 2f, 41f * d, 10f * d, 0xFFB0BEC5.toInt())
        val top = 50f * d
        val hasBottom = H - top
        val panelH = min(56f * d, hasBottom * 0.19f)
        val buyH = 38f * d
        val rowGap = 4f * d
        val rowH = (hasBottom - panelH - buyH - 10f * d - 20f * d - rowGap * 4f - 6f * d) / 4f
        for (i in 0 until 4) {
            val t = Tier.byId(i)
            val owned = p.tiers[p.role.id] >= i
            val active = p.tier.id == i
            val l = m
            val r = W - m
            val y = top + i * (rowH + rowGap)
            rrect(c, l, y, r, y + rowH, 8f * d, if (active) 0xFF2B4A33.toInt() else if (owned) 0xFF22344A.toInt() else 0xFF1A2634.toInt())
            text(c, "${i + 1}. ${t.title}", l + 10f * d, y + 16f * d, 11.5f * d, if (active) 0xFFB9F6CA.toInt() else if (owned) 0xFFB2EBF2.toInt() else 0xFF90A4AE.toInt(), Paint.Align.LEFT)
            text(c, t.desc, l + 10f * d, y + 31f * d, 8.4f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
            text(c, "HP x${t.hpMul}  ATK x${t.atkMul}  DEF x${t.defMul}  MP x${t.mpMul}", l + 10f * d, y + 43f * d, 8.2f * d, 0xFF78909C.toInt(), Paint.Align.LEFT)
            val status = if (active) "DIPAKAI" else if (owned) "MILIK" else "${t.price} G"
            text(c, status, r - 10f * d, y + rowH * 0.66f, 11f * d, if (active) 0xFFB9F6CA.toInt() else if (owned) 0xFF80DEEA.toInt() else 0xFFFFD54F.toInt(), Paint.Align.RIGHT)
        }
        val py = top + 4f * (rowH + rowGap) + 2f * d
        rrect(c, m, py, W - m, py + panelH, 8f * d, if (p.hasSpecial) 0xFF3A2F12.toInt() else 0xFF1A2634.toInt())
        if (p.hasSpecial) {
            text(c, "PUSAKA: ${Specials.nameOf(p.role)}", m + 10f * d, py + 15f * d, 11f * d, Specials.colorOf(p.role), Paint.Align.LEFT)
            wrap(c, Specials.descOf(p.role), m + 10f * d, py + 27f * d, 8.4f * d, 0xFFE0E0E0.toInt(), W - m * 2f - 20f * d, 10.5f * d)
        } else {
            text(c, "PUSAKA: ??? (${Specials.nameOf(p.role)})", m + 10f * d, py + 15f * d, 11f * d, 0xFFFFAB91.toInt(), Paint.Align.LEFT)
            wrap(c, "Keluar dari Peti Berkilau dengan peluang 0,01%. Kunci peti drop dari Raja Iblis Abadi.", m + 10f * d, py + 27f * d, 8.4f * d, 0xFF90A4AE.toInt(), W - m * 2f - 20f * d, 10.5f * d)
        }
        val by = H - buyH - 9f * d
        val next = p.nextTier()
        val backW = 110f * d
        val buyR = W - m - backW - 8f * d
        button(c, B_TIER_BACK, W - m - backW, by, W - m, by + buyH, "KEMBALI", 0xFF455A64.toInt(), 11f)
        if (next != null) {
            val afford = p.gold >= next.price
            button(c, B_TIER_BUY, m, by, buyR, by + buyH,
                if (afford) "BELI TIER ${next.title} — ${next.price} G" else "${next.title} butuh ${next.price} G (gold kurang)",
                if (afford) 0xFF2E7D32.toInt() else 0xFF455A64.toInt(), 11f)
        } else {
            rrect(c, m, by, buyR, by + buyH, 10f * d, 0xFF264A33.toInt())
            text(c, "TIER MASTER TERCAPAI — TERTINGGI", (m + buyR) / 2f, by + 24f * d, 11f * d, 0xFFB9F6CA.toInt())
        }
    }

    // ---- dunia (tiles + entity) ----
    private var w2dCamX = 0f
    private var w2dCamY = 0f

    private fun drawWorld(c: Canvas) {
        val ts = WorldMap.TILE
        val p = state.player
        val maxCamX = (state.tileW() * ts - W).coerceAtLeast(0f)
        val maxCamY = (state.tileH() * ts - H).coerceAtLeast(0f)
        var cx = (p.x - W / 2f).coerceIn(0f, maxCamX)
        var cy = (p.y - H / 2f).coerceIn(0f, maxCamY)
        if (state.shake > 0f) {
            cx += sin(state.time * 90f) * state.shake * 14f
            cy += cos(state.time * 117f) * state.shake * 14f
        }
        w2dCamX = cx
        w2dCamY = cy
        val x0 = (cx / ts).toInt().coerceAtLeast(0)
        val y0 = (cy / ts).toInt().coerceAtLeast(0)
        val x1 = ((cx + W) / ts).toInt().coerceAtMost(state.tileW() - 1)
        val y1 = ((cy + H) / ts).toInt().coerceAtMost(state.tileH() - 1)
        for (ty in y0..y1) {
            for (tx in x0..x1) {
                drawTile(c, state.tileAt(tx, ty), tx * ts - cx, ty * ts - cy, ts, tx, ty)
            }
        }
        for (n in state.npcs) drawNpc(c, n)
        for (e in state.enemies) {
            if (e.alive) drawEnemy(c, e)
        }
        drawProjectiles(c)
        drawPlayer(c)
        drawSlashes(c)
        drawParticles(c)
        drawDamageTexts(c)
        if (state.dead) rect(c, 0f, 0f, W, H, 0xAA2B0000.toInt())
        if (GameSettings.drawFogVignette()) {
            // vignette sederhana: 3 lapis bingkai gelap transparan
            stroke.color = 0x33000000
            stroke.strokeWidth = 26f * density
            c.drawRect(0f, 0f, W, H, stroke)
            stroke.color = 0x22000000
            stroke.strokeWidth = 56f * density
            c.drawRect(0f, 0f, W, H, stroke)
        }
    }

    private fun tileColor(t: Int, tx: Int, ty: Int): Int = when (t) {
        Tiles.GRASS -> 0xFF5FA84F.toInt()
        Tiles.PATH -> 0xFFB99A6B.toInt()
        Tiles.WATER -> if (GameSettings.waterAnimated()) {
            val f = sin(state.time * 2.2f + tx * 0.6f + ty * 0.35f) * 0.5f + 0.5f
            mixColor(0xFF2A7BB8.toInt(), 0xFF3E9AD6.toInt(), f)
        } else 0xFF2E86C9.toInt()
        Tiles.SAND -> 0xFFE3CC93.toInt()
        Tiles.RICE -> if ((ty and 1) == 0) 0xFF8DC44A.toInt() else 0xFF7EB53C.toInt()
        Tiles.FOREST -> 0xFF2F6B3A.toInt()
        Tiles.TREE -> 0xFF35723F.toInt()
        Tiles.WALL -> 0xFF8D6E63.toInt()
        Tiles.STONE -> 0xFF7F8A92.toInt()
        Tiles.DUNGEON_WALL -> 0xFF2B303B.toInt()
        Tiles.BRIDGE -> 0xFFA1743B.toInt()
        Tiles.DOCK -> 0xFFB88746.toInt()
        Tiles.PORTAL -> 0xFF4A3A7A.toInt()
        Tiles.ROCK -> 0xFF64686B.toInt()
        Tiles.FLOWER -> 0xFF67B055.toInt()
        Tiles.TOWN -> 0xFFCDBB93.toInt()
        Tiles.STAIRS_UP -> 0xFF9AA3AA.toInt()
        else -> 0xFF5FA84F.toInt()
    }

    private fun drawTile(c: Canvas, t: Int, sx: Float, sy: Float, ts: Float, tx: Int, ty: Int) {
        rect(c, sx, sy, sx + ts + 0.5f, sy + ts + 0.5f, tileColor(t, tx, ty))
        val hash = (tx * 31 + ty * 17) and 255
        if (GameSettings.drawTileDetail()) {
            when (t) {
                Tiles.GRASS -> if (hash % 7 == 0) rect(c, sx + ts * 0.3f, sy + ts * 0.55f, sx + ts * 0.42f, sy + ts * 0.68f, 0xFF4E9443.toInt())
                Tiles.RICE -> {
                    rect(c, sx + ts * 0.2f, sy + ts * 0.25f, sx + ts * 0.26f, sy + ts * 0.75f, 0xFF6DA83E.toInt())
                    rect(c, sx + ts * 0.6f, sy + ts * 0.25f, sx + ts * 0.66f, sy + ts * 0.75f, 0xFF6DA83E.toInt())
                }
                Tiles.WATER -> {
                    stroke.color = 0x55FFFFFF
                    stroke.strokeWidth = 1.5f
                    c.drawLine(sx + ts * 0.15f, sy + ts * 0.35f, sx + ts * 0.55f, sy + ts * 0.35f, stroke)
                    if (hash % 3 == 0) c.drawLine(sx + ts * 0.45f, sy + ts * 0.7f, sx + ts * 0.85f, sy + ts * 0.7f, stroke)
                }
                Tiles.SAND -> if (hash % 5 == 0) circ(c, sx + ts * 0.5f, sy + ts * 0.5f, 1.6f, 0xFFC9AE74.toInt())
                Tiles.FOREST -> {
                    circ(c, sx + ts * 0.3f, sy + ts * 0.6f, ts * 0.16f, 0xFF234F2D.toInt())
                    circ(c, sx + ts * 0.7f, sy + ts * 0.3f, ts * 0.14f, 0xFF27582F.toInt())
                }
                Tiles.DUNGEON_WALL -> {
                    stroke.color = 0xFF1C2029.toInt()
                    stroke.strokeWidth = 2f
                    c.drawLine(sx, sy + ts * 0.5f, sx + ts, sy + ts * 0.5f, stroke)
                }
                Tiles.STONE -> {
                    stroke.color = 0x33000000
                    stroke.strokeWidth = 1.5f
                    c.drawRect(sx, sy, sx + ts, sy + ts, stroke)
                }
                Tiles.TOWN -> if (hash % 6 == 0) circ(c, sx + ts * 0.4f, sy + ts * 0.4f, 1.6f, 0x55000000)
                Tiles.STAIRS_UP -> {
                    stroke.color = 0x66000000
                    stroke.strokeWidth = 1.5f
                    for (k in 1..3) c.drawLine(sx, sy + ts * k / 4f, sx + ts, sy + ts * k / 4f, stroke)
                }
            }
        }
        when (t) {
            Tiles.TREE -> {
                rect(c, sx + ts * 0.43f, sy + ts * 0.55f, sx + ts * 0.57f, sy + ts * 0.95f, 0xFF5D4037.toInt())
                circ(c, sx + ts * 0.5f, sy + ts * 0.42f, ts * 0.40f, 0xFF1B5E20.toInt())
                circ(c, sx + ts * 0.42f, sy + ts * 0.34f, ts * 0.24f, 0xFF2E7D32.toInt())
            }
            Tiles.ROCK -> {
                circ(c, sx + ts * 0.5f, sy + ts * 0.55f, ts * 0.34f, 0xFF757575.toInt())
                circ(c, sx + ts * 0.4f, sy + ts * 0.42f, ts * 0.14f, 0xFF9E9E9E.toInt())
            }
            Tiles.WALL -> {
                rect(c, sx, sy, sx + ts, sy + ts * 0.42f, 0xFF6D4C41.toInt())
                rect(c, sx + ts * 0.16f, sy + ts * 0.42f, sx + ts * 0.36f, sy + ts * 0.66f, 0xFF3E2723.toInt())
                rect(c, sx + ts * 0.64f, sy + ts * 0.42f, sx + ts * 0.84f, sy + ts * 0.66f, 0xFF3E2723.toInt())
            }
            Tiles.BRIDGE -> {
                stroke.color = 0x553E2723
                stroke.strokeWidth = 2f
                for (k in 1..3) c.drawLine(sx + ts * k / 4f, sy, sx + ts * k / 4f, sy + ts, stroke)
            }
            Tiles.DOCK -> {
                rect(c, sx, sy, sx + ts, sy + ts * 0.20f, 0xFF7A5A2E.toInt())
                rect(c, sx, sy + ts * 0.80f, sx + ts, sy + ts, 0xFF7A5A2E.toInt())
            }
            Tiles.PORTAL -> {
                val pulse = sin(state.time * 3f) * 3f
                circ(c, sx + ts * 0.5f, sy + ts * 0.5f, ts * 0.42f + pulse, 0xFF7E57C2.toInt())
                circ(c, sx + ts * 0.5f, sy + ts * 0.5f, ts * 0.30f + pulse, 0xFFB39DDB.toInt())
                circ(c, sx + ts * 0.5f, sy + ts * 0.5f, ts * 0.15f, 0xFFEDE7F6.toInt())
            }
            Tiles.STAIRS_UP -> {
                rect(c, sx + ts * 0.2f, sy + ts * 0.2f, sx + ts * 0.8f, sy + ts * 0.8f, 0xFF6F7880.toInt())
                rect(c, sx + ts * 0.32f, sy + ts * 0.32f, sx + ts * 0.68f, sy + ts * 0.68f, 0xFF565E66.toInt())
            }
            Tiles.FLOWER -> {
                circ(c, sx + ts * 0.35f, sy + ts * 0.5f, ts * 0.09f, 0xFFF48FB1.toInt())
                circ(c, sx + ts * 0.68f, sy + ts * 0.34f, ts * 0.08f, 0xFFFFF176.toInt())
            }
            Tiles.DUNGEON_WALL -> {
                rect(c, sx, sy, sx + ts, sy + ts * 0.12f, 0xFF3A404D.toInt())
            }
        }
    }

    private fun npcColor(n: Npc): Int = n.color

    private fun drawNpc(c: Canvas, n: Npc) {
        val sx = n.x - w2dCamX
        val sy = n.y - w2dCamY
        if (sx < -60f || sx > W + 60f || sy < -80f || sy > H + 80f) return
        val d = density
        if (GameSettings.drawShadows()) {
            fill.color = 0x55000000
            c.drawOval(RectF(sx - 12f, sy + 11f, sx + 12f, sy + 21f), fill)
        }
        val bob = sin(state.time * 3f + n.id) * 1.5f
        rrect(c, sx - 8f, sy - 4f + bob, sx + 8f, sy + 16f + bob, 4f, npcColor(n))
        circ(c, sx, sy - 12f + bob, 7.5f, 0xFFFFCC80.toInt())
        circ(c, sx - 2.5f, sy - 13f + bob, 1.3f, 0xFF263238.toInt())
        circ(c, sx + 2.5f, sy - 13f + bob, 1.3f, 0xFF263238.toInt())
        text(c, n.name, sx, sy - 26f + bob, 9.5f * d, 0xFFFFF59D.toInt())
    }

    private fun drawEnemy(c: Canvas, e: Enemy) {
        val sx = e.x - w2dCamX
        val sy = e.y - w2dCamY
        if (sx < -120f || sx > W + 120f || sy < -140f || sy > H + 100f) return
        val t = e.type
        val r = t.radius
        val body = if (e.hitFlash > 0f) 0xFFFFFFFF.toInt() else t.color
        val acc = t.accent
        val bob = sin(e.anim) * (r * 0.10f)
        val by = sy + bob
        if (GameSettings.drawShadows()) {
            fill.color = 0x55000000
            c.drawOval(RectF(sx - r * 0.85f, sy + r * 0.7f, sx + r * 0.85f, sy + r * 1.12f), fill)
        }
        when (t.shape) {
            EnemyShape.BLOB -> {
                circ(c, sx, by + r * 0.15f, r, body)
                circ(c, sx - r * 0.34f, by - r * 0.10f, r * 0.20f, 0xFFFFFFFF.toInt())
                circ(c, sx + r * 0.34f, by - r * 0.10f, r * 0.20f, 0xFFFFFFFF.toInt())
                circ(c, sx - r * 0.30f, by - r * 0.08f, r * 0.08f, 0xFF000000.toInt())
                circ(c, sx + r * 0.38f, by - r * 0.08f, r * 0.08f, 0xFF000000.toInt())
            }
            EnemyShape.HUMAN -> {
                rect(c, sx - r * 0.55f, by - r * 0.30f, sx + r * 0.55f, by + r * 1.0f, body)
                circ(c, sx, by - r * 0.68f, r * 0.46f, acc)
                circ(c, sx - r * 0.16f, by - r * 0.72f, r * 0.07f, 0xFF000000.toInt())
                circ(c, sx + r * 0.16f, by - r * 0.72f, r * 0.07f, 0xFF000000.toInt())
                val wx = sx + e.facing * r * 0.78f
                stroke.color = 0xFFCFD8DC.toInt()
                stroke.strokeWidth = (r * 0.12f).coerceAtLeast(2f)
                c.drawLine(wx, by - r * 0.2f, wx + e.facing * r * 0.25f, by - r * 1.15f, stroke)
                if (e.isBoss) {
                    rect(c, sx - r * 0.45f, by - r * 1.30f, sx + r * 0.45f, by - r * 1.12f, 0xFFFFD54F.toInt())
                }
            }
            EnemyShape.BEAST -> {
                fill.color = body
                c.drawOval(RectF(sx - r, by - r * 0.45f, sx + r, by + r * 0.78f), fill)
                val hx = sx + e.facing * r * 0.75f
                circ(c, hx, by - r * 0.35f, r * 0.44f, body)
                fill.color = acc
                c.drawRect(hx + e.facing * r * 0.10f - r * 0.10f, by - r * 0.05f, hx + e.facing * r * 0.10f + r * 0.10f, by + r * 0.35f, fill)
                circ(c, hx + e.facing * r * 0.12f, by - r * 0.50f, r * 0.08f, 0xFF000000.toInt())
                fill.color = acc
                c.drawOval(RectF(sx - e.facing * r * 1.15f - r * 0.2f, by - r * 0.45f, sx - e.facing * r * 1.15f + r * 0.2f, by - r * 0.05f), fill)
            }
            EnemyShape.BAT -> {
                fill.color = acc
                c.drawOval(RectF(sx - r * 1.35f, by - r * 0.25f, sx - r * 0.1f, by + r * 0.40f), fill)
                c.drawOval(RectF(sx + r * 0.1f, by - r * 0.25f, sx + r * 1.35f, by + r * 0.40f), fill)
                circ(c, sx, by, r * 0.55f, body)
                circ(c, sx - r * 0.20f, by - r * 0.10f, r * 0.09f, 0xFFFFEB3B.toInt())
                circ(c, sx + r * 0.20f, by - r * 0.10f, r * 0.09f, 0xFFFFEB3B.toInt())
            }
            EnemyShape.GOLEM -> {
                rect(c, sx - r * 1.15f, by - r * 0.30f, sx - r * 0.75f, by + r * 0.80f, body)
                rect(c, sx + r * 0.75f, by - r * 0.30f, sx + r * 1.15f, by + r * 0.80f, body)
                rrect(c, sx - r * 0.80f, by - r * 0.50f, sx + r * 0.80f, by + r, r * 0.25f, body)
                rrect(c, sx - r * 0.45f, by - r * 1.15f, sx + r * 0.45f, by - r * 0.55f, r * 0.15f, acc)
                circ(c, sx - r * 0.20f, by - r * 0.85f, r * 0.09f, 0xFFFFC107.toInt())
                circ(c, sx + r * 0.20f, by - r * 0.85f, r * 0.09f, 0xFFFFC107.toInt())
            }
            EnemyShape.GHOST -> {
                rrect(c, sx - r * 0.75f, by - r * 0.85f, sx + r * 0.75f, by + r * 0.70f, r * 0.62f, body)
                circ(c, sx - r * 0.50f, by + r * 0.62f, r * 0.30f, acc)
                circ(c, sx + r * 0.50f, by + r * 0.62f, r * 0.30f, acc)
                circ(c, sx - r * 0.28f, by - r * 0.28f, r * 0.13f, 0xFF000000.toInt())
                circ(c, sx + r * 0.28f, by - r * 0.28f, r * 0.13f, 0xFF000000.toInt())
                if (e.type.ranged) {
                    // lich: tongkat di tangan
                    stroke.color = acc
                    stroke.strokeWidth = (r * 0.12f).coerceAtLeast(2f)
                    c.drawLine(sx + e.facing * r * 0.9f, by + r * 0.4f, sx + e.facing * r * 0.9f, by - r * 1.1f, stroke)
                    circ(c, sx + e.facing * r * 0.9f, by - r * 1.2f, r * 0.18f, acc)
                }
            }
            EnemyShape.SPIDER -> {
                stroke.color = body
                stroke.strokeWidth = (r * 0.14f).coerceAtLeast(2f)
                for (k in 0 until 4) {
                    val off = (k - 1.5f) * r * 0.36f
                    c.drawLine(sx, by, sx - r * 1.25f, by + off, stroke)
                    c.drawLine(sx, by, sx + r * 1.25f, by + off, stroke)
                }
                circ(c, sx, by, r * 0.65f, body)
                circ(c, sx + e.facing * r * 0.35f, by + r * 0.25f, r * 0.30f, acc)
                circ(c, sx - r * 0.25f, by - r * 0.15f, r * 0.09f, 0xFFFF1744.toInt())
                circ(c, sx + r * 0.25f, by - r * 0.15f, r * 0.09f, 0xFFFF1744.toInt())
            }
            EnemyShape.DEMON -> {
                fill.color = acc
                c.drawOval(RectF(sx - r * 1.45f, by - r * 0.75f, sx - r * 0.30f, by + r * 0.30f), fill)
                c.drawOval(RectF(sx + r * 0.30f, by - r * 0.75f, sx + r * 1.45f, by + r * 0.30f), fill)
                rrect(c, sx - r * 0.60f, by - r * 0.50f, sx + r * 0.60f, by + r, r * 0.3f, body)
                circ(c, sx, by - r * 0.75f, r * 0.50f, body)
                fill.color = acc
                c.drawRect(sx - r * 0.48f, by - r * 1.32f, sx - r * 0.28f, by - r * 1.00f, fill)
                c.drawRect(sx + r * 0.28f, by - r * 1.32f, sx + r * 0.48f, by - r * 1.00f, fill)
                circ(c, sx - r * 0.18f, by - r * 0.80f, r * 0.09f, 0xFFFFEB3B.toInt())
                circ(c, sx + r * 0.18f, by - r * 0.80f, r * 0.09f, 0xFFFFEB3B.toInt())
            }
            else -> { // DRAGON
                fill.color = 0xAA80CBC4.toInt()
                c.drawOval(RectF(sx - r * 1.55f, by - r * 0.95f, sx - r * 0.20f, by + r * 0.40f), fill)
                c.drawOval(RectF(sx + r * 0.20f, by - r * 0.95f, sx + r * 1.55f, by + r * 0.40f), fill)
                fill.color = body
                c.drawOval(RectF(sx - r * 0.80f, by - r * 0.40f, sx + r * 0.80f, by + r * 0.80f), fill)
                val hx = sx + e.facing * r * 0.70f
                rect(c, hx - r * 0.18f, by - r * 1.00f, hx + r * 0.18f, by - r * 0.10f, body)
                circ(c, hx, by - r * 1.10f, r * 0.36f, body)
                circ(c, hx + e.facing * r * 0.12f, by - r * 1.18f, r * 0.09f, 0xFFFFEB3B.toInt())
                fill.color = acc
                c.drawRect(hx - r * 0.30f, by - r * 1.50f, hx - r * 0.18f, by - r * 1.25f, fill)
                c.drawRect(hx + r * 0.18f, by - r * 1.50f, hx + r * 0.30f, by - r * 1.25f, fill)
            }
        }
        // bar HP di atas monster
        if (e.isBoss || e.hpBarTimer > 0f) {
            val bw = if (e.isBoss) r * 3.2f else r * 2.2f
            val bx = sx - bw / 2f
            val byy = sy - r - (if (e.isBoss) 34f else 20f)
            rect(c, bx, byy, bx + bw, byy + 4f, 0xFF263238.toInt())
            rect(c, bx, byy, bx + bw * (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f), byy + 4f, 0xFFE53935.toInt())
            if (e.isBoss) text(c, t.name, sx, byy - 5f, 9f * density, 0xFFFFCDD2.toInt())
        }
        if (e.noticeTimer > 0f) text(c, "!", sx, sy - r - 30f, 17f * density, 0xFFFFEB3B.toInt())
    }

    private fun drawPlayer(c: Canvas) {
        val p = state.player
        val sx = p.x - w2dCamX
        val sy = p.y - w2dCamY
        val bob = if (p.attackCd > 0f || p.walkAnim > 0f) sin(p.walkAnim) * 2.2f else 0f
        val by = sy + bob
        if (GameSettings.drawShadows()) {
            fill.color = 0x66000000
            c.drawOval(RectF(sx - 11f, sy + 10f, sx + 11f, sy + 19f), fill)
        }
        if (GameSettings.drawGlow()) {
            stroke.color = (p.role.accentColor and 0x00FFFFFF) or 0x55000000
            stroke.strokeWidth = 2f
            c.drawCircle(sx, sy + 14f, 16f + sin(state.time * 4f) * 1.5f, stroke)
        }
        rrect(c, sx - 8f, by - 6f, sx + 8f, by + 12f, 5f, p.role.bodyColor)
        circ(c, sx, by - 14f, 7f, 0xFFFFCC80.toInt())
        circ(c, sx - 2.4f, by - 15f, 1.3f, 0xFF263238.toInt())
        circ(c, sx + 2.4f, by - 15f, 1.3f, 0xFF263238.toInt())
        rrect(c, sx - 9f, by - 24f, sx + 9f, by - 18f, 3f, p.role.accentColor)
        val fx = p.facingX
        val fy = p.facingY
        val wx = sx + fx * 13f
        val wy = by + fy * 13f
        when (p.role) {
            Role.PALADIN -> {
                stroke.color = 0xFFECEFF1.toInt()
                stroke.strokeWidth = 3f
                c.drawLine(wx, wy, wx + fx * 13f, wy + fy * 13f, stroke)
                stroke.color = p.role.accentColor
                c.drawLine(wx - fy * 4f, wy + fx * 4f, wx + fy * 4f, wy - fx * 4f, stroke)
            }
            Role.ARCHER -> {
                stroke.color = 0xFF8D6E63.toInt()
                stroke.strokeWidth = 3f
                c.drawLine(wx - fy * 8f, wy + fx * 8f, wx + fx * 6f, wy + fy * 6f, stroke)
                c.drawLine(wx + fx * 6f, wy + fy * 6f, wx + fy * 8f, wy - fx * 8f, stroke)
            }
            else -> { // ALCHEMY: botol ramuan
                circ(c, wx, wy, 5.5f, 0xFF80DEEA.toInt())
                rect(c, wx - 2f, wy - 10f, wx + 2f, wy - 4f, 0xFFB0BEC5.toInt())
            }
        }
    }

    private fun drawProjectiles(c: Canvas) {
        for (pr in state.projectiles) {
            val sx = pr.x - w2dCamX
            val sy = pr.y - w2dCamY
            if (sx < -50f || sx > W + 50f || sy < -50f || sy > H + 50f) continue
            when (pr.kind) {
                Battle.PROJ_ARROW -> {
                    val ang = kotlin.math.atan2(pr.vy, pr.vx)
                    val ex = sx - cos(ang) * 15f
                    val ey = sy - sin(ang) * 15f
                    stroke.color = 0xFFEFEBE9.toInt()
                    stroke.strokeWidth = 2.5f
                    c.drawLine(ex, ey, sx, sy, stroke)
                    circ(c, sx, sy, 2.2f, 0xFFFFEB3B.toInt())
                }
                Battle.PROJ_BOMB, Battle.PROJ_SKILL_BOMB -> {
                    val rr = if (pr.kind == Battle.PROJ_SKILL_BOMB) 12f else 8f
                    circ(c, sx, sy, rr, pr.color)
                    circ(c, sx - rr * 0.3f, sy - rr * 0.3f, rr * 0.3f, 0x66FFFFFF)
                    circ(c, sx, sy - rr - 2f, 3f, 0xFFFF7043.toInt())
                }
                else -> {
                    circ(c, sx, sy, pr.radius, pr.color)
                    circ(c, sx, sy, pr.radius * 0.5f, 0xFFFFF59D.toInt())
                }
            }
        }
    }

    private fun drawSlashes(c: Canvas) {
        for (sl in state.slashes) {
            val sx = sl.x - w2dCamX
            val sy = sl.y - w2dCamY
            val a = (sl.life / sl.maxLife).coerceIn(0f, 1f)
            stroke.color = (sl.color and 0x00FFFFFF) or ((a * 210f).toInt() shl 24)
            stroke.strokeWidth = if (sl.full) (sl.radius * 0.16f * a + 2f) else (5f * a + 1f)
            val startDeg = Math.toDegrees(sl.angle.toDouble()).toFloat() - Math.toDegrees((sl.arc * 0.5f).toDouble()).toFloat()
            val sweepDeg = Math.toDegrees(sl.arc.toDouble()).toFloat()
            c.drawArc(RectF(sx - sl.radius, sy - sl.radius, sx + sl.radius, sy + sl.radius), startDeg, sweepDeg, false, stroke)
        }
    }

    private fun drawParticles(c: Canvas) {
        for (pa in state.particles) {
            val sx = pa.x - w2dCamX
            val sy = pa.y - w2dCamY
            val a = (pa.life / pa.maxLife).coerceIn(0f, 1f)
            fill.color = (pa.color and 0x00FFFFFF) or ((a * 255f).toInt() shl 24)
            c.drawCircle(sx, sy, pa.size * (0.4f + a * 0.6f), fill)
        }
    }

    private fun drawDamageTexts(c: Canvas) {
        val d = density
        for (t in state.texts) {
            val sx = t.x - w2dCamX
            val sy = t.y - w2dCamY
            val a = (t.life / 0.9f).coerceIn(0f, 1f)
            val col = (t.color and 0x00FFFFFF) or ((a * 255f).toInt() shl 24)
            text(c, t.text, sx, sy, (if (t.crit) 13f else 10.5f) * d, col)
        }
    }

    // ---- HUD ----
    private fun drawHud(c: Canvas) {
        val p = state.player
        val d = density
        val left = 10f * d
        val top = 10f * d
        val wBar = min(W * 0.46f, 190f * d)
        rrect(c, left - 4f * d, top - 2f * d, left + wBar + 6f * d, top + 62f * d, 8f * d, 0xB30F1B26.toInt())
        bar(c, left, top, wBar, 8f * d, p.hp.toFloat() / p.maxHp.coerceAtLeast(1), 0xFFE53935.toInt(), 0xFF4E1A1A.toInt())
        bar(c, left, top + 11f * d, wBar, 6f * d, p.mp.toFloat() / p.maxMp.coerceAtLeast(1), 0xFF1E88E5.toInt(), 0xFF172B4D.toInt())
        bar(c, left, top + 20f * d, wBar, 4f * d, p.xpProgress(), 0xFFFFC107.toInt(), 0xFF3E3011.toInt())
        text(c, "Lv ${p.level}  ${p.role.title} • ${p.tier.title}", left, top + 40f * d, 11f * d, 0xFFFFFFFF.toInt(), Paint.Align.LEFT)
        text(c, "HP ${p.hp}/${p.maxHp}   MP ${p.mp}/${p.maxMp}", left, top + 54f * d, 9.5f * d, 0xFFB0BEC5.toInt(), Paint.Align.LEFT)
        text(c, "Gold ${p.gold}   Potion ${p.potions}   Kunci ${p.keys}", left, top + 78f * d, 11f * d, 0xFFFFD54F.toInt(), Paint.Align.LEFT)
        text(c, "${state.areaName()}  [${GameSettings.qualityLabel()} ${GameSettings.fps}FPS]", left, top + 94f * d, 9.5f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
        if (p.hasSpecial) {
            text(c, "Pusaka: ${Specials.nameOf(p.role)} (ATK+45% HP+20% DEF+25%)", left, top + 108f * d, 9f * d, Specials.colorOf(p.role), Paint.Align.LEFT)
        } else {
            text(c, "Pusaka: belum punya — drop peti peluang 0,01%", left, top + 108f * d, 9f * d, 0xFFFFAB91.toInt(), Paint.Align.LEFT)
        }

        // tombol pause kecil di kanan atas
        val pr = 17f * d
        val px = W - pr - 10f * d
        val py = 10f * d + pr
        circ(c, px, py, pr, 0xB30F1B26.toInt())
        rect(c, px - 6f * d, py - 7f * d, px - 2f * d, py + 7f * d, 0xFFFFFFFF.toInt())
        rect(c, px + 2f * d, py - 7f * d, px + 6f * d, py + 7f * d, 0xFFFFFFFF.toInt())
        if (screen == SCR_PLAY) hits.add(Hit(B_PAUSE, px - pr - 8f * d, py - pr - 8f * d, px + pr + 8f * d, py + pr + 8f * d))

        // minimap untuk grafik MEDIUM/HIGH
        if (GameSettings.drawMinimap()) {
            val mw = 92f * d
            val mh = 68f * d
            val mx = W - mw - 10f * d
            val my = py + pr + 10f * d
            rrect(c, mx, my, mx + mw, my + mh, 4f * d, 0xCC0F1B26.toInt())
            val tw = state.tileW()
            val th = state.tileH()
            val step = 4
            val cols = (tw + step - 1) / step
            val rows = (th + step - 1) / step
            val cw = (mw - 4f * d) / cols
            val chh = (mh - 4f * d) / rows
            var tx = 0
            while (tx < tw) {
                var ty = 0
                while (ty < th) {
                    fill.color = miniColor(state.tileAt(tx, ty))
                    val x1 = mx + 2f * d + (tx / step) * cw
                    val y1 = my + 2f * d + (ty / step) * chh
                    c.drawRect(x1, y1, x1 + cw + 0.5f, y1 + chh + 0.5f, fill)
                    ty += step
                }
                tx += step
            }
            circ(c, mx + 2f * d + (p.x / WorldMap.TILE / step) * cw + cw * 0.5f,
                my + 2f * d + (p.y / WorldMap.TILE / step) * chh + chh * 0.5f, 2.6f * d, 0xFFFFEB3B.toInt())
        }

        // pesan dari game (mis. bos muncul, level up)
        if (state.message.isNotEmpty()) banner(c, state.message, W / 2f, H * 0.24f)

        // petunjuk interaksi
        if (screen == SCR_PLAY) {
            val act = state.interact()
            if (act != Interact.NONE) {
                val hint = when (act) {
                    Interact.SHOP -> "Tekan AKSI: ${state.nearestNpc()?.name ?: "Toko"}"
                    Interact.FISH -> "Tekan AKSI: Mancing di air"
                    Interact.ELDER -> "Tekan AKSI: bicara Kepala Desa"
                    Interact.CHEST -> if (state.player.keys > 0) "Tekan AKSI: Buka Peti Berkilau (peluang pusaka 0,01%)"
                        else "Peti Berkilau butuh Kunci Peti — drop dari Raja Iblis Abadi"
                    else -> ""
                }
                val hy = H - 206f * d
                tp.textSize = 10.5f * d
                tp.textAlign = Paint.Align.CENTER
                val tw = tp.measureText(hint) + 24f * d
                rrect(c, W / 2f - tw / 2f, hy - 15f * d, W / 2f + tw / 2f, hy + 9f * d, 8f * d, 0xB30F1B26.toInt())
                text(c, hint, W / 2f, hy + 1f * d, 10.5f * d, 0xFFFFF59D.toInt())
            }
        }
    }

    private fun miniColor(t: Int): Int = when (t) {
        Tiles.WATER -> 0xFF2E86C9.toInt()
        Tiles.SAND -> 0xFFE3CC93.toInt()
        Tiles.FOREST, Tiles.TREE -> 0xFF245C30.toInt()
        Tiles.RICE -> 0xFF8DC44A.toInt()
        Tiles.TOWN, Tiles.PATH, Tiles.BRIDGE, Tiles.DOCK -> 0xFFC2A57B.toInt()
        Tiles.WALL -> 0xFF8D6E63.toInt()
        Tiles.ROCK -> 0xFF757575.toInt()
        Tiles.STONE, Tiles.STAIRS_UP -> 0xFF88929A.toInt()
        Tiles.DUNGEON_WALL -> 0xFF20242C.toInt()
        Tiles.PORTAL -> 0xFFAB47BC.toInt()
        else -> 0xFF4E9A4E.toInt()
    }

    // ---- kontrol: joystick + tombol aksi ----
    private fun drawControls(c: Canvas) {
        val d = density
        circ(c, joyCx, joyCy, joyR, 0x55FFFFFF)
        stroke.color = 0x99FFFFFF.toInt()
        stroke.strokeWidth = 2f * d
        c.drawCircle(joyCx, joyCy, joyR, stroke)
        stroke.color = 0x55FFFFFF
        stroke.strokeWidth = 1.5f * d
        c.drawCircle(joyCx, joyCy, joyR * 0.5f, stroke)
        val kx = joyCx + joyX * joyR
        val ky = joyCy + joyY * joyR
        circ(c, kx, ky, joyR * 0.42f, 0xCCFFFFFF.toInt())
        stroke.color = 0x66000000
        stroke.strokeWidth = 2f * d
        c.drawCircle(kx, ky, joyR * 0.42f, stroke)

        val p = state.player
        actionBtn(c, btnAx, btnAy, btnAr, 0xCCD84315.toInt(), "SERANG")
        val skillReady = p.skillCd <= 0f && p.mp >= p.role.skillCost
        actionBtn(c, btnBx, btnBy, btnBr, if (skillReady) 0xCC1565C0.toInt() else 0x88455060.toInt(),
            if (p.skillCd > 0f) "${p.skillCd.toInt() + 1}s" else "SKILL")
        val act = state.interact()
        actionBtn(c, btnCx, btnCy, btnCr, if (act != Interact.NONE) 0xCC2E7D32.toInt() else 0x88455060.toInt(), "AKSI")
        actionBtn(c, btnPx, btnPy, btnPr, if (p.potions > 0) 0xCC6A1B9A.toInt() else 0x88455060.toInt(), "OBAT")
    }

    private fun actionBtn(c: Canvas, x: Float, y: Float, r: Float, color: Int, label: String) {
        circ(c, x, y, r, color)
        stroke.color = 0x66FFFFFF
        stroke.strokeWidth = 2f * density
        c.drawCircle(x, y, r, stroke)
        text(c, label, x, y + r * 0.16f, r * 0.44f, 0xFFFFFFFF.toInt())
    }

    // ---- pause ----
    private fun drawPause(c: Canvas) {
        if (isLandscape) {
            drawPauseLandscape(c)
            return
        }

        val d = density
        val p = state.player
        rect(c, 0f, 0f, W, H, 0xAA000000.toInt())
        text(c, "JEDA", W / 2f, H * 0.16f, 26f * d, 0xFFFFE082.toInt())
        val info = "Role: ${p.role.title} (${p.tier.title})\nLevel: ${p.level}\nGold: ${p.gold}\nKunci: ${p.keys}\nBunuh monster: ${p.totalKills}\nIkan ditangkap: ${p.totalFished}\nNilai ikan di tas: ${p.totalFishValue()} G"
        rect(c, W * 0.12f, H * 0.20f, W * 0.88f, H * 0.44f, 0xCC0F1B26.toInt())
        wrap(c, info.replace("\n", "  •  "), W * 0.16f, H * 0.24f, 11f * d, 0xFFCFD8DC.toInt(), W * 0.68f, 17f * d)
        val bw = min(W * 0.7f, 280f * d)
        val bh = 44f * d
        val x0 = (W - bw) / 2f
        var y = H * 0.48f
        button(c, B_RESUME, x0, y, x0 + bw, y + bh, "LANJUT", 0xFF2E7D32.toInt())
        y += bh + 10f * d
        button(c, B_SAVE, x0, y, x0 + bw, y + bh, "SIMPAN GAME", 0xFF1565C0.toInt())
        y += bh + 10f * d
        button(c, B_SETTINGS_FROM_PAUSE, x0, y, x0 + bw, y + bh, "PENGATURAN", 0xFF455A64.toInt())
        y += bh + 10f * d
        button(c, B_TIER_SCREEN, x0, y, x0 + bw, y + bh, "TIER & PUSAKA", 0xFF00695C.toInt())
        y += bh + 10f * d
        button(c, B_TITLE, x0, y, x0 + bw, y + bh, "SIMPAN & KE JUDUL", 0xFF6A1B9A.toInt())
    }

    private fun drawDead(c: Canvas) {
        if (isLandscape) {
            drawDeadLandscape(c)
            return
        }

        val d = density
        rect(c, 0f, 0f, W, H, 0x99000000.toInt())
        text(c, "KAU TEWAS", W / 2f, H * 0.30f, 30f * d, 0xFFFF5252.toInt())
        text(c, "Bangkit di desa, tapi 15% gold melayang.", W / 2f, H * 0.36f, 12f * d, 0xFFEF9A9A.toInt())
        val bw = min(W * 0.72f, 300f * d)
        val bh = 46f * d
        val x0 = (W - bw) / 2f
        button(c, B_RESPAWN, x0, H * 0.44f, x0 + bw, H * 0.44f + bh, "BANGKIT KEMBALI", 0xFF2E7D32.toInt())
        button(c, B_TITLE, x0, H * 0.44f + bh + 12f * d, x0 + bw, H * 0.44f + bh * 2f + 12f * d, "KE JUDUL UTAMA", 0xFF455A64.toInt())
    }

    // ---- mancing ----
    private fun drawFishIcon(c: Canvas, x: Float, y: Float, s: Float, f: FishType) {
        fill.color = f.color
        c.drawOval(RectF(x + s * 0.55f, y - s * 0.5f, x + s * 1.35f, y + s * 0.5f), fill)
        when (f.shape) {
            0 -> c.drawOval(RectF(x - s, y - s, x + s, y + s), fill)
            1 -> c.drawOval(RectF(x - s * 1.1f, y - s * 0.62f, x + s * 0.9f, y + s * 0.62f), fill)
            else -> c.drawOval(RectF(x - s * 1.45f, y - s * 0.38f, x + s, y + s * 0.38f), fill)
        }
        circ(c, x - s * 0.45f, y - s * 0.15f, s * 0.16f, 0xFFFFFFFF.toInt())
        circ(c, x - s * 0.45f, y - s * 0.15f, s * 0.08f, 0xFF000000.toInt())
    }

    private fun drawFishing(c: Canvas) {
        if (isLandscape) {
            drawFishingLandscape(c)
            return
        }

        val d = density
        rect(c, 0f, 0f, W, H, 0xFF0E2233.toInt())
        for (i in 0..9) {
            rect(c, 0f, H * 0.52f + i * H * 0.052f, W, H * 0.575f + i * H * 0.052f,
                if (i % 2 == 0) 0xFF143A55.toInt() else 0xFF102F46.toInt())
        }
        circ(c, W * 0.78f, H * 0.14f, H * 0.05f, 0xFFF5E6A8.toInt())
        val f = fishing ?: return
        text(c, "MANCING", W / 2f, H * 0.09f, 20f * d, 0xFFB2EBF2.toInt())
        text(c, "Pancing: ${f.rod.name}", W / 2f, H * 0.13f, 11f * d, 0xFF90A4AE.toInt())

        // ilustrasi ikan di tengah atas
        fill.color = 0x55FFFFFF
        c.drawOval(RectF(W * 0.30f, H * 0.20f, W * 0.70f, H * 0.245f), fill)
        val swim = sin(state.time * 3f) * 8f * d
        circ(c, W * 0.5f + swim, H * 0.185f, 12f * d, 0xFF80CBC4.toInt())
        circ(c, W * 0.5f + swim - 4f * d, H * 0.185f - 3f * d, 2f * d, 0xFF000000.toInt())

        val bw = W * 0.82f
        val bx = (W - bw) / 2f
        val by = H * 0.40f
        val bh = 36f * d
        rrect(c, bx, by, bx + bw, by + bh, 10f * d, 0xFF102430.toInt())
        stroke.color = 0xFF90A4AE.toInt()
        stroke.strokeWidth = 2f * d
        c.drawRoundRect(RectF(bx, by, bx + bw, by + bh), 10f * d, 10f * d, stroke)
        val zl = bx + bw * f.zoneStart
        val zr = bx + bw * f.zoneEnd
        rrect(c, zl, by + 2f * d, zr, by + bh - 2f * d, 8f * d, 0xFF43A047.toInt())
        val mid = (zl + zr) / 2f
        val hw = (zr - zl) * 0.24f
        rrect(c, mid - hw, by + 2f * d, mid + hw, by + bh - 2f * d, 6f * d, 0xFFC6FF00.toInt())
        val mx = bx + bw * f.marker
        rect(c, mx - 3f * d, by - 8f * d, mx + 3f * d, by + bh + 8f * d, 0xFFFFF176.toInt())
        circ(c, mx, by - 12f * d, 6f * d, 0xFFFFF176.toInt())
        bar(c, bx, by + bh + 18f * d, bw, 6f * d, f.timeLeft / f.timeTotal, 0xFF4FC3F7.toInt(), 0xFF0F202B.toInt())
        text(c, "Tap saat penanda kuning di zona hijau! (tengah zona = sempurna)", W / 2f, by - 22f * d, 10f * d, 0xFFCFD8DC.toInt())
        text(c, "Sisa waktu ${f.timeLeft.toInt()} detik   •   Bonus langka pancing +${(f.bonusRare * 100f).toInt()}%", W / 2f, by + bh + 42f * d, 10f * d, 0xFF90A4AE.toInt())

        if (f.result != FishingSession.RESULT_NONE) {
            val top = H * 0.62f
            rrect(c, W * 0.08f, top, W * 0.92f, top + 104f * d, 12f * d, 0xCC0F1B26.toInt())
            val col = if (f.result == FishingSession.RESULT_CAUGHT) 0xFF81C784.toInt() else 0xFFE57373.toInt()
            text(c, f.resultText, W / 2f, top + 24f * d, 14f * d, col)
            val fish = f.caught
            if (fish != null) {
                drawFishIcon(c, W / 2f, top + 50f * d, 15f * d, fish)
                text(c, "${fish.name}  •  ${FishCatalog.RARITY_NAME[fish.rarity]}  •  ${fish.price} G", W / 2f, top + 82f * d, 11f * d, FishCatalog.RARITY_COLOR[fish.rarity])
            } else {
                text(c, "Coba lagi, pancing belum jodoh.", W / 2f, top + 62f * d, 11f * d, 0xFF90A4AE.toInt())
            }
            text(c, "tap untuk lanjut", W / 2f, top + 118f * d, 9.5f * d, 0xFF90A4AE.toInt())
        } else {
            text(c, "Tap layar untuk menarik!", W / 2f, H * 0.62f, 12f * d, 0xFFFFF59D.toInt())
        }
    }

    // ---- toko ----
    private fun drawShop(c: Canvas) {
        if (isLandscape) {
            drawShopLandscape(c)
            return
        }

        val d = density
        val p = state.player
        rect(c, 0f, 0f, W, H, 0xFF14202B.toInt())
        text(c, "TOKO: $shopNpcName", 14f * d, 32f * d, 15f * d, 0xFFFFE082.toInt(), Paint.Align.LEFT)
        text(c, "Gold: ${p.gold}", W - 14f * d, 32f * d, 15f * d, 0xFFFFD54F.toInt(), Paint.Align.RIGHT)
        // tab
        val tabs = arrayOf("Pancing", "Jual Ikan", "Item", "Upgrade")
        val m = 10f * d
        val gap = 4f * d
        val tw = (W - m * 2f - gap * 3f) / 4f
        val ty = 44f * d
        val th = 32f * d
        for (i in 0 until 4) {
            val l = m + i * (tw + gap)
            button(c, B_TAB + i, l, ty, l + tw, ty + th, tabs[i],
                if (shopTab == i) 0xFF2E7D32.toInt() else 0xFF263B4C.toInt(), 10.5f)
        }
        val rowW = W - m * 2f
        var y = 88f * d
        when (shopTab) {
            0 -> {
                for (rod in FishCatalog.RODS) {
                    val owned = p.ownsRod(rod.id)
                    val equipped = owned && p.rodIndex == rod.id
                    rrect(c, m, y, W - m, y + 68f * d, 8f * d, 0xFF1D2C3C.toInt())
                    text(c, rod.name, m + 10f * d, y + 20f * d, 12.5f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                    text(c, "Harga ${rod.price} G  •  zona ${(rod.zone * 100f).toInt()}%  •  bonus langka +${(rod.rareBonus * 100f).toInt()}%",
                        m + 10f * d, y + 36f * d, 9.5f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
                    wrap(c, rod.desc, m + 10f * d, y + 52f * d, 9.5f * d, 0xFF78909C.toInt(), rowW - 112f * d, 12f * d)
                    val bl = W - m - 96f * d
                    val br = W - m - 8f * d
                    if (equipped) {
                        rrect(c, bl, y + 14f * d, br, y + 54f * d, 8f * d, 0xFF37474F.toInt())
                        text(c, "DIPAKAI", (bl + br) / 2f, y + 40f * d, 10.5f * d, 0xFF90A4AE.toInt())
                    } else {
                        button(c, B_ROD + rod.id, bl, y + 14f * d, br, y + 54f * d,
                            if (owned) "PAKAI" else "BELI", if (owned) 0xFF1565C0.toInt() else 0xFF2E7D32.toInt(), 10.5f)
                    }
                    y += 76f * d
                }
            }
            1 -> {
                rrect(c, m, y, W - m, y + 52f * d, 8f * d, 0xFF1D2C3C.toInt())
                text(c, "Ikan di tas: ${p.totalFishValue()} G", m + 10f * d, y + 22f * d, 12f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                text(c, "Total tangkapan: ${p.totalFished}", m + 10f * d, y + 40f * d, 9.5f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
                if (p.totalFishValue() > 0) {
                    button(c, B_SELLALL, W - m - 110f * d, y + 8f * d, W - m - 8f * d, y + 44f * d, "JUAL SEMUA", 0xFF2E7D32.toInt(), 10.5f)
                }
                y += 60f * d
                var any = false
                for (i in FishCatalog.FISH.indices) {
                    val count = p.fish[i]
                    if (count <= 0) continue
                    any = true
                    val f = FishCatalog.FISH[i]
                    rrect(c, m, y, W - m, y + 40f * d, 8f * d, 0xFF1D2C3C.toInt())
                    circ(c, m + 20f * d, y + 20f * d, 9f * d, f.color)
                    text(c, "${f.name} x$count", m + 38f * d, y + 18f * d, 10.5f * d, 0xFFECEFF1.toInt(), Paint.Align.LEFT)
                    text(c, "${FishCatalog.RARITY_NAME[f.rarity]}  •  ${f.price} G/ekor", m + 38f * d, y + 33f * d, 9f * d, FishCatalog.RARITY_COLOR[f.rarity], Paint.Align.LEFT)
                    button(c, B_SELLFISH + i, W - m - 76f * d, y + 6f * d, W - m - 8f * d, y + 34f * d, "JUAL 1", 0xFF1565C0.toInt(), 10f)
                    y += 46f * d
                }
                if (!any) text(c, "Tas ikan kosong. Pergi mancing ke kolam atau danau!", W / 2f, y + 30f * d, 11f * d, 0xFF90A4AE.toInt())
            }
            2 -> {
                rrect(c, m, y, W - m, y + 68f * d, 8f * d, 0xFF1D2C3C.toInt())
                text(c, "Potion Penyembuh", m + 10f * d, y + 22f * d, 12.5f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                text(c, "Pulihkan 35% HP (Alchemy 52%). Punya: ${p.potions}", m + 10f * d, y + 40f * d, 10f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
                text(c, "Harga ${GameState.POTION_PRICE} G", m + 10f * d, y + 58f * d, 10f * d, 0xFFFFD54F.toInt(), Paint.Align.LEFT)
                button(c, B_POTION, W - m - 96f * d, y + 16f * d, W - m - 8f * d, y + 52f * d, "BELI", 0xFF2E7D32.toInt(), 10.5f)
                y += 76f * d
            }
            else -> {
                // upgrade senjata
                rrect(c, m, y, W - m, y + 82f * d, 8f * d, 0xFF1D2C3C.toInt())
                text(c, "Senjata Lv ${p.weaponLv}/${Player.MAX_EQUIP}", m + 10f * d, y + 22f * d, 12.5f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                text(c, "ATK ${p.attack} (tiap level +4 ATK, +2 MaxMP)", m + 10f * d, y + 40f * d, 10f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
                if (p.weaponLv >= Player.MAX_EQUIP) {
                    text(c, "SUDAH MAX", W - m - 14f * d, y + 46f * d, 11f * d, 0xFFFFD54F.toInt(), Paint.Align.RIGHT)
                } else {
                    text(c, "Harga ${p.weaponUpgradeCost()} G", m + 10f * d, y + 60f * d, 10f * d, 0xFFFFD54F.toInt(), Paint.Align.LEFT)
                    button(c, B_WEAPON, W - m - 110f * d, y + 20f * d, W - m - 8f * d, y + 62f * d, "UPGRADE", 0xFF2E7D32.toInt(), 10.5f)
                }
                y += 92f * d
                // upgrade armor
                rrect(c, m, y, W - m, y + 82f * d, 8f * d, 0xFF1D2C3C.toInt())
                text(c, "Armor Lv ${p.armorLv}/${Player.MAX_EQUIP}", m + 10f * d, y + 22f * d, 12.5f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                text(c, "DEF ${p.defense}, MaxHP ${p.maxHp} (tiap level +3 DEF, +8 HP)", m + 10f * d, y + 40f * d, 10f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
                if (p.armorLv >= Player.MAX_EQUIP) {
                    text(c, "SUDAH MAX", W - m - 14f * d, y + 46f * d, 11f * d, 0xFFFFD54F.toInt(), Paint.Align.RIGHT)
                } else {
                    text(c, "Harga ${p.armorUpgradeCost()} G", m + 10f * d, y + 60f * d, 10f * d, 0xFFFFD54F.toInt(), Paint.Align.LEFT)
                    button(c, B_ARMOR, W - m - 110f * d, y + 20f * d, W - m - 8f * d, y + 62f * d, "UPGRADE", 0xFF2E7D32.toInt(), 10.5f)
                }
            }
        }
        val bh = 44f * d
        button(c, B_SHOP_CLOSE, m, H - bh - 20f * d, W - m, H - 20f * d, "TUTUP TOKO", 0xFF455A64.toInt())
    }

    private fun drawToast(c: Canvas, s: String) {
        val d = density
        tp.textSize = 11f * d
        tp.textAlign = Paint.Align.CENTER
        val tw = min(tp.measureText(s) + 24f * d, W - 16f * d)
        val x = W / 2f
        val y = H * 0.30f
        rrect(c, x - tw / 2f, y - 16f * d, x + tw / 2f, y + 10f * d, 8f * d, 0xCC0F1B26.toInt())
        text(c, s, x, y, 11f * d, 0xFFFFF59D.toInt())
    }

    // ---- sentuhan: tap pada UI ----
    private fun onTapUp(x: Float, y: Float) {
        if (screen == SCR_FISH) {
            val f = fishing
            if (f != null) {
                if (f.result == FishingSession.RESULT_NONE) f.tap()
                else if (f.finished) {
                    screen = SCR_PLAY
                    fishing = null
                    joyBatal()
                } else f.resultTimer = min(f.resultTimer, 0.15f)
            }
            return
        }
        for (i in hits.indices.reversed()) {
            val h = hits[i]
            if (x >= h.l && x <= h.r && y >= h.t && y <= h.b) {
                handleTap(h.id)
                return
            }
        }
    }

    private fun handleTap(id: Int) {
        when {
            id == B_NEW -> {
                roleSel = Role.PALADIN.id
                screen = SCR_ROLE
            }
            id == B_CONTINUE -> {
                if (state.load()) {
                    resetPlayUi()
                    screen = SCR_PLAY
                    state.showMessage("Selamat datang kembali, ${state.player.role.title} Lv ${state.player.level}!", 2.5f)
                } else showUi("Save tidak bisa dibaca")
            }
            id == B_SETTINGS -> {
                prevScreen = screen
                screen = SCR_SETTINGS
            }
            id == B_SETTINGS_FROM_PAUSE -> {
                prevScreen = SCR_PAUSE
                screen = SCR_SETTINGS
            }
            id == B_BACK -> screen = prevScreen
            id == B_Q0 || id == B_Q1 || id == B_Q2 -> {
                GameSettings.quality = id - B_Q0
                GameSettings.save(context)
            }
            id == B_FPS30 -> {
                GameSettings.fps = 30
                GameSettings.save(context)
            }
            id == B_FPS60 -> {
                GameSettings.fps = 60
                GameSettings.save(context)
            }
            id >= B_ROLE0 && id <= B_ROLE0 + 2 -> roleSel = id - B_ROLE0
            id == B_START -> {
                state.newGame(Role.byId(roleSel))
                resetPlayUi()
                screen = SCR_PLAY
                state.showMessage("Petualangan dimulai! Jangan lupa mancing buat cari gold.", 3f)
            }
            id == B_PAUSE -> {
                if (screen == SCR_PLAY) {
                    screen = SCR_PAUSE
                    joyBatal()
                    state.save()
                }
            }
            id == B_RESUME -> screen = SCR_PLAY
            id == B_SAVE -> {
                state.save()
                showUi("Game tersimpan!")
            }
            id == B_TITLE -> {
                if (screen == SCR_PAUSE && !state.dead) state.save()
                joyBatal()
                fishing = null
                screen = SCR_TITLE
            }
            id == B_RESPAWN -> {
                state.respawn()
                resetPlayUi()
                screen = SCR_PLAY
            }
            id == B_SHOP_CLOSE -> {
                state.save()
                joyBatal()
                screen = SCR_PLAY
            }
            id >= B_TAB && id <= B_TAB + 3 -> shopTab = id - B_TAB
            id >= B_ROD && id <= B_ROD + 3 -> {
                val rodId = id - B_ROD
                if (rodId in FishCatalog.RODS.indices) {
                    val p = state.player
                    if (p.ownsRod(rodId)) {
                        if (p.equipRod(rodId)) {
                            state.save()
                            showUi("Pakai ${FishCatalog.rod(rodId).name}")
                        }
                    } else {
                        if (p.buyRod(rodId)) {
                            p.equipRod(rodId)
                            state.save()
                            showUi("Beli ${FishCatalog.rod(rodId).name}! Langsung dipakai.")
                        } else showUi("Gold kurang! Butuh ${FishCatalog.rod(rodId).price} G")
                    }
                }
            }
            id == B_SELLALL -> {
                val g = state.player.sellAllFish()
                if (g > 0) {
                    state.save()
                    showUi("Semua ikan terjual: +$g G")
                } else showUi("Ga ada ikan buat dijual")
            }
            id >= B_SELLFISH && id <= B_SELLFISH + 99 -> {
                val i = id - B_SELLFISH
                if (i in FishCatalog.FISH.indices) {
                    val g = state.player.sellFish(i, 1)
                    if (g > 0) {
                        state.save()
                        showUi("+$g G (${FishCatalog.FISH[i].name})")
                    } else showUi("Ikan itu udah ga ada")
                }
            }
            id == B_POTION -> {
                if (state.player.buyPotion()) {
                    state.save()
                    showUi("Beli 1 potion")
                } else showUi("Gold kurang! Potion ${GameState.POTION_PRICE} G")
            }
            id == B_WEAPON -> {
                val p = state.player
                if (p.upgradeWeapon()) {
                    state.save()
                    showUi("Senjata jadi Lv ${p.weaponLv}!")
                } else showUi(if (p.weaponLv >= Player.MAX_EQUIP) "Senjata sudah MAX" else "Gold kurang! Butuh ${p.weaponUpgradeCost()} G")
            }
            id == B_ARMOR -> {
                val p = state.player
                if (p.upgradeArmor()) {
                    state.save()
                    showUi("Armor jadi Lv ${p.armorLv}!")
                } else showUi(if (p.armorLv >= Player.MAX_EQUIP) "Armor sudah MAX" else "Gold kurang! Butuh ${p.armorUpgradeCost()} G")
            }
            id == B_TIER_SCREEN -> screen = SCR_TIER
            id == B_TIER_BACK -> screen = SCR_PAUSE
            id == B_TIER_BUY -> {
                val p = state.player
                val next = p.nextTier()
                if (next == null) showUi("Tier sudah Master")
                else if (p.buyNextTier()) {
                    state.save()
                    state.showMessage("Tier naik: ${next.title}! Stat & tampilan karakter meningkat.", 2.8f)
                    showUi("Tier ${next.title} aktif — HP/MP penuh")
                } else showUi("Gold kurang! Butuh ${next.price} G")
            }
        }
    }


    // ================= VERSI LANSKAP =================
    // Layar lanskap (W > H) punya ruang vertikal sempit (mis. 360dp di Galaxy A02s),
    // jadi layar menu ditata ulang: tombol sejajar, kartu role jadi 3 kolom,
    // toko jadi grid 2-3 kolom, dan tombol tidak pernah keluar layar.

    private fun drawTitleLandscape(c: Canvas) {
        val d = density
        rect(c, 0f, 0f, W, H, 0xFF16243B.toInt())
        circ(c, W * 0.86f, H * 0.18f, H * 0.075f, 0xFFF5E6A8.toInt())
        fill.color = 0xFF1D3B2F.toInt()
        c.drawOval(RectF(-W * 0.25f, H * 0.58f, W * 0.62f, H * 0.92f), fill)
        fill.color = 0xFF25503E.toInt()
        c.drawOval(RectF(W * 0.42f, H * 0.54f, W * 1.3f, H * 0.90f), fill)
        rect(c, 0f, H * 0.80f, W, H * 0.88f, 0xFF2E86C9.toInt())
        rect(c, 0f, H * 0.88f, W, H, 0xFF1D3B2F.toInt())
        for (i in 0 until 5) {
            val bx = W * (0.06f + i * 0.23f)
            rect(c, bx, H * 0.85f, bx + W * 0.05f, H * 0.88f, 0xFF8D6E63.toInt())
            rrect(c, bx - W * 0.012f, H * 0.835f, bx + W * 0.062f, H * 0.855f, 4f * d, 0xFF6D4C41.toInt())
        }
        text(c, "RPG FANTASI", W / 2f, H * 0.20f, 32f * d, 0xFFFFE082.toInt())
        text(c, "Alchemy  •  Paladin  •  Archer", W / 2f, H * 0.31f, 13f * d, 0xFFB0BEC5.toInt())
        text(c, "Mancing, dungeon, monster, dan harta", W / 2f, H * 0.40f, 11f * d, 0xFF90A4AE.toInt())
        val count = if (state.hasSave()) 3 else 2
        val gap = 12f * d
        val bh = 44f * d
        val bw = min((W - 48f * d - gap * (count - 1)) / count, 250f * d)
        val total = bw * count + gap * (count - 1)
        var x = (W - total) / 2f
        val y = H * 0.52f
        button(c, B_NEW, x, y, x + bw, y + bh, "GAME BARU", 0xFF2E7D32.toInt())
        x += bw + gap
        if (state.hasSave()) {
            button(c, B_CONTINUE, x, y, x + bw, y + bh, "LANJUTKAN", 0xFF1565C0.toInt())
            x += bw + gap
        }
        button(c, B_SETTINGS, x, y, x + bw, y + bh, "PENGATURAN", 0xFF455A64.toInt())
        text(c, "Grafik: ${GameSettings.qualityLabel()}   •   FPS: ${GameSettings.fps}", W / 2f, H * 0.95f, 10.5f * d, 0xFF78909C.toInt())
    }

    private fun drawRoleSelectLandscape(c: Canvas) {
        val d = density
        rect(c, 0f, 0f, W, H, 0xFF141E2B.toInt())
        text(c, "PILIH ROLE", W / 2f, 26f * d, 18f * d, 0xFFFFE082.toInt())
        button(c, B_BACK, 10f * d, 10f * d, 84f * d, 42f * d, "< Kembali", 0xFF455A64.toInt(), 10f)
        val roles = Role.values()
        val m = 14f * d
        val gap = 10f * d
        val colW = (W - m * 2f - gap * 2f) / 3f
        val top = 50f * d
        val bottomReserve = 64f * d
        val chh = H - top - bottomReserve
        for (i in roles.indices) {
            val role = roles[i]
            val sel = roleSel == role.id
            val l = m + i * (colW + gap)
            val r = l + colW
            val t = top
            rrect(c, l, t, r, t + chh, 12f * d, if (sel) 0xFF29435C.toInt() else 0xFF1D2A3A.toInt())
            stroke.color = if (sel) role.accentColor else 0xFF2A3B4D.toInt()
            stroke.strokeWidth = if (sel) 3f * d else 1.5f * d
            c.drawRoundRect(RectF(l, t, r, t + chh), 12f * d, 12f * d, stroke)
            circ(c, (l + r) / 2f, t + 30f * d, 18f * d, role.bodyColor)
            stroke.color = role.accentColor
            stroke.strokeWidth = 1.5f * d
            c.drawCircle((l + r) / 2f, t + 30f * d, 18f * d, stroke)
            text(c, role.title, (l + r) / 2f, t + 68f * d, 14f * d, role.accentColor)
            val tagEnd = wrap(c, role.tagline, l + 12f * d, t + 88f * d, 10f * d, 0xFFB0BEC5.toInt(), colW - 24f * d, 13f * d)
            val sy = kotlin.math.max(t + chh - 34f * d, tagEnd + 4f * d)
            text(c, "HP ${role.baseHp}   MP ${role.baseMp}   ATK ${role.baseAtk}", l + 12f * d, sy, 9.5f * d, 0xFFCFD8DC.toInt(), Paint.Align.LEFT)
            text(c, "DEF ${role.baseDef}   SPD ${role.speed.toInt()}   ${role.skillName}", l + 12f * d, sy + 13f * d, 9.5f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
            if (sel) text(c, "DIPILIH", r - 12f * d, t + 20f * d, 9.5f * d, 0xFFFFE082.toInt(), Paint.Align.RIGHT)
            hits.add(Hit(B_ROLE0 + role.id, l, t, r, t + chh))
        }
        val bw = min(W * 0.40f, 300f * d)
        val bh = 42f * d
        val x0 = (W - bw) / 2f
        val y = H - bottomReserve + 10f * d
        button(c, B_START, x0, y, x0 + bw, y + bh, "MULAI PETUALANGAN", 0xFF2E7D32.toInt())
    }

    private fun drawSettingsLandscape(c: Canvas) {
        val d = density
        rect(c, 0f, 0f, W, H, 0xFF141E2B.toInt())
        text(c, "PENGATURAN", W / 2f, 28f * d, 20f * d, 0xFFFFE082.toInt())
        val m = 16f * d
        val cw = min(W - m * 2f, 560f * d)
        val x0 = (W - cw) / 2f
        val gap = 8f * d
        var y = 48f * d
        text(c, "GRAFIS (QUALITY)", x0, y, 11f * d, 0xFFB0BEC5.toInt(), Paint.Align.LEFT)
        y += 8f * d
        val bw = (cw - gap * 2f) / 3f
        val labels = arrayOf("LOW", "MEDIUM", "HIGH")
        for (i in 0 until 3) {
            val l = x0 + i * (bw + gap)
            button(c, B_Q0 + i, l, y, l + bw, y + 38f * d, labels[i],
                if (GameSettings.quality == i) 0xFF2E7D32.toInt() else 0xFF455A64.toInt(), 12f)
        }
        y += 38f * d + 18f * d
        val desc = when (GameSettings.quality) {
            GameSettings.Q_LOW -> "3D ringan: tanpa bayangan, tanpa bloom/god ray, rumput tipis, jarak pandang 22 tile, partikel minim, tanpa minimap. Paling aman buat Galaxy A02s."
            GameSettings.Q_MED -> "3D sedang: bayangan 512, bloom, air berombak, rumput sedang, jarak 34 tile, minimap. Render 72% resolusi biar tetap kencang."
            else -> "3D penuh: bayangan 1024 (PCF), bloom + god rays matahari, rumput penuh, jarak 48 tile, partikel banyak, detail penuh."
        }
        y = wrap(c, desc, x0, y, 10.5f * d, 0xFF90A4AE.toInt(), cw, 14f * d) + 12f * d
        text(c, "FPS (FRAME RATE)", x0, y, 11f * d, 0xFFB0BEC5.toInt(), Paint.Align.LEFT)
        y += 8f * d
        val bw2 = (cw - gap) / 2f
        button(c, B_FPS30, x0, y, x0 + bw2, y + 38f * d, "30 FPS",
            if (GameSettings.fps == 30) 0xFF2E7D32.toInt() else 0xFF455A64.toInt(), 12f)
        button(c, B_FPS60, x0 + bw2 + gap, y, x0 + cw, y + 38f * d, "60 FPS",
            if (GameSettings.fps == 60) 0xFF2E7D32.toInt() else 0xFF455A64.toInt(), 12f)
        y += 38f * d + 16f * d
        y = wrap(c, "30 FPS disarankan untuk HP hemat (Galaxy A02s). 60 FPS lebih mulus tapi lebih boros baterai.",
            x0, y, 10.5f * d, 0xFF90A4AE.toInt(), cw, 14f * d) + 10f * d
        text(c, "Partikel maks: ${GameSettings.maxParticles()}", x0, y, 10.5f * d, 0xFF78909C.toInt(), Paint.Align.LEFT)
        val bh = 42f * d
        button(c, B_BACK, x0, H - bh - 12f * d, x0 + cw, H - 12f * d, "KEMBALI", 0xFF455A64.toInt())
    }

    private fun drawPauseLandscape(c: Canvas) {
        val d = density
        val p = state.player
        rect(c, 0f, 0f, W, H, 0xAA000000.toInt())
        text(c, "JEDA", W / 2f, 30f * d, 22f * d, 0xFFFFE082.toInt())
        val info = "Role: ${p.role.title} (${p.tier.title})  •  Level: ${p.level}  •  Gold: ${p.gold}  •  Kunci: ${p.keys}  •  Bunuh monster: ${p.totalKills}  •  Ikan: ${p.totalFished} (${p.totalFishValue()} G)"
        rrect(c, W * 0.08f, 42f * d, W * 0.92f, 42f * d + 40f * d, 10f * d, 0xCC0F1B26.toInt())
        wrap(c, info, W * 0.10f, 58f * d, 10f * d, 0xFFCFD8DC.toInt(), W * 0.80f, 14f * d)
        val gap = 10f * d
        val bw = min((W * 0.92f - gap) / 2f, 320f * d)
        val bh = 40f * d
        val x0 = (W - (bw * 2f + gap)) / 2f
        val y0 = 92f * d
        button(c, B_RESUME, x0, y0, x0 + bw, y0 + bh, "LANJUT", 0xFF2E7D32.toInt())
        button(c, B_SAVE, x0 + bw + gap, y0, x0 + bw * 2f + gap, y0 + bh, "SIMPAN GAME", 0xFF1565C0.toInt())
        val y1 = y0 + bh + gap
        button(c, B_SETTINGS_FROM_PAUSE, x0, y1, x0 + bw, y1 + bh, "PENGATURAN", 0xFF455A64.toInt())
        button(c, B_TIER_SCREEN, x0 + bw + gap, y1, x0 + bw * 2f + gap, y1 + bh, "TIER & PUSAKA", 0xFF00695C.toInt())
        val y2 = y1 + bh + gap
        button(c, B_TITLE, x0, y2, x0 + bw * 2f + gap, y2 + bh, "SIMPAN & KE JUDUL", 0xFF6A1B9A.toInt())
    }

    private fun drawDeadLandscape(c: Canvas) {
        val d = density
        rect(c, 0f, 0f, W, H, 0x99000000.toInt())
        text(c, "KAU TEWAS", W / 2f, H * 0.24f, 26f * d, 0xFFFF5252.toInt())
        text(c, "Bangkit di desa, tapi 15% gold melayang.", W / 2f, H * 0.37f, 11f * d, 0xFFEF9A9A.toInt())
        val gap = 12f * d
        val bw = min(W * 0.36f, 280f * d)
        val bh = 44f * d
        val x0 = (W - (bw * 2f + gap)) / 2f
        val y = H * 0.50f
        button(c, B_RESPAWN, x0, y, x0 + bw, y + bh, "BANGKIT KEMBALI", 0xFF2E7D32.toInt())
        button(c, B_TITLE, x0 + bw + gap, y, x0 + bw * 2f + gap, y + bh, "KE JUDUL UTAMA", 0xFF455A64.toInt())
    }

    private fun drawFishingLandscape(c: Canvas) {
        val d = density
        rect(c, 0f, 0f, W, H, 0xFF0E2233.toInt())
        for (i in 0..5) {
            rect(c, 0f, H * 0.72f + i * H * 0.048f, W, H * 0.76f + i * H * 0.048f,
                if (i % 2 == 0) 0xFF143A55.toInt() else 0xFF102F46.toInt())
        }
        circ(c, W * 0.9f, H * 0.14f, H * 0.07f, 0xFFF5E6A8.toInt())
        val f = fishing ?: return
        text(c, "MANCING", W / 2f, 24f * d, 17f * d, 0xFFB2EBF2.toInt())
        text(c, "Pancing: ${f.rod.name}", W / 2f, 42f * d, 10f * d, 0xFF90A4AE.toInt())
        val bw = min(W * 0.62f, 560f * d)
        val bx = (W - bw) / 2f
        val by = 76f * d
        val bh = 34f * d
        text(c, "Tap saat penanda kuning di zona hijau! (tengah zona = sempurna)", W / 2f, 66f * d, 9.5f * d, 0xFFCFD8DC.toInt())
        rrect(c, bx, by, bx + bw, by + bh, 10f * d, 0xFF102430.toInt())
        stroke.color = 0xFF90A4AE.toInt()
        stroke.strokeWidth = 2f * d
        c.drawRoundRect(RectF(bx, by, bx + bw, by + bh), 10f * d, 10f * d, stroke)
        val zl = bx + bw * f.zoneStart
        val zr = bx + bw * f.zoneEnd
        rrect(c, zl, by + 2f * d, zr, by + bh - 2f * d, 8f * d, 0xFF43A047.toInt())
        val mid = (zl + zr) / 2f
        val hw = (zr - zl) * 0.24f
        rrect(c, mid - hw, by + 2f * d, mid + hw, by + bh - 2f * d, 6f * d, 0xFFC6FF00.toInt())
        val mx = bx + bw * f.marker
        rect(c, mx - 3f * d, by - 7f * d, mx + 3f * d, by + bh + 7f * d, 0xFFFFF176.toInt())
        circ(c, mx, by - 11f * d, 5.5f * d, 0xFFFFF176.toInt())
        bar(c, bx, by + bh + 12f * d, bw, 6f * d, f.timeLeft / f.timeTotal, 0xFF4FC3F7.toInt(), 0xFF0F202B.toInt())
        text(c, "Sisa waktu ${f.timeLeft.toInt()} detik   •   Bonus langka pancing +${(f.bonusRare * 100f).toInt()}%", W / 2f, by + bh + 34f * d, 9.5f * d, 0xFF90A4AE.toInt())
        if (f.result != FishingSession.RESULT_NONE) {
            val top = H * 0.56f
            val pw = min(W * 0.6f, 520f * d)
            val px0 = (W - pw) / 2f
            rrect(c, px0, top, px0 + pw, top + 104f * d, 12f * d, 0xCC0F1B26.toInt())
            val col = if (f.result == FishingSession.RESULT_CAUGHT) 0xFF81C784.toInt() else 0xFFE57373.toInt()
            text(c, f.resultText, W / 2f, top + 24f * d, 13f * d, col)
            val fish = f.caught
            if (fish != null) {
                drawFishIcon(c, px0 + 44f * d, top + 52f * d, 15f * d, fish)
                text(c, "${fish.name}  •  ${FishCatalog.RARITY_NAME[fish.rarity]}  •  ${fish.price} G", W / 2f, top + 58f * d, 12f * d, FishCatalog.RARITY_COLOR[fish.rarity])
                text(c, if (f.perfect) "SEMPURNA! Bonus langka!" else "Tangkapan bagus!", W / 2f, top + 82f * d, 10f * d, 0xFFFFF59D.toInt())
            } else {
                text(c, "Coba lagi, pancing belum jodoh.", W / 2f, top + 62f * d, 11f * d, 0xFF90A4AE.toInt())
            }
            text(c, "tap untuk lanjut", W / 2f, top + 122f * d, 9f * d, 0xFF90A4AE.toInt())
        } else {
            text(c, "Tap layar untuk menarik!", W / 2f, H * 0.72f, 12f * d, 0xFFFFF59D.toInt())
        }
    }

    private fun drawShopLandscape(c: Canvas) {
        val d = density
        val p = state.player
        rect(c, 0f, 0f, W, H, 0xFF14202B.toInt())
        text(c, "TOKO: $shopNpcName", 14f * d, 24f * d, 14f * d, 0xFFFFE082.toInt(), Paint.Align.LEFT)
        text(c, "Gold: ${p.gold}", W - 14f * d, 24f * d, 14f * d, 0xFFFFD54F.toInt(), Paint.Align.RIGHT)
        val tabs = arrayOf("Pancing", "Jual Ikan", "Item", "Upgrade")
        val m = 10f * d
        val gap = 4f * d
        val tw = (W - m * 2f - gap * 3f) / 4f
        val ty = 32f * d
        val th = 28f * d
        for (i in 0 until 4) {
            val l = m + i * (tw + gap)
            button(c, B_TAB + i, l, ty, l + tw, ty + th, tabs[i],
                if (shopTab == i) 0xFF2E7D32.toInt() else 0xFF263B4C.toInt(), 10.5f)
        }
        val top = 68f * d
        val bhBtn = 40f * d
        val closeY = H - bhBtn - 8f * d
        when (shopTab) {
            0 -> {
                val colW = (W - m * 2f - gap) / 2f
                val rowH = 68f * d
                for (rod in FishCatalog.RODS) {
                    val col = rod.id % 2
                    val row = rod.id / 2
                    val l = m + col * (colW + gap)
                    val r = l + colW
                    val y = top + row * (rowH + 8f * d)
                    val owned = p.ownsRod(rod.id)
                    val equipped = owned && p.rodIndex == rod.id
                    rrect(c, l, y, r, y + rowH, 8f * d, 0xFF1D2C3C.toInt())
                    text(c, rod.name, l + 10f * d, y + 19f * d, 12f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                    text(c, "Harga ${rod.price} G  •  zona ${(rod.zone * 100f).toInt()}%  •  bonus langka +${(rod.rareBonus * 100f).toInt()}%",
                        l + 10f * d, y + 34f * d, 9f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
                    wrap(c, rod.desc, l + 10f * d, y + 50f * d, 8.5f * d, 0xFF78909C.toInt(), colW - 116f * d, 11f * d)
                    val bl = r - 96f * d
                    val br = r - 8f * d
                    if (equipped) {
                        rrect(c, bl, y + 16f * d, br, y + 54f * d, 8f * d, 0xFF37474F.toInt())
                        text(c, "DIPAKAI", (bl + br) / 2f, y + 40f * d, 10f * d, 0xFF90A4AE.toInt())
                    } else {
                        button(c, B_ROD + rod.id, bl, y + 16f * d, br, y + 54f * d,
                            if (owned) "PAKAI" else "BELI", if (owned) 0xFF1565C0.toInt() else 0xFF2E7D32.toInt(), 10.5f)
                    }
                }
            }
            1 -> {
                val sumH = 34f * d
                rrect(c, m, top, W - m, top + sumH, 8f * d, 0xFF1D2C3C.toInt())
                text(c, "Ikan di tas: ${p.totalFishValue()} G   •   Total tangkapan: ${p.totalFished}", m + 10f * d, top + 23f * d, 11f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                if (p.totalFishValue() > 0) {
                    button(c, B_SELLALL, W - m - 110f * d, top + 4f * d, W - m - 8f * d, top + sumH - 4f * d, "JUAL SEMUA", 0xFF2E7D32.toInt(), 10.5f)
                }
                val cols = 3
                val cgap = 6f * d
                val cellW = (W - m * 2f - cgap * (cols - 1)) / cols
                val cellH = 30f * d
                val listTop = top + sumH + 6f * d
                var idx = 0
                var any = false
                var hidden = 0
                for (i in FishCatalog.FISH.indices) {
                    if (p.fish[i] <= 0) continue
                    any = true
                    val f = FishCatalog.FISH[i]
                    val col = idx % cols
                    val row = idx / cols
                    val l = m + col * (cellW + cgap)
                    val y = listTop + row * (cellH + 2f * d)
                    if (y + cellH > closeY - 4f * d) {
                        hidden++
                        idx++
                        continue
                    }
                    val r = l + cellW
                    rrect(c, l, y, r, y + cellH, 6f * d, 0xFF1D2C3C.toInt())
                    text(c, "${f.name} x${p.fish[i]}", l + 8f * d, y + 12f * d, 9.5f * d, 0xFFECEFF1.toInt(), Paint.Align.LEFT)
                    text(c, "${FishCatalog.RARITY_NAME[f.rarity]}  •  ${f.price} G/ekor", l + 8f * d, y + 25f * d, 8f * d, FishCatalog.RARITY_COLOR[f.rarity], Paint.Align.LEFT)
                    button(c, B_SELLFISH + i, r - 58f * d, y + 4f * d, r - 4f * d, y + cellH - 4f * d, "JUAL 1", 0xFF1565C0.toInt(), 9f)
                    idx++
                }
                if (!any) text(c, "Tas ikan kosong. Pergi mancing ke kolam atau danau!", W / 2f, listTop + 40f * d, 11f * d, 0xFF90A4AE.toInt())
                else if (hidden > 0) text(c, "+$hidden jenis lain (pakai JUAL SEMUA atau layar potret)", W / 2f, closeY - 10f * d, 9f * d, 0xFF78909C.toInt())
            }
            2 -> {
                rrect(c, m, top, W - m, top + 56f * d, 8f * d, 0xFF1D2C3C.toInt())
                text(c, "Potion Penyembuh", m + 10f * d, top + 20f * d, 12f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                text(c, "Pulihkan 35% HP (Alchemy 52%). Punya: ${p.potions}", m + 10f * d, top + 36f * d, 9.5f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
                text(c, "Harga ${GameState.POTION_PRICE} G", m + 10f * d, top + 50f * d, 9.5f * d, 0xFFFFD54F.toInt(), Paint.Align.LEFT)
                button(c, B_POTION, W - m - 110f * d, top + 12f * d, W - m - 8f * d, top + 48f * d, "BELI", 0xFF2E7D32.toInt(), 10.5f)
            }
            else -> {
                val colW = (W - m * 2f - gap) / 2f
                val chh = 86f * d
                var l = m
                rrect(c, l, top, l + colW, top + chh, 8f * d, 0xFF1D2C3C.toInt())
                text(c, "Senjata Lv ${p.weaponLv}/${Player.MAX_EQUIP}", l + 10f * d, top + 22f * d, 12f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                text(c, "ATK ${p.attack} (tiap level +4 ATK, +2 MaxMP)", l + 10f * d, top + 38f * d, 9.5f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
                if (p.weaponLv >= Player.MAX_EQUIP) {
                    text(c, "SUDAH MAX", l + colW - 12f * d, top + 62f * d, 11f * d, 0xFFFFD54F.toInt(), Paint.Align.RIGHT)
                } else {
                    text(c, "Harga ${p.weaponUpgradeCost()} G", l + 10f * d, top + 62f * d, 9.5f * d, 0xFFFFD54F.toInt(), Paint.Align.LEFT)
                    button(c, B_WEAPON, l + colW - 104f * d, top + 42f * d, l + colW - 8f * d, top + 78f * d, "UPGRADE", 0xFF2E7D32.toInt(), 10.5f)
                }
                l = m + colW + gap
                rrect(c, l, top, l + colW, top + chh, 8f * d, 0xFF1D2C3C.toInt())
                text(c, "Armor Lv ${p.armorLv}/${Player.MAX_EQUIP}", l + 10f * d, top + 22f * d, 12f * d, 0xFFB2EBF2.toInt(), Paint.Align.LEFT)
                text(c, "DEF ${p.defense}, MaxHP ${p.maxHp} (tiap level +3 DEF, +8 HP)", l + 10f * d, top + 38f * d, 9.5f * d, 0xFF90A4AE.toInt(), Paint.Align.LEFT)
                if (p.armorLv >= Player.MAX_EQUIP) {
                    text(c, "SUDAH MAX", l + colW - 12f * d, top + 62f * d, 11f * d, 0xFFFFD54F.toInt(), Paint.Align.RIGHT)
                } else {
                    text(c, "Harga ${p.armorUpgradeCost()} G", l + 10f * d, top + 62f * d, 9.5f * d, 0xFFFFD54F.toInt(), Paint.Align.LEFT)
                    button(c, B_ARMOR, l + colW - 104f * d, top + 42f * d, l + colW - 8f * d, top + 78f * d, "UPGRADE", 0xFF2E7D32.toInt(), 10.5f)
                }
            }
        }
        button(c, B_SHOP_CLOSE, m, closeY, W - m, closeY + bhBtn, "TUTUP TOKO", 0xFF455A64.toInt())
    }

    /** Dipanggil MainActivity saat onPause, auto-save kalau lagi main. */
    fun saveIfPlaying() {
        if (screen == SCR_PLAY || screen == SCR_PAUSE || screen == SCR_TIER) state.save()
    }

    private fun resetPlayUi() {
        joyBatal()
        fishing = null
        fishingApplied = false
        uiMsg = ""
        uiMsgTimer = 0f
    }
}
