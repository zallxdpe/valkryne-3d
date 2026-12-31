package com.yourapp.webtv

import kotlin.math.abs
import kotlin.random.Random

/**
 * Mini-game mancing: ada penanda yang bolak-balik di bar 0..1.
 * Tap pas saat penanda ada di zona hijau -> dapat ikan.
 * Tap di tengah zona hijau -> "Sempurna" (bonus peluang ikan langka).
 * Kualitas pancing menentukan lebar zona hijau, kecepatan penanda, dan bonus ikan langka.
 */
class FishingSession(val rod: Rod, val bonusRare: Float) {
    var marker: Float = 0.5f
    var direction: Float = 1f
    var zoneStart: Float = 0.3f
    val zoneWidth: Float = rod.zone
    var timeLeft: Float = 9f
    val timeTotal: Float = 9f

    var result: Int = RESULT_NONE          // 0 = masih main, 1 = dapat, 2 = kabur, 3 = kehabisan waktu
    var resultText: String = ""
    var resultTimer: Float = 0f
    var caught: FishType? = null
    var perfect: Boolean = false

    private val rnd = Random(System.nanoTime())

    init {
        zoneStart = 0.08f + rnd.nextFloat() * (0.92f - zoneWidth - 0.08f)
        marker = 0.1f + rnd.nextFloat() * 0.8f
        direction = if (rnd.nextBoolean()) 1f else -1f
    }

    val zoneEnd: Float get() = zoneStart + zoneWidth
    val finished: Boolean get() = result != RESULT_NONE && resultTimer <= 0f

    fun update(dt: Float) {
        if (result == RESULT_NONE) {
            val speed = rod.speed * 0.9f
            marker += direction * speed * dt
            if (marker >= 1f) {
                marker = 1f
                direction = -1f
            } else if (marker <= 0f) {
                marker = 0f
                direction = 1f
            }
            timeLeft -= dt
            if (timeLeft <= 0f) {
                timeLeft = 0f
                result = RESULT_TIMEOUT
                resultText = "Kehabisan waktu! Ikan lolos..."
                resultTimer = 1.6f
            }
        } else {
            resultTimer -= dt
        }
    }

    /** Dipanggil saat layar di-tap. True kalau tap kali ini menentukan hasil. */
    fun tap(): Boolean {
        if (result != RESULT_NONE) return false
        val inZone = marker >= zoneStart && marker <= zoneEnd
        if (inZone) {
            perfect = abs(marker - (zoneStart + zoneWidth * 0.5f)) <= zoneWidth * 0.24f
            caught = FishCatalog.pickFish(rnd, rod, bonusRare, perfect)
            result = RESULT_CAUGHT
            resultText = if (perfect) "TARIKAN SEMPURNA!" else "Dapat ikan!"
        } else {
            result = RESULT_ESCAPED
            resultText = "Terlalu cepat! Ikan kabur..."
        }
        resultTimer = 1.8f
        return true
    }

    companion object {
        const val RESULT_NONE = 0
        const val RESULT_CAUGHT = 1
        const val RESULT_ESCAPED = 2
        const val RESULT_TIMEOUT = 3
    }
}
