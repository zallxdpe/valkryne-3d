package com.yourapp.webtv

import android.content.Context
import android.opengl.GLSurfaceView

/**
 * GLSurfaceView untuk dunia 3D Valkryne (OpenGL ES 2.0).
 * Dipasang DI BELAKANG GameView (overlay HUD transparan) di dalam FrameLayout MainActivity.
 */
class GlView(context: Context, val game: GameView) : GLSurfaceView(context) {

    private val renderer = GlRenderer(this)

    init {
        setEGLContextClientVersion(2)
        // RGBA 8888 + depth 16 bit eksplisit (aman untuk perangkat Adreno/Mali kelas bawah)
        setEGLConfigChooser(8, 8, 8, 0, 16, 0)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun onResumeGl() {
        onResume()
        requestRender()
    }

    fun onPauseGl() {
        onPause()
    }
}
