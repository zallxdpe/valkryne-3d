package com.yourapp.webtv

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** FBO sederhana: texture RGBA (warna) + opsional renderbuffer depth. */
class GlFbo(val w: Int, val h: Int, withDepth: Boolean) {
    var fbo = 0
    var tex = 0
    var rb = 0

    init {
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0)
        tex = t[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val f = IntArray(1)
        GLES20.glGenFramebuffers(1, f, 0)
        fbo = f[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex, 0)
        if (withDepth) {
            val r = IntArray(1)
            GLES20.glGenRenderbuffers(1, r, 0)
            rb = r[0]
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, rb)
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, w, h)
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, rb)
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    fun bind() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glViewport(0, 0, w, h)
    }

    fun destroy() {
        if (fbo != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        if (tex != 0) GLES20.glDeleteTextures(1, intArrayOf(tex), 0)
        if (rb != 0) GLES20.glDeleteRenderbuffers(1, intArrayOf(rb), 0)
        fbo = 0; tex = 0; rb = 0
    }
}

/**
 * Renderer OpenGL ES 2.0 Valkryne 3D:
 *  - langit gradasi + matahari, dunia blok, entitas model kubus, awan bergerak, air berombak, rumput bergoyang
 *  - shadow map (MED/HIGH), bloom (MED/HIGH), god rays (HIGH), tonemap ACES + gamma + vignette
 *  - LOW: langsung ke layar tanpa FBO/post-processing (paling ringan untuk Galaxy A02s)
 */
class GlRenderer(private val view: GlView) : GLSurfaceView.Renderer, CubeSink {

    private val game get() = view.game

    // program
    private var pTerrain = 0
    private var pShadow = 0
    private var pSky = 0
    private var pBright = 0
    private var pBlur = 0
    private var pComp = 0
    private var builtQual = -1
    private val uni = HashMap<Int, HashMap<String, Int>>()
    private val att = HashMap<Int, HashMap<String, Int>>()

    // buffer
    private var fsqVbo = 0
    private var cloudChunk: GlChunk? = null

    // FBO
    private var shadowFbo: GlFbo? = null
    private var shadowSize = 0
    private var sceneFbo: GlFbo? = null
    private var bloomA: GlFbo? = null
    private var bloomB: GlFbo? = null
    private var viewW = 1
    private var viewH = 1

    // chunk dunia
    private var worldChunks: ArrayList<GlChunk> = ArrayList()
    private var dungeonChunks: ArrayList<GlChunk> = ArrayList()
    private var loadedArea = -1
    private var loadedFloor = -1
    private var worldRef: IntArray? = null
    private var chunksDirty = true

    // matriks kerja
    private val proj = FloatArray(16)
    private val viewM = FloatArray(16)
    private val vp = FloatArray(16)
    private val lightVP = FloatArray(16)
    private val ident = Mat4.identity(FloatArray(16))
    private val tmpM = FloatArray(16)

    // state frame
    private var lastNanos = 0L
    private var time = 0f
    private var shadowPass = false
    private var glOk = false
    private var brokenLogged = false

    // pelacak gerak pemain (animasi jalan kaki 3D)
    private var lastPX = 0f
    private var lastPZ = 0f
    private var walkAmt = 0f
    private var walkPhase = 0f
    private var hasLast = false

    private val fogWorld = floatArrayOf(0.70f, 0.85f, 0.97f)
    private val fogDungeon = floatArrayOf(0.10f, 0.06f, 0.14f)
    private val lightDir = floatArrayOf(0.42f, 0.80f, 0.42f)

