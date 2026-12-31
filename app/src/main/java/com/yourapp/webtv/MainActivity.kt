package com.yourapp.webtv

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout

/**
 * MainActivity Valkryne 3D.
 * Susunan lapisan (dari belakang ke depan):
 *   1. GlView  (GLSurfaceView, OpenGL ES 2.0) -> dunia 3D blocky, langit, bayangan, bloom
 *   2. GameView (Canvas transparan)           -> HUD, joystick, tombol, layar menu/shop/dll
 *
 * GameView tetap menangani seluruh logika & sentuhan; GlRenderer hanya menggambar dunia 3D
 * berdasarkan state GameView (lihat GlRenderer.onDrawFrame).
 */
class MainActivity : Activity() {

    private var gameView: GameView? = null
    private var glView: GlView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)

        val gv = GameView(this)
        gv.setBackgroundColor(Color.TRANSPARENT) // overlay: jangan menutup dunia 3D di belakangnya
        val gl = GlView(this, gv)
        gameView = gv
        glView = gl

        root.addView(gl, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(gv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        glView?.onResumeGl()
        gameView?.requestFocus()
        gameView?.invalidate()
    }

    override fun onPause() {
        super.onPause()
        gameView?.saveIfPlaying()
        glView?.onPauseGl()
    }

    override fun onDestroy() {
        glView = null
        gameView = null
        super.onDestroy()
    }
}
