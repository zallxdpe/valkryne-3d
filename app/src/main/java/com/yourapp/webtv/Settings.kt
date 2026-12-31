package com.yourapp.webtv

import android.content.Context

/**
 * Pengaturan grafik (Low / Medium / High) dan FPS (30 / 60) untuk Valkryne 3D.
 * Disimpan di SharedPreferences "rpg_fantasi_settings".
 *
 * Efek 3D yang diatur otomatis:
 *  - LOW  : tanpa shadow map, tanpa bloom/god ray, rumput tipis, jarak pandang 22 tile.
 *  - MED  : shadow map 512, bloom, rumput sedang, jarak pandang 34 tile, render scale 72%.
 *  - HIGH : shadow map 1024 + PCF, bloom + god rays, rumput penuh, jarak 48 tile, render 100%.
 * FPS 30 / 60 membatasi game loop + render GL.
 */
object GameSettings {
    const val PREFS_NAME = "rpg_fantasi_settings"

    const val Q_LOW = 0
    const val Q_MED = 1
    const val Q_HIGH = 2

    var quality: Int = Q_MED
    var fps: Int = 30
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        val p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        quality = p.getInt("quality", Q_MED).coerceIn(0, 2)
        fps = if (p.getInt("fps", 30) == 60) 60 else 30
        loaded = true
    }

    fun save(ctx: Context) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt("quality", quality)
            .putInt("fps", fps)
            .apply()
    }

    fun qualityLabel(q: Int = quality): String = when (q) {
        Q_LOW -> "LOW"
        Q_MED -> "MEDIUM"
        else -> "HIGH"
    }

    // ---- Efek 2D HUD ----
    fun maxParticles(): Int = when (quality) {
        Q_LOW -> 16
        Q_MED -> 48
        else -> 110
    }

    fun drawShadows(): Boolean = quality >= Q_MED
    fun drawTileDetail(): Boolean = quality >= Q_MED
    fun waterAnimated(): Boolean = quality >= Q_MED
    fun drawMinimap(): Boolean = quality >= Q_MED
    fun drawGlow(): Boolean = quality >= Q_HIGH
    fun drawFogVignette(): Boolean = quality >= Q_HIGH

    // ---- Efek 3D (OpenGL ES) ----
    fun renderDistTiles(): Int = when (quality) {
        Q_LOW -> 22
        Q_MED -> 34
        else -> 48
    }

    /** 0 = tanpa shadow map. */
    fun shadowSize(): Int = when (quality) {
        Q_LOW -> 0
        Q_MED -> 512
        else -> 1024
    }

    fun pcfShadow(): Boolean = quality >= Q_HIGH
    fun usePostFx(): Boolean = quality >= Q_MED
    fun useBloom(): Boolean = quality >= Q_MED
    fun useGodRays(): Boolean = quality >= Q_HIGH

    /** Skala resolusi render internal (scene FBO). LOW langsung ke layar. */
    fun renderScale(): Float = when (quality) {
        Q_LOW -> 1f
        Q_MED -> 0.72f
        else -> 1f
    }

    /** Kerapatan rumput liar / bunga / detail tile (0..1). */
    fun grassDensity(): Float = when (quality) {
        Q_LOW -> 0.10f
        Q_MED -> 0.45f
        else -> 0.85f
    }

    fun detailPatterns(): Boolean = quality >= Q_MED
    fun waterWaves(): Boolean = quality >= Q_MED
    fun entityShadowBlob(): Boolean = true
    fun maxVisibleEnemies(): Int = when (quality) {
        Q_LOW -> 14
        Q_MED -> 22
        else -> 30
    }

    fun targetNanos(): Long = 1_000_000_000L / fps.toLong()
}
