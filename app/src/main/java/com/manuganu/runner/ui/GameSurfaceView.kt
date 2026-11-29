package com.manuganu.runner.ui

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.KeyEvent
import com.manuganu.runner.audio.SoundEffects
import com.manuganu.runner.game.GameEngine
import com.manuganu.runner.game.GameSnapshot
import com.manuganu.runner.render.GameRenderer

/**
 * Custom GLSurfaceView hosting the GameEngine, OpenGL ES GameRenderer, and native AudioTrack SoundEffects.
 * Safely dispatches UI input events onto the GL thread via queueEvent.
 */
class GameSurfaceView(context: Context) : GLSurfaceView(context) {

    val soundEffects = SoundEffects()
    val engine = GameEngine(soundEffects)
    private val renderer = GameRenderer(engine)

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        isFocusable = true
        isFocusableInTouchMode = true
    }

    fun setListeners(
        onSnapshot: (GameSnapshot) -> Unit,
        onLevelCleared: (levelId: Int, stars: Int, coins: Int, totalCoins: Int, timeSec: Float) -> Unit
    ) {
        engine.onSnapshot = onSnapshot
        engine.onLevelCleared = onLevelCleared
    }

    fun loadLevel(levelId: Int) {
        queueEvent { engine.loadLevel(levelId) }
    }

    fun restartLevel() {
        queueEvent { engine.restartLevel() }
    }

    fun setPaused(paused: Boolean) {
        queueEvent { engine.isPaused = paused }
    }

    fun setHaltHold(held: Boolean) {
        queueEvent { engine.setHaltHold(held) }
    }

    fun toggleHalt() {
        queueEvent { engine.toggleHaltMode() }
    }

    fun triggerJump() {
        queueEvent { engine.requestJump() }
    }

    fun triggerRoll() {
        queueEvent { engine.requestRoll() }
    }

    fun setMuted(muted: Boolean) {
        soundEffects.isMuted = muted
    }

    override fun onPause() {
        engine.isPaused = true
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
    }

    fun releaseResources() {
        queueEvent { renderer.release() }
        soundEffects.release()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event?.repeatCount == 0) {
            when (keyCode) {
                KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> {
                    triggerJump()
                    return true
                }
                KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT -> {
                    setHaltHold(true)
                    return true
                }
                KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_D -> {
                    triggerRoll()
                    return true
                }
                KeyEvent.KEYCODE_R -> {
                    restartLevel()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT -> {
                setHaltHold(false)
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }
}