    // ===================== hidup / mati =====================
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.02f, 0.04f, 0.07f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        val ll = sqrt(lightDir[0] * lightDir[0] + lightDir[1] * lightDir[1] + lightDir[2] * lightDir[2])
        lightDir[0] /= ll; lightDir[1] /= ll; lightDir[2] /= ll
        try {
            GlModels.buildCube()
            buildFsq()
            cloudChunk = GlWorld.buildClouds()
            compilePrograms(GameSettings.quality)
            glOk = true
        } catch (e: RuntimeException) {
            Log.e("ValkryneGL", "Gagal siapkan GL: ${e.message}")
            glOk = false
        }
        lastNanos = System.nanoTime()
        hasLast = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        viewW = width; viewH = height
        buildFbos()
    }

    private fun buildFsq() {
        // quad fullscreen: x,y, u,v
        val f = floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, -1f, 1f, 0f, 1f)
        val fb = ByteBuffer.allocateDirect(f.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(f).position(0)
        val h = IntArray(1)
        GLES20.glGenBuffers(1, h, 0)
        fsqVbo = h[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, fsqVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, f.size * 4, fb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun buildFbos() {
        sceneFbo?.destroy(); bloomA?.destroy(); bloomB?.destroy()
        sceneFbo = null; bloomA = null; bloomB = null
        if (GameSettings.usePostFx()) {
            val sc = GameSettings.renderScale()
            val sw = max(16, (viewW * sc).toInt())
            val sh = max(16, (viewH * sc).toInt())
            sceneFbo = GlFbo(sw, sh, true)
            val bd = if (GameSettings.quality >= GameSettings.Q_HIGH) 3 else 4
            val bw = max(8, sw / bd); val bh = max(8, sh / bd)
            bloomA = GlFbo(bw, bh, false)
            bloomB = GlFbo(bw, bh, false)
        }
    }

    private fun ensureShadowFbo() {
        val need = GameSettings.shadowSize()
        if (need == shadowSize) return
        shadowFbo?.destroy()
        shadowFbo = null
        shadowSize = need
        if (need > 0) shadowFbo = GlFbo(need, need, true)
    }

    // ===================== shader =====================
    private fun compilePrograms(q: Int) {
        val old = intArrayOf(pTerrain, pShadow, pSky, pBright, pBlur, pComp)
        for (p in old) if (p != 0) GLES20.glDeleteProgram(p)
        uni.clear(); att.clear()

        val defs = StringBuilder()
        if (GameSettings.shadowSize() > 0) defs.append("#define SHADOW_ON 1\n")
        if (GameSettings.pcfShadow()) defs.append("#define SHADOW_PCF 1\n")
        if (q >= GameSettings.Q_MED) defs.append("#define FANCY 1\n")

        pTerrain = link(defs.toString() + TERRAIN_VS, defs.toString() + TERRAIN_FS)
        pShadow = link(SHADOW_VS, SHADOW_FS)
        pSky = link(SKY_VS, SKY_FS)
        if (q >= GameSettings.Q_MED) {
            pBright = link(FSQ_VS, BRIGHT_FS)
            pBlur = link(FSQ_VS, BLUR_FS)
            val cdefs = if (GameSettings.useGodRays()) "#define RAYS_ON 1\n" else ""
            pComp = link(FSQ_VS, cdefs + COMP_FS)
        } else {
            pBright = 0; pBlur = 0; pComp = 0
        }
        builtQual = q
        ensureShadowFbo()
        if (GameSettings.usePostFx() && sceneFbo == null) buildFbos()
    }

    private fun U(p: Int, name: String): Int = uni.getOrPut(p) { HashMap() }.let { m ->
        m.getOrPut(name) { GLES20.glGetUniformLocation(p, name) }
    }

    private fun A(p: Int, name: String): Int = att.getOrPut(p) { HashMap() }.let { m ->
        m.getOrPut(name) { GLES20.glGetAttribLocation(p, name) }
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(s)
            GLES20.glDeleteShader(s)
            throw RuntimeException("compile: $log")
        }
        return s
    }

    private fun link(vs: String, fs: String): Int {
        val v = compile(GLES20.GL_VERTEX_SHADER, vs)
        val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v)
        GLES20.glAttachShader(p, f)
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        GLES20.glDeleteShader(v)
        GLES20.glDeleteShader(f)
        if (ok[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(p)
            GLES20.glDeleteProgram(p)
            throw RuntimeException("link: $log")
        }
        return p
    }

    // ===================== loop =====================
    override fun onDrawFrame(gl: GL10?) {
        val g = game
        if (!glOk) {
            if (!brokenLogged) { Log.e("ValkryneGL", "GL tidak siap"); brokenLogged = true }
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, max(1, viewW), max(1, viewH))
            GLES20.glClearColor(0.02f, 0.04f, 0.07f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            return
        }
        val now = System.nanoTime()
        if (lastNanos == 0L) lastNanos = now
        val elapsed = now - lastNanos
        if (!g.isGlActive) {
            lastNanos = now
            hasLast = false
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, viewW, viewH)
            GLES20.glClearColor(0.02f, 0.04f, 0.07f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            return
        }
        // throttle FPS 30 / 60
        if (elapsed < GameSettings.targetNanos() - 1_500_000L) return
        lastNanos = now
        val dt = (elapsed / 1_000_000_000f).coerceIn(0f, 0.12f)
        time += dt

        val st = g.state
        val q = GameSettings.quality
        if (q != builtQual) {
            try {
                compilePrograms(q)
                chunksDirty = true
            } catch (e: RuntimeException) {
                Log.e("ValkryneGL", "Gagal recompile GL: ${e.message}")
                glOk = false
                return
            }
        }
        val isDungeon = st.area == GameState.AREA_DUNGEON
        // chunk dunia
        val areaKey = if (isDungeon) 1000 + st.floorIndex else 0
        val tilesRef = if (isDungeon) null else st.worldTiles
        if (chunksDirty || loadedArea != areaKey || (!isDungeon && worldRef !== tilesRef)) {
            rebuildChunks(st, isDungeon)
            chunksDirty = false
        }

        val p = st.player
        val px = p.x / WorldMap.TILE
        val pz = p.y / WorldMap.TILE

        // animasi jalan
        val mdx = px - lastPX; val mdz = pz - lastPZ
        val moved = sqrt(mdx * mdx + mdz * mdz)
        if (hasLast && moved < 2f) {
            if (moved > 0.002f) {
                walkAmt = (walkAmt + dt * 8f).coerceAtMost(1f)
                walkPhase += moved * 11f
            } else walkAmt = (walkAmt - dt * 6f).coerceAtLeast(0f)
        } else walkAmt = 0f
        lastPX = px; lastPZ = pz; hasLast = true

        val aspect = viewW.toFloat() / viewH.toFloat()
        val rd = GameSettings.renderDistTiles().toFloat().let { if (isDungeon) minOf(it, 26f) else it }

        // kamera orbit sederhana mengelilingi pemain
        val tx = px; val ty = 1.0f; val tz = pz
        val cp = cos(Cam3D.pitch)
        val ex = tx + sin(Cam3D.yaw) * cp * Cam3D.dist
        val ey = ty + sin(Cam3D.pitch) * Cam3D.dist
        val ez = tz + cos(Cam3D.yaw) * cp * Cam3D.dist
        Mat4.perspective(proj, 56f, aspect, 0.25f, 160f)
        Mat4.lookAt(viewM, ex, ey, ez, tx, ty, tz, 0f, 1f, 0f)
        Mat4.mul(vp, proj, viewM)
        System.arraycopy(vp, 0, Cam3D.vp, 0, 16)
        Cam3D.screenW = viewW; Cam3D.screenH = viewH; Cam3D.valid = true

        // arah depan kamera untuk culling
        var fwdX = tx - ex; var fwdY = ty - ey; var fwdZ = tz - ez
        val fl = 1f / sqrt(fwdX * fwdX + fwdY * fwdY + fwdZ * fwdZ)
        fwdX *= fl; fwdY *= fl; fwdZ *= fl

        // ===== 1. pass bayangan =====
        val hasShadow = GameSettings.shadowSize() > 0 && shadowFbo != null
        if (hasShadow) {
            val lv = FloatArray(16)
            val shProj = FloatArray(16)
            // inti ortho bayangan mengikuti pemain (dibulatkan biar ga geser-geser tiap frame)
            val scx = kotlin.math.round(px); val scz = kotlin.math.round(pz)
            Mat4.lookAt(lv, scx + lightDir[0] * 40f, 0.6f + lightDir[1] * 40f, scz + lightDir[2] * 40f,
                scx, 0.6f, scz, 0f, 1f, 0f)
            val half = 18f
            Mat4.ortho(shProj, -half, half, -half, half, 4f, 90f)
            Mat4.mul(lightVP, shProj, lv)
            shadowFbo!!.bind()
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthFunc(GLES20.GL_LEQUAL)
            GLES20.glDepthMask(true)
            GLES20.glUseProgram(pShadow)
            GLES20.glUniformMatrix4fv(U(pShadow, "uVP"), 1, false, lightVP, 0)
            GLES20.glUniformMatrix4fv(U(pShadow, "uModel"), 1, false, ident, 0)
            shadowPass = true
            val chunks = if (isDungeon) dungeonChunks else worldChunks
            val srd = 17f
            for (ch in chunks) {
                if (!chunkVisible(ch, px, pz, fwdX, fwdZ, srd)) continue
                drawMesh(pShadow, ch)
            }
            // entitas dekat pemain ikut bayangan
            drawEntities(st, px, pz, fwdX, fwdZ, 10f, isDungeon)
            shadowPass = false
        }

        // ===== 2. pass utama =====
        val usePost = GameSettings.usePostFx() && sceneFbo != null && pComp != 0 && pBright != 0 && pBlur != 0
        val fog = if (isDungeon) fogDungeon else fogWorld
        if (usePost) sceneFbo!!.bind() else {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, viewW, viewH)
        }
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        GLES20.glClearColor(fog[0], fog[1], fog[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // posisi matahari di layar (uv 0..1)
        val sunUv = FloatArray(2)
        var sunVis = 0f
        if (!isDungeon) {
            val sx = tx + lightDir[0] * 100f; val sy = ty + lightDir[1] * 100f; val sz = tz + lightDir[2] * 100f
            val cx = vp[0] * sx + vp[4] * sy + vp[8] * sz + vp[12]
            val cy = vp[1] * sx + vp[5] * sy + vp[9] * sz + vp[13]
            val cw = vp[3] * sx + vp[7] * sy + vp[11] * sz + vp[15]
            if (cw > 0.01f) {
                sunUv[0] = cx / cw * 0.5f + 0.5f
                sunUv[1] = cy / cw * 0.5f + 0.5f
                if (sunUv[0] > -0.5f && sunUv[0] < 1.5f && sunUv[1] > -0.5f && sunUv[1] < 1.5f) sunVis = 1f
            }
        }

        // langit
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(pSky)
        GLES20.glUniform2f(U(pSky, "uSunPos"), if (sunVis > 0f) sunUv[0] else 0.5f, if (sunVis > 0f) sunUv[1] else -0.5f)
        GLES20.glUniform1f(U(pSky, "uDungeon"), if (isDungeon) 1f else 0f)
        GLES20.glUniform1f(U(pSky, "uAspect"), aspect)
        GLES20.glUniform1f(U(pSky, "uTime"), time)
        drawFsq(pSky)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)

        // dunia
        GLES20.glUseProgram(pTerrain)
        GLES20.glUniformMatrix4fv(U(pTerrain, "uVP"), 1, false, vp, 0)
        GLES20.glUniformMatrix4fv(U(pTerrain, "uModel"), 1, false, ident, 0)
        GLES20.glUniform3f(U(pTerrain, "uCam"), ex, ey, ez)
        GLES20.glUniform1f(U(pTerrain, "uTime"), time)
        GLES20.glUniform1f(U(pTerrain, "uSwayAmp"), 0.045f)
        GLES20.glUniformMatrix4fv(U(pTerrain, "uShadowVP"), 1, false, lightVP, 0)
        GLES20.glUniform3f(U(pTerrain, "uLightDir"), lightDir[0], lightDir[1], lightDir[2])
        GLES20.glUniform3f(U(pTerrain, "uFogColor"), fog[0], fog[1], fog[2])
        GLES20.glUniform1f(U(pTerrain, "uFogStart"), rd * 0.55f)
        GLES20.glUniform1f(U(pTerrain, "uFogEnd"), rd * 1.02f)
        GLES20.glUniform3f(U(pTerrain, "uTint"), 1f, 1f, 1f)
        GLES20.glUniform1f(U(pTerrain, "uEmitOver"), 0f)
        GLES20.glUniform1f(U(pTerrain, "uShadowOn"), if (hasShadow) 1f else 0f)
        GLES20.glUniform1f(U(pTerrain, "uShadowTexel"), 1f / max(1, shadowSize))
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowFbo?.tex ?: 0)
        GLES20.glUniform1i(U(pTerrain, "uShadowTex"), 0)
        GLES20.glUniform1f(U(pTerrain, "uFancy"), if (q >= GameSettings.Q_MED) 1f else 0f)

        val chunks = if (isDungeon) dungeonChunks else worldChunks
        for (ch in chunks) {
            if (!chunkVisible(ch, px, pz, fwdX, fwdZ, rd)) continue
            drawMesh(pTerrain, ch)
        }

        // entitas (pemain, monster, NPC, peti, proyektil, partikel)
        drawEntities(st, px, pz, fwdX, fwdZ, rd, isDungeon)

        // awan bergerak (dunia luar)
        val cl = cloudChunk
        if (!isDungeon && cl != null && cl.idxCount > 0) {
            GLES20.glUniform3f(U(pTerrain, "uTint"), 1f, 1f, 1f)
            GLES20.glUniform1f(U(pTerrain, "uEmitOver"), 0f)
            val drift = (time * 0.5f) % 32f - 16f
            Mat4.rel(tmpM, null, drift, 0f, -6f, 1f, 1f, 1f)
            GLES20.glUniformMatrix4fv(U(pTerrain, "uModel"), 1, false, tmpM, 0)
            // awan ga kena shadow & ga kena fog tebal: matikan lewat uniform (tetap dianggap jauh)
            drawMesh(pTerrain, cl)
            GLES20.glUniformMatrix4fv(U(pTerrain, "uModel"), 1, false, ident, 0)
        }

        // ===== 3. post-processing =====
        if (usePost) {
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthMask(false)
            // bright pass -> bloomA
            bloomA!!.bind()
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(pBright)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneFbo!!.tex)
            GLES20.glUniform1i(U(pBright, "uTex"), 0)
            GLES20.glUniform1f(U(pBright, "uThresh"), 0.72f)
            drawFsq(pBright)
            // blur separable
            val iters = if (q >= GameSettings.Q_HIGH) 2 else 1
            GLES20.glUseProgram(pBlur)
            for (it in 0 until iters) {
                bloomB!!.bind()
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomA!!.tex)
                GLES20.glUniform1i(U(pBlur, "uTex"), 0)
                GLES20.glUniform2f(U(pBlur, "uDir"), 1f / bloomA!!.w, 0f)
                drawFsq(pBlur)
                bloomA!!.bind()
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomB!!.tex)
                GLES20.glUniform2f(U(pBlur, "uDir"), 0f, 1f / bloomA!!.h)
                drawFsq(pBlur)
            }
            // komposit ke layar
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, viewW, viewH)
            GLES20.glUseProgram(pComp)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneFbo!!.tex)
            GLES20.glUniform1i(U(pComp, "uScene"), 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomA!!.tex)
            GLES20.glUniform1i(U(pComp, "uBloomTex"), 1)
            GLES20.glUniform2f(U(pComp, "uSunUV"), sunUv[0], sunUv[1])
            GLES20.glUniform1f(U(pComp, "uRaysStr"), if (sunVis > 0f && GameSettings.useGodRays()) 0.9f else 0f)
            GLES20.glUniform1f(U(pComp, "uBloomStr"), 0.55f)
            GLES20.glUniform1f(U(pComp, "uVig"), 0.35f)
            GLES20.glUniform2f(U(pComp, "uTexel"), 1f / viewW, 1f / viewH)
            GLES20.glUniform1f(U(pComp, "uTime"), time)
            drawFsq(pComp)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthMask(true)
        }
    }

    // ===================== chunk =====================
    private fun rebuildChunks(st: GameState, isDungeon: Boolean) {
        val free = IntArray(1)
        for (ch in worldChunks) { free[0] = ch.vbo; GLES20.glDeleteBuffers(1, free, 0); free[0] = ch.ibo; GLES20.glDeleteBuffers(1, free, 0) }
        worldChunks = ArrayList()
        worldRef = null
        val f = st.floor
        if (isDungeon) {
            loadedArea = 1000 + st.floorIndex
            loadedFloor = st.floorIndex
            if (f != null && loadedFloor == st.floorIndex) {
                for (ch in dungeonChunks) { free[0] = ch.vbo; GLES20.glDeleteBuffers(1, free, 0); free[0] = ch.ibo; GLES20.glDeleteBuffers(1, free, 0) }
                dungeonChunks = GlWorld.build(f.tiles, f.w, f.h, true)
            }
            // dunia dibangun ulang saat balik ke luar
        } else {
            loadedArea = 0
            for (ch in dungeonChunks) { free[0] = ch.vbo; GLES20.glDeleteBuffers(1, free, 0); free[0] = ch.ibo; GLES20.glDeleteBuffers(1, free, 0) }
            dungeonChunks = ArrayList()
            worldChunks = GlWorld.build(st.worldTiles, WorldMap.W, WorldMap.H, false)
            worldRef = st.worldTiles
        }
    }

    private fun chunkVisible(ch: GlChunk, px: Float, pz: Float, fx: Float, fz: Float, rd: Float): Boolean {
        val dx = ch.cx - px; val dz = ch.cz - pz
        val d2 = dx * dx + dz * dz
        val maxD = rd + ch.radius
        if (d2 > maxD * maxD) return false
        val d = sqrt(d2)
        if (d > ch.radius && (dx * fx + dz * fz) / d < -0.3f) return false
        return true
    }

    // ===================== gambar mesh =====================
    private fun bindMesh(p: Int, vbo: Int, ibo: Int?) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        val stride = Vtx.STRIDE * 4
        val ap = A(p, "aPos")
        if (ap >= 0) { GLES20.glEnableVertexAttribArray(ap); GLES20.glVertexAttribPointer(ap, 3, GLES20.GL_FLOAT, false, stride, 0) }
        val an = A(p, "aNormal")
        if (an >= 0) { GLES20.glVertexAttribPointer(an, 3, GLES20.GL_FLOAT, false, stride, 12); GLES20.glEnableVertexAttribArray(an) }
        val ac = A(p, "aColor")
        if (ac >= 0) { GLES20.glVertexAttribPointer(ac, 4, GLES20.GL_FLOAT, false, stride, 24); GLES20.glEnableVertexAttribArray(ac) }
        val ae = A(p, "aExtras")
        if (ae >= 0) { GLES20.glVertexAttribPointer(ae, 2, GLES20.GL_FLOAT, false, stride, 40); GLES20.glEnableVertexAttribArray(ae) }
        if (ibo != null) GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
    }

    private fun drawMesh(p: Int, ch: GlChunk) {
        bindMesh(p, ch.vbo, ch.ibo)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, ch.idxCount, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private fun drawFsq(p: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, fsqVbo)
        val ap = A(p, "aPos")
        if (ap >= 0) { GLES20.glEnableVertexAttribArray(ap); GLES20.glVertexAttribPointer(ap, 2, GLES20.GL_FLOAT, false, 16, 0) }
        val at = A(p, "aUV")
        if (at >= 0) { GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 16, 8); GLES20.glEnableVertexAttribArray(at) }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_FAN, 0, 4)
    }

    // CubeSink: dipakai GlModels untuk semua bagian model kotak
    override fun cube(model: FloatArray, color: Int, emit: Float) {
        if (shadowPass) {
            GLES20.glUniformMatrix4fv(U(pShadow, "uModel"), 1, false, model, 0)
            bindMesh(pShadow, GlModels.cubeVbo, null)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, GlModels.CUBE_VERTS)
        } else {
            GLES20.glUniformMatrix4fv(U(pTerrain, "uModel"), 1, false, model, 0)
            GLES20.glUniform3f(U(pTerrain, "uTint"), Vtx.cr(color), Vtx.cg(color), Vtx.cb(color))
            GLES20.glUniform1f(U(pTerrain, "uEmitOver"), emit)
            bindMesh(pTerrain, GlModels.cubeVbo, null)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, GlModels.CUBE_VERTS)
        }
    }

    // ===================== entitas =====================
    private fun visible(dx: Float, dz: Float, fx: Float, fz: Float, rd: Float): Boolean {
        val d2 = dx * dx + dz * dz
        if (d2 > (rd + 2f) * (rd + 2f)) return false
        val d = sqrt(d2)
        if (d > 3f && (dx * fx + dz * fz) / d < -0.45f) return false
        return true
    }

    private fun drawEntities(st: GameState, px: Float, pz: Float, fx: Float, fz: Float, rd: Float, isDungeon: Boolean) {
        val p = st.player
        // NPC
        if (!isDungeon && !shadowPass) {
            for (n in st.npcs) {
                val nx = n.x / WorldMap.TILE; val nz = n.y / WorldMap.TILE
                if (!visible(nx - px, nz - pz, fx, fz, rd)) continue
                val root = Mat4.rel(FloatArray(16), null, nx, 0f, nz, 1f, 1f, 1f, 180f - 20f * n.id)
                GlModels.drawNpc(this, root, n, time)
            }
        } else if (!isDungeon && shadowPass) {
            for (n in st.npcs) {
                val nx = n.x / WorldMap.TILE; val nz = n.y / WorldMap.TILE
                if (!visible(nx - px, nz - pz, fx, fz, rd)) continue
                val root = Mat4.rel(FloatArray(16), null, nx, 0f, nz, 1f, 1f, 1f, 180f - 20f * n.id)
                GlModels.drawNpc(this, root, n, time)
            }
        }
        // peti berkilau
        if (!shadowPass) {
            for (c in st.chestsHere()) {
                val cx = c.x / WorldMap.TILE; val cz = c.y / WorldMap.TILE
                if (!visible(cx - px, cz - pz, fx, fz, rd)) continue
                val root = Mat4.rel(FloatArray(16), null, cx, 0f, cz, 1.25f, 1.25f, 1.25f, 0f)
                GlModels.drawChest(this, root, c, st, time)
            }
        }
        // pemain
        val yawP = Math.toDegrees(atan2(p.facingX.toDouble(), p.facingY.toDouble()).toFloat().toDouble()).toFloat()
        val rootP = Mat4.rel(FloatArray(16), null, px, 0f, pz, 1f, 1f, 1f, yawP)
        GlModels.drawPlayer(this, rootP, p, time, walkPhase, walkAmt)
        // monster
        for (e in st.enemies) {
            if (!e.alive) continue
            val ex = e.x / WorldMap.TILE; val ez = e.y / WorldMap.TILE
            if (!visible(ex - px, ez - pz, fx, fz, rd)) continue
            val s = (e.type.radius / 15f).coerceIn(0.65f, 2.1f)
            val yawE = if (e.facing >= 0f) 90f else -90f
            val root = Mat4.rel(FloatArray(16), null, ex, 0.02f, ez, s, s, s, yawE)
            GlModels.drawEnemy(this, root, e, time)
        }
        if (shadowPass) return
        // proyektil
        for (pr in st.projectiles) {
            val wx = pr.x / WorldMap.TILE; val wz = pr.y / WorldMap.TILE
            if (!visible(wx - px, wz - pz, fx, fz, rd)) continue
            val sz = (pr.radius * 2f / WorldMap.TILE).coerceIn(0.14f, 0.6f)
            val yaw = Math.toDegrees(atan2(pr.vx.toDouble(), pr.vy.toDouble()).toFloat().toDouble()).toFloat()
            val h = if (pr.kind == Battle.PROJ_BOMB || pr.kind == Battle.PROJ_SKILL_BOMB) 0.7f + abs(sin(time * 9f + pr.x * 0.05f)) * 0.35f else 0.95f
            val root = Mat4.rel(FloatArray(16), null, wx, h, wz, sz, sz, sz, yaw)
            cube(root, if (pr.color == 0) 0xFFFFC107.toInt() else pr.color, 0.9f)
        }
        // partikel (kotak kecil yang mengecil seiring umur)
        for (pa in st.particles) {
            val wx = pa.x / WorldMap.TILE; val wz = pa.y / WorldMap.TILE
            if (!visible(wx - px, wz - pz, fx, fz, rd)) continue
            val k = (pa.life / max(0.01f, pa.maxLife)).coerceIn(0f, 1f)
            val sz = (pa.size / WorldMap.TILE * 1.8f * (0.35f + 0.65f * k)).coerceIn(0.05f, 0.35f)
            val h = 0.4f + 0.7f * abs(sin(pa.x * 0.11f + pa.y * 0.07f)) + 0.25f * (1f - k)
            val root = Mat4.rel(FloatArray(16), null, wx, h, wz, sz, sz, sz, time * 160f + pa.x)
            cube(root, pa.color, 0.65f)
        }
    }

    companion object {
        // ---------- GLSL ES 1.00 ----------
        private const val HDR = "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n"

        private const val TERRAIN_VS = """
uniform mat4 uVP;
uniform mat4 uModel;
uniform mat4 uShadowVP;
uniform float uTime;
uniform float uSwayAmp;
attribute vec3 aPos;
attribute vec3 aNormal;
attribute vec4 aColor;
attribute vec2 aExtras;
varying vec3 vColor;
varying vec3 vNormal;
varying vec3 vWorld;
varying float vEmit;
varying vec4 vShadowCoord;
void main() {
    vec3 p = aPos;
    if (aColor.a > 0.5) {
        p.y += sin(uTime * 1.7 + aPos.x * 1.1 + aPos.z * 0.9) * 0.045 + sin(uTime * 2.6 + aPos.x * 2.3 - aPos.z * 1.7) * 0.02;
    }
    vec4 wp = uModel * vec4(p, 1.0);
    float sway = aExtras.y;
    if (sway > 0.01) {
        float ph = uTime * 1.9 + wp.x * 0.45 + wp.z * 0.37;
        float k = max(wp.y - 0.4, 0.0) * sway;
        wp.x += sin(ph) * uSwayAmp * k;
        wp.z += cos(ph * 0.8) * uSwayAmp * 0.6 * k;
    }
    vWorld = wp.xyz;
    vNormal = normalize((uModel * vec4(aNormal, 0.0)).xyz);
    vColor = aColor.rgb;
    vEmit = aExtras.x;
    vShadowCoord = uShadowVP * wp;
    gl_Position = uVP * wp;
}
"""

        private const val TERRAIN_FS = HDR + """
varying vec3 vColor;
varying vec3 vNormal;
varying vec3 vWorld;
varying float vEmit;
varying vec4 vShadowCoord;
uniform vec3 uLightDir;
uniform vec3 uCam;
uniform vec3 uFogColor;
uniform float uFogStart;
uniform float uFogEnd;
uniform vec3 uTint;
uniform float uEmitOver;
uniform float uShadowOn;
uniform float uShadowTexel;
uniform float uFancy;
uniform sampler2D uShadowTex;
#ifdef SHADOW_ON
float unpackDepth(vec4 rgba) {
    const vec4 bitSh = vec4(1.0 / (256.0 * 65536.0), 1.0 / (256.0 * 256.0), 1.0 / 256.0, 1.0);
    return dot(rgba, bitSh);
}
float shadowFactor(vec4 sc) {
    vec3 c = sc.xyz / sc.w * 0.5 + 0.5;
    if (c.x < 0.0 || c.x > 1.0 || c.y < 0.0 || c.y > 1.0 || c.z > 1.0) return 1.0;
    float bias = 0.0018;
    float s = 0.0;
#ifdef SHADOW_PCF
    for (int i = -1; i <= 1; i++) {
        for (int j = -1; j <= 1; j++) {
            vec2 o = vec2(float(i), float(j)) * uShadowTexel;
            s += step(c.z - bias, unpackDepth(texture2D(uShadowTex, c.xy + o)));
        }
    }
    s /= 9.0;
#else
    s = step(c.z - bias, unpackDepth(texture2D(uShadowTex, c.xy)));
#endif
    return mix(0.50, 1.0, s);
}
#endif
void main() {
    vec3 base = vColor * uTint;
    vec3 n = normalize(vNormal);
    vec3 L = normalize(uLightDir);
    float ndl = max(dot(n, L), 0.0);
    float lit = ndl;
#ifdef SHADOW_ON
    if (uShadowOn > 0.5) lit *= shadowFactor(vShadowCoord);
#endif
    vec3 sunCol = vec3(1.0, 0.93, 0.80);
    vec3 skyCol = vec3(0.46, 0.61, 0.86);
    vec3 gndCol = vec3(0.42, 0.38, 0.32);
    vec3 amb = mix(gndCol, skyCol, n.y * 0.5 + 0.5) * 0.72;
    vec3 col = base * (amb + sunCol * lit * 0.78);
    // sisi yang membelakangi matahari tetap dapat sedikit pantulan langit
    col += base * vec3(0.10, 0.14, 0.20) * (1.0 - ndl) * 0.5;
    float em = max(vEmit, uEmitOver);
    col += base * em * 1.6;
    vec3 V = normalize(uCam - vWorld);
    float spec = pow(max(dot(n, normalize(L + V)), 0.0), 22.0) * lit * 0.16 * (1.0 - em);
    col += sunCol * spec;
    float d = length(uCam - vWorld);
    float f = clamp((d - uFogStart) / max(0.001, uFogEnd - uFogStart), 0.0, 1.0);
    col = mix(col, uFogColor, f * 0.9);
#ifndef FANCY
    col = sqrt(max(col, vec3(0.0)));
#endif
    gl_FragColor = vec4(col, 1.0);
}
"""

        private const val SHADOW_VS = """
uniform mat4 uVP;
uniform mat4 uModel;
attribute vec3 aPos;
void main() { gl_Position = uVP * uModel * vec4(aPos, 1.0); }
"""

        private const val SHADOW_FS = HDR + """
void main() {
    const vec4 bitSh = vec4(256.0 * 65536.0, 256.0 * 256.0, 256.0, 1.0);
    const vec4 bitMsk = vec4(1.0 / 256.0, 1.0 / 256.0, 1.0 / 256.0, 0.0);
    vec4 res = fract(gl_FragCoord.z * bitSh);
    res -= res.yzww * bitMsk;
    gl_FragColor = res;
}
"""

        private const val SKY_VS = """
attribute vec2 aPos;
varying vec2 vP;
void main() { vP = aPos; gl_Position = vec4(aPos, 0.999, 1.0); }
"""

        private const val SKY_FS = HDR + """
varying vec2 vP;
uniform vec2 uSunPos;
uniform float uDungeon;
uniform float uAspect;
uniform float uTime;
void main() {
    float y = clamp(vP.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 topC = mix(vec3(0.16, 0.44, 0.92), vec3(0.07, 0.04, 0.13), uDungeon);
    vec3 horC = mix(vec3(0.72, 0.86, 0.98), vec3(0.28, 0.13, 0.38), uDungeon);
    vec3 col = mix(horC, topC, pow(y, 0.72));
    vec2 sp = vec2((uSunPos.x * 2.0 - 1.0) * uAspect, uSunPos.y * 2.0 - 1.0);
    vec2 dv = vec2(vP.x * uAspect, vP.y) - sp;
    float g = exp(-dot(dv, dv) * 6.0);
    col += vec3(1.0, 0.92, 0.75) * g * 0.9 * (1.0 - uDungeon);
    gl_FragColor = vec4(col, 1.0);
}
"""

        private const val FSQ_VS = """
attribute vec2 aPos;
attribute vec2 aUV;
varying vec2 vUV;
void main() { vUV = aUV; gl_Position = vec4(aPos, 0.0, 1.0); }
"""

        private const val BRIGHT_FS = HDR + """
varying vec2 vUV;
uniform sampler2D uTex;
uniform float uThresh;
void main() {
    vec3 c = texture2D(uTex, vUV).rgb;
    float l = max(c.r, max(c.g, c.b));
    float k = smoothstep(uThresh, uThresh + 0.25, l);
    gl_FragColor = vec4(c * k, 1.0);
}
"""

        private const val BLUR_FS = HDR + """
varying vec2 vUV;
uniform sampler2D uTex;
uniform vec2 uDir;
void main() {
    vec3 c = texture2D(uTex, vUV).rgb * 0.227027;
    c += texture2D(uTex, vUV + uDir * 1.384615).rgb * 0.316216;
    c += texture2D(uTex, vUV - uDir * 1.384615).rgb * 0.316216;
    c += texture2D(uTex, vUV + uDir * 3.230769).rgb * 0.070270;
    c += texture2D(uTex, vUV - uDir * 3.230769).rgb * 0.070270;
    gl_FragColor = vec4(c, 1.0);
}
"""

        private const val COMP_FS = HDR + """
varying vec2 vUV;
uniform sampler2D uScene;
uniform sampler2D uBloomTex;
uniform vec2 uSunUV;
uniform float uBloomStr;
uniform float uRaysStr;
uniform float uVig;
uniform float uTime;
vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}
void main() {
    vec3 col = texture2D(uScene, vUV).rgb;
    vec3 bl = texture2D(uBloomTex, vUV).rgb;
    col += bl * uBloomStr;
#ifdef RAYS_ON
    if (uRaysStr > 0.001) {
        vec2 dir = uSunUV - vUV;
        vec2 delta = dir * (0.62 / 12.0);
        vec2 uv = vUV;
        float w = 1.0;
        vec3 acc = vec3(0.0);
        for (int i = 0; i < 12; i++) {
            uv += delta;
            vec2 cu = clamp(uv, vec2(0.0), vec2(1.0));
            acc += texture2D(uBloomTex, cu).rgb * w;
            w *= 0.90;
        }
        acc /= 12.0;
        col += acc * uRaysStr;
    }
#endif
    col = aces(col * 1.05);
    col = pow(max(col, vec3(0.0)), vec3(1.0 / 2.2));
    float vd = length(vUV - vec2(0.5));
    col *= 1.0 - uVig * smoothstep(0.35, 0.85, vd);
    gl_FragColor = vec4(col, 1.0);
}
"""
    }
}
