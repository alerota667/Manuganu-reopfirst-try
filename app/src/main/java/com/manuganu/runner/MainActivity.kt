package com.manuganu.runner

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.manuganu.runner.game.GameSnapshot
import com.manuganu.runner.game.LevelRepository
import com.manuganu.runner.game.PlayerState
import com.manuganu.runner.ui.GameSurfaceView
import java.util.Locale

/**
 * Full-screen immersive landscape Activity hosting the native OpenGL ES GameSurfaceView
 * and responsive multi-touch HUD, Level Select, and Level Complete overlays.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var surfaceView: GameSurfaceView
    private lateinit var prefs: SharedPreferences

    // HUD views
    private lateinit var hudTitle: TextView
    private lateinit var hudStateLabel: TextView
    private lateinit var hudCoins: TextView
    private lateinit var hudTime: TextView
    private lateinit var hudProgress: ProgressBar
    private val starViews = ArrayList<TextView>(3)
    private lateinit var muteButton: TextView
    private lateinit var haltLockButton: TextView

    // Overlays
    private lateinit var levelSelectOverlay: FrameLayout
    private lateinit var levelCardsRow: LinearLayout
    private lateinit var levelCompleteOverlay: FrameLayout
    private lateinit var completeTitle: TextView
    private lateinit var completeStats: TextView
    private lateinit var completeStarsText: TextView
    private lateinit var nextLevelButton: TextView

    private var isMuted = false
    private var completedLevelId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableImmersiveFullscreen()

        prefs = getSharedPreferences("manuganu_runner_prefs", Context.MODE_PRIVATE)
        isMuted = prefs.getBoolean("muted", false)

        val root = FrameLayout(this)

        surfaceView = GameSurfaceView(this).apply {
            setMuted(isMuted)
        }
        root.addView(
            surfaceView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        root.addView(buildGameHud())
        levelSelectOverlay = buildLevelSelectOverlay()
        root.addView(levelSelectOverlay)
        levelCompleteOverlay = buildLevelCompleteOverlay()
        root.addView(levelCompleteOverlay)

        setContentView(root)

        surfaceView.setListeners(
            onSnapshot = { snap -> runOnUiThread { updateHud(snap) } },
            onLevelCleared = { levelId, stars, coins, totalCoins, timeSec ->
                runOnUiThread {
                    saveLevelProgress(levelId, stars, coins, timeSec)
                    showLevelComplete(levelId, stars, coins, totalCoins, timeSec)
                }
            }
        )

        // Start paused on Level Select so user chooses a stage cleanly
        showLevelSelect()
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveFullscreen()
        surfaceView.onResume()
        if (levelSelectOverlay.visibility != View.VISIBLE &&
            levelCompleteOverlay.visibility != View.VISIBLE
        ) {
            surfaceView.setPaused(false)
        }
    }

    override fun onPause() {
        surfaceView.setPaused(true)
        surfaceView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        surfaceView.releaseResources()
        super.onDestroy()
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun roundedBg(fillColor: Int, strokeColor: Int, radiusDp: Int, strokeDp: Int = 1): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeDp > 0) setStroke(dp(strokeDp), strokeColor)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildGameHud(): FrameLayout {
        val hud = FrameLayout(this)

        // --- TOP HUD BAR ---
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = roundedBg(Color.argb(165, 16, 20, 29), Color.argb(65, 255, 255, 255), 14)
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        hudTitle = TextView(this).apply {
            text = "Sunlit Ruins"
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
        }
        hudStateLabel = TextView(this).apply {
            text = "RUN"
            setTextColor(Color.rgb(251, 191, 36))
            textSize = 11f
            typeface = Typeface.MONOSPACE
        }
        titleCol.addView(hudTitle)
        titleCol.addView(hudStateLabel)
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f))

        // Progress bar + time
        val progCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(10), 0)
        }
        hudProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 0
        }
        hudTime = TextView(this).apply {
            text = "00.0s"
            setTextColor(Color.rgb(203, 213, 225))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
        }
        progCol.addView(hudProgress, LinearLayout.LayoutParams(dp(150), dp(8)))
        progCol.addView(hudTime)
        topBar.addView(progCol, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Coins & 3 Stars
        val statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(10), 0)
        }
        hudCoins = TextView(this).apply {
            text = "Coins 0/20"
            setTextColor(Color.rgb(253, 224, 71))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(12), 0)
        }
        statsRow.addView(hudCoins)

        starViews.clear()
        for (i in 0..2) {
            val s = TextView(this).apply {
                text = "★"
                textSize = 18f
                setTextColor(Color.argb(90, 255, 255, 255))
                setPadding(dp(2), 0, dp(2), 0)
            }
            starViews.add(s)
            statsRow.addView(s)
        }
        topBar.addView(statsRow)

        // Action buttons: Mute, Restart, Levels
        muteButton = makeHeaderBtn(if (isMuted) "Muted" else "Audio") {
            isMuted = !isMuted
            prefs.edit().putBoolean("muted", isMuted).apply()
            surfaceView.setMuted(isMuted)
            muteButton.text = if (isMuted) "Muted" else "Audio"
        }
        val restartBtn = makeHeaderBtn("Restart") {
            levelCompleteOverlay.visibility = View.GONE
            surfaceView.restartLevel()
            surfaceView.setPaused(false)
        }
        val levelsBtn = makeHeaderBtn("Levels") {
            showLevelSelect()
        }

        topBar.addView(muteButton, headerBtnParams())
        topBar.addView(restartBtn, headerBtnParams())
        topBar.addView(levelsBtn, headerBtnParams())

        val topParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP
            setMargins(dp(14), dp(10), dp(14), 0)
        }
        hud.addView(topBar, topParams)

        // --- BOTTOM MULTI-TOUCH CONTROLS ---
        // Left: Hold-to-Halt + Lock Toggle
        val leftControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }

        val haltBtn = makeActionPad(
            label = "HALT",
            subLabel = "HOLD TO STOP",
            baseColor = Color.argb(195, 217, 119, 6),
            pressedColor = Color.argb(235, 245, 158, 11),
            widthDp = 128,
            heightDp = 96
        ) { pressed ->
            surfaceView.setHaltHold(pressed)
        }

        haltLockButton = TextView(this).apply {
            text = "LOCK"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(Color.argb(170, 30, 41, 59), Color.argb(110, 255, 255, 255), 14)
            setOnClickListener { surfaceView.toggleHalt() }
        }

        leftControls.addView(haltBtn)
        leftControls.addView(
            haltLockButton,
            LinearLayout.LayoutParams(dp(58), dp(48)).apply {
                leftMargin = dp(10)
            }
        )

        val leftParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            setMargins(dp(20), 0, 0, dp(18))
        }
        hud.addView(leftControls, leftParams)

        // Right: Roll + Jump
        val rightControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }

        val rollBtn = makeActionPad(
            label = "ROLL",
            subLabel = "DUCK / SLIDE",
            baseColor = Color.argb(190, 14, 116, 144),
            pressedColor = Color.argb(235, 6, 182, 212),
            widthDp = 98,
            heightDp = 82
        ) { pressed ->
            if (pressed) surfaceView.triggerRoll()
        }

        val jumpBtn = makeActionPad(
            label = "JUMP",
            subLabel = "2X / WALL",
            baseColor = Color.argb(195, 22, 163, 74),
            pressedColor = Color.argb(235, 34, 197, 94),
            widthDp = 124,
            heightDp = 98
        ) { pressed ->
            if (pressed) surfaceView.triggerJump()
        }

        rightControls.addView(rollBtn)
        rightControls.addView(
            jumpBtn,
            LinearLayout.LayoutParams(dp(124), dp(98)).apply {
                leftMargin = dp(12)
            }
        )

        val rightParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            setMargins(0, 0, dp(20), dp(18))
        }
        hud.addView(rightControls, rightParams)

        return hud
    }

    private fun makeHeaderBtn(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = roundedBg(Color.argb(190, 51, 65, 85), Color.argb(90, 255, 255, 255), 10)
            setOnClickListener { onClick() }
        }
    }

    private fun headerBtnParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            leftMargin = dp(6)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeActionPad(
        label: String,
        subLabel: String,
        baseColor: Int,
        pressedColor: Int,
        widthDp: Int,
        heightDp: Int,
        onPressChange: (Boolean) -> Unit
    ): LinearLayout {
        val pad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(heightDp))
            background = roundedBg(baseColor, Color.argb(140, 255, 255, 255), 18, strokeDp = 2)
        }
        val mainTxt = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val subTxt = TextView(this).apply {
            text = subLabel
            setTextColor(Color.argb(215, 255, 255, 255))
            textSize = 9f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
        }
        pad.addView(mainTxt)
        pad.addView(subTxt)

        pad.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.background = roundedBg(pressedColor, Color.WHITE, 18, strokeDp = 2)
                    v.scaleX = 0.94f
                    v.scaleY = 0.94f
                    onPressChange(true)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.background = roundedBg(baseColor, Color.argb(140, 255, 255, 255), 18, strokeDp = 2)
                    v.scaleX = 1f
                    v.scaleY = 1f
                    onPressChange(false)
                    true
                }
                else -> false
            }
        }
        return pad
    }

    private fun buildLevelSelectOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(215, 11, 15, 23))
            isClickable = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))
        }

        val title = TextView(this).apply {
            text = "MANUGANU RUNNER"
            setTextColor(Color.WHITE)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "Tactical Stop-and-Go 3D Platformer · Select a Stage"
            setTextColor(Color.rgb(148, 163, 184))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(18))
        }
        container.addView(title)
        container.addView(subtitle)

        levelCardsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        container.addView(levelCardsRow)

        val controlsHint = TextView(this).apply {
            text = "Controls: Hold HALT (or tap LOCK) to stop at traps · JUMP (tap again mid-air for Double Jump / tap on walls to Wall-Climb) · ROLL under low stone lintels"
            setTextColor(Color.rgb(148, 163, 184))
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(18), dp(24), 0)
        }
        container.addView(controlsHint)

        overlay.addView(
            container,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        return overlay
    }

    private fun refreshLevelCards() {
        levelCardsRow.removeAllViews()
        for (lvl in LevelRepository.levels) {
            val unlocked = lvl.id == 0 || prefs.getBoolean("level_${lvl.id}_unlocked", false)
            val bestStars = prefs.getInt("level_${lvl.id}_stars", 0)
            val bestCoins = prefs.getInt("level_${lvl.id}_coins", 0)
            val bestTime = prefs.getFloat("level_${lvl.id}_time", 0f)

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = roundedBg(
                    if (unlocked) Color.rgb(24, 32, 48) else Color.rgb(18, 22, 32),
                    if (unlocked) Color.rgb(245, 158, 11) else Color.rgb(51, 65, 85),
                    16
                )
            }

            val numTxt = TextView(this).apply {
                text = "STAGE 0${lvl.id + 1}"
                setTextColor(if (unlocked) Color.rgb(245, 158, 11) else Color.rgb(100, 116, 139))
                textSize = 11f
                typeface = Typeface.MONOSPACE
            }
            val nameTxt = TextView(this).apply {
                text = lvl.name
                setTextColor(Color.WHITE)
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(4), 0, dp(2))
            }
            val subTxt = TextView(this).apply {
                text = lvl.subtitle
                setTextColor(Color.rgb(148, 163, 184))
                textSize = 11f
                setPadding(0, 0, 0, dp(10))
            }
            val starsTxt = TextView(this).apply {
                text = buildString {
                    for (s in 0..2) append(if (s < bestStars) "★ " else "☆ ")
                }.trim()
                setTextColor(Color.rgb(250, 204, 21))
                textSize = 18f
            }
            val metaTxt = TextView(this).apply {
                val timeStr = if (bestTime > 0f) String.format(Locale.US, "%.1fs", bestTime) else "--"
                text = "Coins $bestCoins/${lvl.totalCoins} · Best $timeStr"
                setTextColor(Color.rgb(203, 213, 225))
                textSize = 11f
                typeface = Typeface.MONOSPACE
                setPadding(0, dp(6), 0, dp(12))
            }

            val playBtn = TextView(this).apply {
                text = if (unlocked) "PLAY STAGE" else "LOCKED"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = roundedBg(
                    if (unlocked) Color.rgb(217, 119, 6) else Color.rgb(51, 65, 85),
                    Color.TRANSPARENT,
                    10,
                    0
                )
                if (unlocked) {
                    setOnClickListener { startLevel(lvl.id) }
                }
            }

            card.addView(numTxt)
            card.addView(nameTxt)
            card.addView(subTxt)
            card.addView(starsTxt)
            card.addView(metaTxt)
            card.addView(playBtn)

            levelCardsRow.addView(
                card,
                LinearLayout.LayoutParams(dp(215), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(8), 0, dp(8), 0)
                }
            )
        }
    }

    private fun buildLevelCompleteOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(210, 10, 14, 22))
            visibility = View.GONE
            isClickable = true
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))
            background = roundedBg(Color.rgb(24, 32, 48), Color.rgb(245, 158, 11), 20, strokeDp = 2)
        }

        completeTitle = TextView(this).apply {
            text = "STAGE COMPLETE"
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
        }
        completeStarsText = TextView(this).apply {
            text = "★ ★ ★"
            setTextColor(Color.rgb(250, 204, 21))
            textSize = 30f
            setPadding(0, dp(8), 0, dp(6))
        }
        completeStats = TextView(this).apply {
            text = "Coins 0/20 · Time 0.0s"
            setTextColor(Color.rgb(203, 213, 225))
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setPadding(0, 0, 0, dp(18))
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val replayBtn = makeHeaderBtn("Replay") {
            levelCompleteOverlay.visibility = View.GONE
            surfaceView.restartLevel()
            surfaceView.setPaused(false)
        }
        val menuBtn = makeHeaderBtn("Stages") {
            levelCompleteOverlay.visibility = View.GONE
            showLevelSelect()
        }
        nextLevelButton = TextView(this).apply {
            text = "Next Stage"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(9), dp(16), dp(9))
            background = roundedBg(Color.rgb(22, 163, 74), Color.TRANSPARENT, 10, 0)
            setOnClickListener {
                val nextId = (completedLevelId + 1).coerceAtMost(LevelRepository.levels.lastIndex)
                startLevel(nextId)
            }
        }

        btnRow.addView(replayBtn, headerBtnParams())
        btnRow.addView(menuBtn, headerBtnParams())
        btnRow.addView(nextLevelButton, headerBtnParams())

        card.addView(completeTitle)
        card.addView(completeStarsText)
        card.addView(completeStats)
        card.addView(btnRow)

        overlay.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER
            }
        )
        return overlay
    }

    private fun startLevel(levelId: Int) {
        levelSelectOverlay.visibility = View.GONE
        levelCompleteOverlay.visibility = View.GONE
        surfaceView.loadLevel(levelId)
        surfaceView.setPaused(false)
    }

    private fun showLevelSelect() {
        surfaceView.setPaused(true)
        refreshLevelCards()
        levelCompleteOverlay.visibility = View.GONE
        levelSelectOverlay.visibility = View.VISIBLE
    }

    private fun showLevelComplete(levelId: Int, stars: Int, coins: Int, totalCoins: Int, timeSec: Float) {
        completedLevelId = levelId
        val levelName = LevelRepository.levels.getOrNull(levelId)?.name ?: "Stage"
        completeTitle.text = "$levelName Cleared!"
        completeStarsText.text = buildString {
            for (i in 0..2) append(if (i < stars) "★ " else "☆ ")
        }.trim()
        completeStats.text = String.format(Locale.US, "Coins %d/%d · Time %.1fs", coins, totalCoins, timeSec)
        nextLevelButton.visibility =
            if (levelId < LevelRepository.levels.lastIndex) View.VISIBLE else View.GONE
        levelCompleteOverlay.visibility = View.VISIBLE
    }

    private fun saveLevelProgress(levelId: Int, stars: Int, coins: Int, timeSec: Float) {
        val editor = prefs.edit()
        if (stars > prefs.getInt("level_${levelId}_stars", 0)) {
            editor.putInt("level_${levelId}_stars", stars)
        }
        if (coins > prefs.getInt("level_${levelId}_coins", 0)) {
            editor.putInt("level_${levelId}_coins", coins)
        }
        val prevTime = prefs.getFloat("level_${levelId}_time", 0f)
        if (prevTime <= 0f || timeSec < prevTime) {
            editor.putFloat("level_${levelId}_time", timeSec)
        }
        if (levelId + 1 < LevelRepository.levels.size) {
            editor.putBoolean("level_${levelId + 1}_unlocked", true)
        }
        editor.apply()
    }

    private fun updateHud(snap: GameSnapshot) {
        hudTitle.text = snap.levelName
        hudStateLabel.text = when (snap.state) {
            PlayerState.HALT -> "HALTED"
            PlayerState.WALL_SLIDE -> "WALL SLIDE"
            PlayerState.DOUBLE_JUMP -> "DOUBLE JUMP"
            PlayerState.ROLL -> "ROLL"
            PlayerState.HURT_RESPAWN -> "RESPAWNING"
            else -> snap.state.name
        }
        hudCoins.text = "Coins ${snap.coins}/${snap.totalCoins}"
        hudTime.text = String.format(Locale.US, "%.1fs", snap.elapsedSec)
        hudProgress.progress = (snap.progress * 1000f).toInt()

        for (i in 0..2) {
            val earned = (snap.starsMask and (1 shl i)) != 0
            starViews[i].setTextColor(
                if (earned) Color.rgb(250, 204, 21) else Color.argb(85, 255, 255, 255)
            )
        }

        haltLockButton.background = roundedBg(
            if (snap.haltToggled) Color.rgb(217, 119, 6) else Color.argb(170, 30, 41, 59),
            if (snap.haltToggled) Color.WHITE else Color.argb(110, 255, 255, 255),
            14
        )
    }
}
