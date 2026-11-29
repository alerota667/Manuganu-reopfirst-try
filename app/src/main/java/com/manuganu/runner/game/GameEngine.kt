package com.manuganu.runner.game

import com.manuganu.runner.audio.SoundEffects
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * Fixed-timestep physics, collision, hazard rhythm, shadow projection, and particle simulation engine.
 */
class GameEngine(
    private val soundEffects: SoundEffects
) {
    class Particle {
        var active = false
        var x = 0f
        var y = 0f
        var z = 0f
        var vx = 0f
        var vy = 0f
        var vz = 0f
        var gravity = 0f
        var life = 0f
        var maxLife = 1f
        var size = 0.25f
        var r = 1f
        var g = 1f
        var b = 1f
    }

    class CrumbleState(val hazard: Hazard) {
        var triggered = false
        var fallen = false
        var timer = 0f
        var shakeOffsetX = 0f

        fun reset() {
            triggered = false
            fallen = false
            timer = 0f
            shakeOffsetX = 0f
        }
    }

    class CrusherState(val hazard: Hazard) {
        var currentBottomY = hazard.y
        var warningGlow = 0f
    }

    class PendulumState(val hazard: Hazard) {
        var angle = 0f
        var bobX = hazard.x
        var bobY = hazard.y - hazard.armLength
    }

    // Current level & runtime entity lists
    var currentLevel: LevelData = LevelRepository.levels[0]
        private set

    val crumbleStates = ArrayList<CrumbleState>()
    val crusherStates = ArrayList<CrusherState>()
    val pendulumStates = ArrayList<PendulumState>()
    val particles = Array(180) { Particle() }
    private var particleCursor = 0

    var collectedCoinsMask = BooleanArray(0)
        private set
    var collectedStarsMask = BooleanArray(3)
        private set
    var checkpointMask = BooleanArray(0)
        private set

    var coinsCount = 0
        private set
    var starsCount = 0
        private set

    // Runner kinematics (x,y = feet bottom-center)
    var playerX = 0f
        private set
    var playerY = 0.05f
        private set
    var playerZ = 0f
        private set
    var playerVx = 0f
        private set
    var playerVy = 0f
        private set
    var playerState = PlayerState.RUN
        private set
    var facingDir = 1f
        private set
    var onGround = false
        private set
    var airJumpsLeft = 1
        private set
    var wallNormalX = -1f
        private set

    // Responsive platformer timers
    private var coyoteTimer = 0f
    private var jumpBufferTimer = 0f
    private var rollBufferTimer = 0f
    private var rollTimer = 0f
    private var wallJumpLockTimer = 0f
    private var hurtTimer = 0f
    private var footstepTimer = 0f

    // Visual animation parameters consumed by GameRenderer
    var runCycle = 0f
        private set
    var somersaultAngle = 0f
        private set
    var scaleX = 1f
        private set
    var scaleY = 1f
        private set
    var scarfPhase = 0f
        private set
    var scarfTrailing = 1f
        private set

    // Ground-projected landing shadow disc
    var shadowY = 0f
        private set
    var shadowAlpha = 0f
        private set
    var shadowScale = 1f
        private set

    // Camera coordinates & shake
    var camX = 0f
        private set
    var camY = 3.2f
        private set
    var camZ = 14.5f
        private set
    var camTargetX = 0f
        private set
    var camTargetY = 1.8f
        private set
    private var camLeadX = 3.5f
    private var shakeTimer = 0f
    private var shakeAmp = 0f

    // Input flags (written from UI thread, consumed on GL thread)
    @Volatile var haltHeld = false
    @Volatile var haltToggled = false
    @Volatile var isPaused = false

    private var jumpQueued = false
    private var rollQueued = false

    private var respawnX = 0f
    private var respawnY = 0f
    var elapsedSeconds = 0f
        private set
    var worldTime = 0f
        private set
    private var accumulator = 0f
    private var hudBroadcastTimer = 0f

    var onSnapshot: ((GameSnapshot) -> Unit)? = null
    var onLevelCleared: ((levelId: Int, stars: Int, coins: Int, totalCoins: Int, timeSec: Float) -> Unit)? = null

    val playerHalfWidth = 0.34f
    val standingHeight = 1.65f
    val rollingHeight = 0.82f
    val currentHeight: Float
        get() = if (playerState == PlayerState.ROLL) rollingHeight else standingHeight

    private val isHalting: Boolean
        get() = haltHeld || haltToggled

    init {
        loadLevel(0)
    }

    fun loadLevel(levelId: Int) {
        val all = LevelRepository.levels
        currentLevel = all[levelId.coerceIn(0, all.lastIndex)]

        crumbleStates.clear()
        crusherStates.clear()
        pendulumStates.clear()
        for (h in currentLevel.hazards) {
            when (h.type) {
                HazardType.CRUMBLE -> crumbleStates.add(CrumbleState(h))
                HazardType.CRUSHER -> crusherStates.add(CrusherState(h))
                HazardType.PENDULUM -> pendulumStates.add(PendulumState(h))
                HazardType.SPIKE -> Unit
            }
        }

        collectedCoinsMask = BooleanArray(currentLevel.collectibles.size)
        collectedStarsMask = BooleanArray(3)
        checkpointMask = BooleanArray(currentLevel.checkpoints.size)
        coinsCount = 0
        starsCount = 0
        elapsedSeconds = 0f
        worldTime = 0f
        accumulator = 0f
        isPaused = false
        haltHeld = false
        haltToggled = false
        jumpQueued = false
        rollQueued = false

        for (p in particles) p.active = false

        respawnX = currentLevel.startX
        respawnY = currentLevel.startY
        resetPlayer(respawnX, respawnY)

        camLeadX = 3.5f
        camX = playerX + camLeadX
        camY = playerY + 3.1f
        camZ = 14.5f
        camTargetX = playerX + 2.4f
        camTargetY = playerY + 1.3f
        shakeTimer = 0f

        updateHazards(0f)
        updateShadowProjection()
        emitSnapshot()
    }

    fun restartLevel() {
        loadLevel(currentLevel.id)
    }

    fun requestJump() {
        jumpQueued = true
    }

    fun requestRoll() {
        rollQueued = true
    }

    fun toggleHaltMode() {
        haltToggled = !haltToggled
        if (haltToggled && onGround) {
            soundEffects.play(SoundEffects.Effect.HALT_CLICK)
            emitHaltSkid(playerX, playerY)
        }
        emitSnapshot()
    }

    fun setHaltHold(held: Boolean) {
        if (held && !haltHeld && onGround && abs(playerVx) > 2.2f) {
            soundEffects.play(SoundEffects.Effect.HALT_CLICK)
            emitHaltSkid(playerX, playerY)
        }
        if (held) {
            // Holding overrides toggle when released
            haltToggled = false
        }
        haltHeld = held
    }

    fun step(rawDeltaSec: Float) {
        if (isPaused) return
        val dtClamped = rawDeltaSec.coerceIn(0f, 0.05f)
        accumulator += dtClamped
        while (accumulator >= FIXED_DT) {
            fixedStep(FIXED_DT)
            accumulator -= FIXED_DT
        }
        hudBroadcastTimer += dtClamped
        if (hudBroadcastTimer >= 0.06f) {
            hudBroadcastTimer = 0f
            emitSnapshot()
        }
    }

    private fun fixedStep(dt: Float) {
        worldTime += dt
        updateHazards(dt)
        updateParticles(dt)
        if (shakeTimer > 0f) shakeTimer = max(0f, shakeTimer - dt)

        if (jumpQueued) {
            jumpBufferTimer = JUMP_BUFFER_SEC
            jumpQueued = false
        } else if (jumpBufferTimer > 0f) {
            jumpBufferTimer = max(0f, jumpBufferTimer - dt)
        }

        if (rollQueued) {
            rollBufferTimer = ROLL_BUFFER_SEC
            rollQueued = false
        } else if (rollBufferTimer > 0f) {
            rollBufferTimer = max(0f, rollBufferTimer - dt)
        }

        when (playerState) {
            PlayerState.HURT_RESPAWN -> {
                hurtTimer -= dt
                if (hurtTimer <= 0f) respawn()
                updateCamera(dt)
                return
            }

            PlayerState.LEVEL_COMPLETE -> {
                playerVx = damp(playerVx, 0f, 7f, dt)
                playerX += playerVx * dt
                runCycle += dt * 3f
                updateCamera(dt)
                return
            }

            else -> elapsedSeconds += dt
        }

        stepPlayerPhysics(dt)
        checkCollectiblesAndGoal()
        updateShadowProjection()
        updateCamera(dt)
    }

    private fun updateHazards(dt: Float) {
        for (p in pendulumStates) {
            val angle = p.hazard.maxAngleRad * sin(p.hazard.phaseOffset + worldTime * p.hazard.speedRad)
            p.angle = angle
            p.bobX = p.hazard.x + sin(angle) * p.hazard.armLength
            p.bobY = p.hazard.y - cos(angle) * p.hazard.armLength
        }

        for (c in crusherStates) {
            val cycle = c.hazard.cycleSeconds.coerceAtLeast(0.5f)
            val phase = ((worldTime + c.hazard.phaseOffset) / cycle) % 1f
            val liftFactor = when {
                phase < 0.30f -> {
                    c.warningGlow = if (phase > 0.20f) (phase - 0.20f) * 6f else 0.08f
                    1f
                }
                phase < 0.52f -> {
                    val t = (phase - 0.30f) / 0.22f
                    c.warningGlow = 0.65f + 0.35f * t
                    1f - t * t
                }
                phase < 0.75f -> {
                    c.warningGlow = 0.32f
                    0f
                }
                else -> {
                    val t = (phase - 0.75f) / 0.25f
                    c.warningGlow = 0.14f
                    t * (2f - t)
                }
            }
            c.currentBottomY = c.hazard.y + c.hazard.moveY * liftFactor
        }

        for (cr in crumbleStates) {
            if (!cr.triggered && !cr.fallen) continue
            if (!cr.fallen) {
                cr.timer -= dt
                cr.shakeOffsetX = sin(worldTime * 48f) * 0.06f
                if (cr.timer <= 0f) {
                    cr.fallen = true
                    cr.timer = cr.hazard.respawnSec
                    cr.shakeOffsetX = 0f
                    emitDust(cr.hazard.x + cr.hazard.width * 0.5f, cr.hazard.y, 8)
                }
            } else {
                cr.timer -= dt
                if (cr.timer <= 0f) cr.reset()
            }
        }
    }

    private fun stepPlayerPhysics(dt: Float) {
        val baseSpeed = currentLevel.runSpeed
        val wasGrounded = onGround

        if (onGround) {
            coyoteTimer = COYOTE_SEC
            airJumpsLeft = 1
        } else if (coyoteTimer > 0f) {
            coyoteTimer = max(0f, coyoteTimer - dt)
        }

        if (wallJumpLockTimer > 0f) {
            wallJumpLockTimer = max(0f, wallJumpLockTimer - dt)
        }

        if (playerState == PlayerState.ROLL) {
            rollTimer -= dt
            if (rollTimer <= 0f && !hasLowCeilingAbove(playerX, playerY)) {
                playerState = if (isHalting) PlayerState.HALT else PlayerState.RUN
            }
        }

        if (rollBufferTimer > 0f && onGround && playerState != PlayerState.ROLL) {
            rollBufferTimer = 0f
            haltToggled = false
            playerState = PlayerState.ROLL
            rollTimer = ROLL_SEC
            playerVx = baseSpeed * 1.16f
            facingDir = 1f
            scaleX = 1.20f
            scaleY = 0.72f
            soundEffects.play(SoundEffects.Effect.ROLL_WHOOSH)
            emitDust(playerX, playerY, 5)
        } else if (rollBufferTimer > 0f && !onGround) {
            playerVy = min(playerVy, -9.5f)
        }

        if (jumpBufferTimer > 0f) {
            when {
                playerState == PlayerState.WALL_SLIDE -> {
                    jumpBufferTimer = 0f
                    playerState = PlayerState.WALL_JUMP
                    playerVy = WALL_JUMP_VY
                    playerVx = wallNormalX * WALL_JUMP_VX
                    facingDir = if (wallNormalX >= 0f) 1f else -1f
                    wallJumpLockTimer = WALL_JUMP_LOCK_SEC
                    airJumpsLeft = 1
                    onGround = false
                    coyoteTimer = 0f
                    scaleX = 0.78f
                    scaleY = 1.24f
                    soundEffects.play(SoundEffects.Effect.WALL_JUMP)
                    emitDust(playerX - wallNormalX * 0.3f, playerY + 0.8f, 6)
                }

                onGround || coyoteTimer > 0f -> {
                    if (!(playerState == PlayerState.ROLL && hasLowCeilingAbove(playerX, playerY))) {
                        jumpBufferTimer = 0f
                        playerState = PlayerState.JUMP
                        playerVy = JUMP_VY
                        onGround = false
                        coyoteTimer = 0f
                        facingDir = 1f
                        scaleX = 0.80f
                        scaleY = 1.26f
                        soundEffects.play(SoundEffects.Effect.JUMP)
                        emitDust(playerX, playerY, 5)
                    }
                }

                airJumpsLeft > 0 -> {
                    jumpBufferTimer = 0f
                    airJumpsLeft--
                    playerState = PlayerState.DOUBLE_JUMP
                    playerVy = DOUBLE_JUMP_VY
                    somersaultAngle = 0f
                    scaleX = 0.84f
                    scaleY = 1.20f
                    soundEffects.play(SoundEffects.Effect.DOUBLE_JUMP)
                    emitAirRing(playerX, playerY)
                }
            }
        }

        if (wallJumpLockTimer <= 0f && playerState != PlayerState.WALL_SLIDE) {
            val targetVx = when {
                playerState == PlayerState.ROLL -> baseSpeed * 1.16f
                isHalting && onGround -> 0f
                isHalting && !onGround -> baseSpeed * 0.42f
                else -> baseSpeed
            }
            val accel = if (isHalting && onGround) 28f else if (onGround) 16f else 8f
            playerVx = damp(playerVx, targetVx, accel, dt)
        }

        playerVy += GRAVITY * dt
        if (playerState == PlayerState.WALL_SLIDE && playerVy < WALL_SLIDE_MAX_FALL) {
            playerVy = WALL_SLIDE_MAX_FALL
        } else if (playerVy < -24f) {
            playerVy = -24f
        }

        // X collision
        val nextX = playerX + playerVx * dt
        val hx = resolveX(nextX, playerY, currentHeight)
        playerX = hx.resolvedX

        var slidingOnWall = false
        if (!onGround && hx.hit && hx.climbable && playerVy < 1.8f) {
            slidingOnWall = true
            playerState = PlayerState.WALL_SLIDE
            wallNormalX = hx.normalX
            playerVx = 0f
            airJumpsLeft = 1
            facingDir = if (hx.normalX >= 0f) 1f else -1f
            if (footstepTimer <= 0f) {
                footstepTimer = 0.09f
                emitDust(playerX - hx.normalX * 0.3f, playerY + 0.9f, 2)
            }
        } else if (hx.hit) {
            playerVx = 0f
        }

        // Y collision
        val prevY = playerY
        val nextY = playerY + playerVy * dt
        val vyRes = resolveY(playerX, prevY, nextY, currentHeight)
        playerY = vyRes.resolvedY
        onGround = vyRes.landed

        if (vyRes.landed) {
            if (!wasGrounded && playerVy < -4f) {
                scaleX = 1.24f
                scaleY = 0.78f
                soundEffects.play(SoundEffects.Effect.LAND_THUD)
                emitDust(playerX, playerY, 5)
            }
            playerVy = 0f
            if (playerState != PlayerState.ROLL) {
                playerState = if (isHalting || abs(playerVx) < 0.8f) PlayerState.HALT else PlayerState.RUN
                facingDir = 1f
            }
        } else {
            if (vyRes.hitCeiling) playerVy = min(0f, playerVy)
            if (!slidingOnWall && playerState != PlayerState.ROLL) {
                if (playerVy < -0.6f && playerState != PlayerState.DOUBLE_JUMP && playerState != PlayerState.WALL_JUMP) {
                    playerState = PlayerState.FALL
                }
            }
        }

        scaleX = damp(scaleX, 1f, 14f, dt)
        scaleY = damp(scaleY, 1f, 14f, dt)
        scarfPhase += dt * (4.5f + abs(playerVx) * 1.15f)
        val scarfTarget = when (playerState) {
            PlayerState.HALT -> 0.15f
            PlayerState.WALL_SLIDE -> 0.25f
            else -> 1.0f
        }
        scarfTrailing = damp(scarfTrailing, scarfTarget, 10f, dt)

        if (playerState == PlayerState.RUN && onGround) {
            runCycle += dt * abs(playerVx) * 1.65f
            footstepTimer -= dt
            if (footstepTimer <= 0f) {
                footstepTimer = 0.22f
                emitDust(playerX, playerY, 2)
            }
        } else if (playerState == PlayerState.WALL_SLIDE) {
            footstepTimer -= dt
        }

        somersaultAngle = if (playerState == PlayerState.DOUBLE_JUMP) somersaultAngle + dt * 13.5f else 0f

        if (playerY < currentLevel.fallLimitY || overlapsAnyHazard()) {
            triggerHurt()
        }
    }

    private data class HorizResult(val resolvedX: Float, val hit: Boolean, val normalX: Float, val climbable: Boolean)
    private data class VertResult(val resolvedY: Float, val landed: Boolean, val hitCeiling: Boolean)

    private fun resolveX(targetX: Float, y: Float, h: Float): HorizResult {
        var rx = targetX
        var hit = false
        var normal = 0f
        var climbable = false
        val pBot = y + 0.08f
        val pTop = y + h - 0.08f

        for (plat in currentLevel.platforms) {
            if (pTop <= plat.bottomY || pBot >= plat.topY) continue
            if (rx + playerHalfWidth > plat.x && rx - playerHalfWidth < plat.rightX) {
                val leftPen = (rx + playerHalfWidth) - plat.x
                val rightPen = plat.rightX - (rx - playerHalfWidth)
                if (leftPen < rightPen) {
                    rx = plat.x - playerHalfWidth
                    normal = -1f
                } else {
                    rx = plat.rightX + playerHalfWidth
                    normal = 1f
                }
                hit = true
                if (plat.climbable || (plat.topY - plat.bottomY) >= 2.2f) climbable = true
            }
        }

        for (c in crusherStates) {
            val cTop = c.currentBottomY + c.hazard.height
            if (pTop <= c.currentBottomY + 0.10f || pBot >= cTop - 0.08f) continue
            val cLeft = c.hazard.x
            val cRight = c.hazard.x + c.hazard.width
            if (rx + playerHalfWidth > cLeft && rx - playerHalfWidth < cRight) {
                val leftPen = (rx + playerHalfWidth) - cLeft
                val rightPen = cRight - (rx - playerHalfWidth)
                rx = if (leftPen < rightPen) {
                    normal = -1f
                    cLeft - playerHalfWidth
                } else {
                    normal = 1f
                    cRight + playerHalfWidth
                }
                hit = true
            }
        }

        return HorizResult(rx, hit, normal, climbable)
    }

    private fun resolveY(x: Float, prevY: Float, targetY: Float, h: Float): VertResult {
        var ry = targetY
        var landed = false
        var ceiling = false
        val hw = playerHalfWidth - 0.04f

        for (plat in currentLevel.platforms) {
            if (x + hw <= plat.x || x - hw >= plat.rightX) continue
            if (playerVy <= 0f && prevY >= plat.topY - 0.18f && ry <= plat.topY) {
                ry = plat.topY
                landed = true
            } else if (playerVy > 0f && prevY + h <= plat.bottomY + 0.18f && ry + h >= plat.bottomY) {
                ry = plat.bottomY - h
                ceiling = true
            }
        }

        for (cr in crumbleStates) {
            if (cr.fallen) continue
            if (x + hw <= cr.hazard.x || x - hw >= cr.hazard.x + cr.hazard.width) continue
            if (playerVy <= 0f && prevY >= cr.hazard.y - 0.18f && ry <= cr.hazard.y) {
                ry = cr.hazard.y
                landed = true
                if (!cr.triggered) {
                    cr.triggered = true
                    cr.timer = cr.hazard.telegraphSec
                }
            }
        }

        for (c in crusherStates) {
            val cLeft = c.hazard.x
            val cRight = c.hazard.x + c.hazard.width
            if (x + hw <= cLeft || x - hw >= cRight) continue
            val cTop = c.currentBottomY + c.hazard.height
            if (playerVy <= 0f && prevY >= cTop - 0.28f && ry <= cTop) {
                ry = cTop
                landed = true
            }
        }

        return VertResult(ry, landed, ceiling)
    }

    private fun hasLowCeilingAbove(x: Float, y: Float): Boolean {
        val standTop = y + standingHeight - 0.04f
        val hw = playerHalfWidth - 0.04f
        for (plat in currentLevel.platforms) {
            if (x + hw <= plat.x || x - hw >= plat.rightX) continue
            if (plat.bottomY > y + 0.2f && plat.bottomY < standTop && plat.topY > y + 0.5f) {
                return true
            }
        }
        return false
    }

    private fun overlapsAnyHazard(): Boolean {
        val hw = playerHalfWidth * 0.85f
        val ph = currentHeight
        for (h in currentLevel.hazards) {
            if (h.type == HazardType.SPIKE) {
                if (playerX + hw > h.x + 0.12f && playerX - hw < h.x + h.width - 0.12f) {
                    if (playerY < h.y + h.height * 0.85f && playerY + ph > h.y + 0.05f) {
                        return true
                    }
                }
            }
        }

        val centerY = playerY + ph * 0.5f
        for (p in pendulumStates) {
            val dx = playerX - p.bobX
            val dy = centerY - p.bobY
            val r = 0.68f + 0.30f
            if (dx * dx + dy * dy < r * r) return true
        }

        for (c in crusherStates) {
            val cLeft = c.hazard.x + 0.08f
            val cRight = c.hazard.x + c.hazard.width - 0.08f
            if (playerX + hw > cLeft && playerX - hw < cRight) {
                if (playerY + ph > c.currentBottomY + 0.04f && playerY < c.currentBottomY + c.hazard.height * 0.65f) {
                    return true
                }
            }
        }
        return false
    }

    private fun triggerHurt() {
        if (playerState == PlayerState.HURT_RESPAWN) return
        playerState = PlayerState.HURT_RESPAWN
        hurtTimer = 0.65f
        playerVx = 0f
        playerVy = 0f
        shakeTimer = 0.35f
        shakeAmp = 0.42f
        soundEffects.play(SoundEffects.Effect.HAZARD_HIT)
        emitHitBurst(playerX, playerY)
        emitSnapshot()
    }

    private fun respawn() {
        for (cr in crumbleStates) cr.reset()
        haltToggled = false
        resetPlayer(respawnX, respawnY + 0.05f)
        camLeadX = 3.2f
        emitSnapshot()
    }

    private fun resetPlayer(x: Float, y: Float) {
        playerX = x
        playerY = y
        playerZ = 0f
        playerVx = currentLevel.runSpeed * 0.5f
        playerVy = 0f
        playerState = PlayerState.RUN
        facingDir = 1f
        onGround = false
        airJumpsLeft = 1
        coyoteTimer = 0f
        jumpBufferTimer = 0f
        rollBufferTimer = 0f
        rollTimer = 0f
        wallJumpLockTimer = 0f
        hurtTimer = 0f
        footstepTimer = 0f
        runCycle = 0f
        somersaultAngle = 0f
        scaleX = 1f
        scaleY = 1f
        scarfTrailing = 1f
    }

    private fun checkCollectiblesAndGoal() {
        val py = playerY + currentHeight * 0.5f
        currentLevel.collectibles.forEachIndexed { idx, col ->
            if (!collectedCoinsMask[idx]) {
                val dx = playerX - col.x
                val dy = py - col.y
                val threshold = if (col.type == CollectibleType.STAR) 1.15f else 0.92f
                if (dx * dx + dy * dy < threshold) {
                    collectedCoinsMask[idx] = true
                    if (col.type == CollectibleType.COIN) {
                        coinsCount++
                        soundEffects.play(SoundEffects.Effect.COIN_CHIME)
                        emitSparkles(col.x, col.y, 1.0f, 0.85f, 0.25f, 10)
                    } else if (col.starIndex in 0..2 && !collectedStarsMask[col.starIndex]) {
                        collectedStarsMask[col.starIndex] = true
                        starsCount++
                        soundEffects.play(SoundEffects.Effect.STAR_FANFARE)
                        emitSparkles(col.x, col.y, 0.35f, 0.95f, 1.0f, 18)
                        emitSnapshot()
                    }
                }
            }
        }

        currentLevel.checkpoints.forEachIndexed { idx, cp ->
            if (!checkpointMask[idx] && playerX >= cp.x - 0.5f) {
                checkpointMask[idx] = true
                respawnX = cp.x
                respawnY = cp.y
                soundEffects.play(SoundEffects.Effect.CHECKPOINT)
                emitSparkles(cp.x, cp.y + 1.2f, 0.3f, 1.0f, 0.6f, 16)
                emitSnapshot()
            }
        }

        if (playerX >= currentLevel.goalX && playerState != PlayerState.LEVEL_COMPLETE) {
            playerState = PlayerState.LEVEL_COMPLETE
            soundEffects.play(SoundEffects.Effect.LEVEL_CLEAR)
            emitSparkles(currentLevel.goalX, currentLevel.goalY + 1.8f, 1.0f, 0.88f, 0.35f, 26)
            emitSnapshot()
            onLevelCleared?.invoke(
                currentLevel.id,
                starsCount,
                coinsCount,
                currentLevel.totalCoins,
                elapsedSeconds
            )
        }
    }

    private fun updateShadowProjection() {
        var bestY = -100f
        for (plat in currentLevel.platforms) {
            if (playerX >= plat.x - 0.25f && playerX <= plat.rightX + 0.25f && plat.topY <= playerY + 0.12f) {
                if (plat.topY > bestY) bestY = plat.topY
            }
        }
        for (cr in crumbleStates) {
            if (cr.fallen) continue
            if (playerX >= cr.hazard.x - 0.25f && playerX <= cr.hazard.x + cr.hazard.width + 0.25f && cr.hazard.y <= playerY + 0.12f) {
                if (cr.hazard.y > bestY) bestY = cr.hazard.y
            }
        }
        for (c in crusherStates) {
            val cTop = c.currentBottomY + c.hazard.height
            if (playerX >= c.hazard.x - 0.2f && playerX <= c.hazard.x + c.hazard.width + 0.2f && cTop <= playerY + 0.12f) {
                if (cTop > bestY) bestY = cTop
            }
        }
        if (bestY <= -90f) {
            shadowAlpha = 0f
            return
        }
        val dist = max(0f, playerY - bestY)
        shadowY = bestY + 0.03f
        shadowAlpha = (0.68f - dist * 0.085f).coerceIn(0.12f, 0.68f)
        shadowScale = (1.0f - dist * 0.07f).coerceIn(0.42f, 1.05f)
    }

    private fun updateCamera(dt: Float) {
        val desiredLead = when (playerState) {
            PlayerState.HALT -> 1.5f
            PlayerState.WALL_SLIDE -> 1.4f
            else -> 3.6f
        }
        val desiredCamZ = if (playerState == PlayerState.HALT) 13.4f else 14.6f
        camLeadX = damp(camLeadX, desiredLead, 4.5f, dt)
        camZ = damp(camZ, desiredCamZ, 4.0f, dt)

        camX = damp(camX, playerX + camLeadX, 7.5f, dt)
        camY = damp(camY, max(2.2f, playerY + 3.1f), 6.0f, dt)
        camTargetX = damp(camTargetX, playerX + camLeadX * 0.72f, 8.5f, dt)
        camTargetY = damp(camTargetY, max(0.8f, playerY + 1.15f), 6.5f, dt)

        if (shakeTimer > 0f) {
            val decay = shakeTimer / 0.35f
            camX += sin(worldTime * 66f) * shakeAmp * decay
            camY += cos(worldTime * 54f) * shakeAmp * decay * 0.7f
        }
    }

    private fun updateParticles(dt: Float) {
        for (p in particles) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.vy += p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
        }
    }

    private fun emitDust(x: Float, y: Float, count: Int) {
        for (i in 0 until count) {
            spawnParticle(
                x + rand(-0.18f, 0.18f), y + 0.06f, rand(-0.18f, 0.18f),
                rand(-1.4f, -0.2f), rand(0.5f, 1.8f), rand(-0.7f, 0.7f),
                -2.0f, rand(0.24f, 0.42f), rand(0.22f, 0.36f),
                0.86f, 0.77f, 0.62f
            )
        }
    }

    private fun emitHaltSkid(x: Float, y: Float) {
        for (i in 0 until 7) {
            spawnParticle(
                x + rand(0f, 0.3f), y + 0.08f, rand(-0.2f, 0.2f),
                rand(1.2f, 3.6f), rand(0.6f, 2.2f), rand(-1.0f, 1.0f),
                -3.5f, rand(0.28f, 0.45f), rand(0.26f, 0.42f),
                0.94f, 0.84f, 0.64f
            )
        }
    }

    private fun emitAirRing(x: Float, y: Float) {
        val count = 12
        for (i in 0 until count) {
            val a = (i.toFloat() / count) * 6.2831855f
            spawnParticle(
                x, y + 0.15f, 0f,
                cos(a) * 3.4f, rand(-0.3f, 0.8f), sin(a) * 3.4f,
                -1.2f, 0.34f, 0.28f,
                0.78f, 0.94f, 1.0f
            )
        }
    }

    private fun emitSparkles(x: Float, y: Float, r: Float, g: Float, b: Float, count: Int) {
        for (i in 0 until count) {
            val a = rand(0f, 6.2831855f)
            val spd = rand(1.8f, 5.2f)
            spawnParticle(
                x, y, 0f,
                cos(a) * spd, rand(1.0f, 4.8f), sin(a) * spd,
                -6.0f, rand(0.32f, 0.56f), rand(0.24f, 0.42f),
                r, g, b
            )
        }
    }

    private fun emitHitBurst(x: Float, y: Float) {
        for (i in 0 until 20) {
            val a = rand(0f, 6.2831855f)
            val spd = rand(2.5f, 6.5f)
            spawnParticle(
                x, y + 0.6f, 0f,
                cos(a) * spd, rand(1.5f, 6.0f), sin(a) * spd,
                -12.0f, rand(0.35f, 0.64f), rand(0.28f, 0.48f),
                1.0f, rand(0.24f, 0.55f), 0.12f
            )
        }
    }

    private fun spawnParticle(
        x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        gravity: Float, maxLife: Float, size: Float,
        r: Float, g: Float, b: Float
    ) {
        val p = particles[particleCursor]
        particleCursor = (particleCursor + 1) % particles.size
        p.active = true
        p.x = x; p.y = y; p.z = z
        p.vx = vx; p.vy = vy; p.vz = vz
        p.gravity = gravity
        p.life = maxLife
        p.maxLife = maxLife
        p.size = size
        p.r = r; p.g = g; p.b = b
    }

    private fun emitSnapshot() {
        var mask = 0
        for (i in 0..2) if (collectedStarsMask[i]) mask = mask or (1 shl i)
        val prog = ((playerX - currentLevel.startX) / (currentLevel.goalX - currentLevel.startX)).coerceIn(0f, 1f)
        onSnapshot?.invoke(
            GameSnapshot(
                levelId = currentLevel.id,
                levelName = currentLevel.name,
                state = playerState,
                coins = coinsCount,
                totalCoins = currentLevel.totalCoins,
                starsMask = mask,
                progress = prog,
                elapsedSec = elapsedSeconds,
                haltToggled = haltToggled,
                checkpointReached = checkpointMask.any { it },
                levelComplete = playerState == PlayerState.LEVEL_COMPLETE
            )
        )
    }

    private fun damp(current: Float, target: Float, lambda: Float, dt: Float): Float {
        val f = 1f - exp(-lambda * dt)
        return current + (target - current) * f
    }

    private fun rand(min: Float, max: Float): Float = min + Random.nextFloat() * (max - min)

    companion object {
        private const val FIXED_DT = 1f / 60f
        private const val GRAVITY = -30.5f
        private const val JUMP_VY = 12.7f
        private const val DOUBLE_JUMP_VY = 11.4f
        private const val WALL_JUMP_VX = 7.9f
        private const val WALL_JUMP_VY = 12.5f
        private const val WALL_SLIDE_MAX_FALL = -2.4f
        private const val COYOTE_SEC = 0.12f
        private const val JUMP_BUFFER_SEC = 0.15f
        private const val ROLL_BUFFER_SEC = 0.15f
        private const val ROLL_SEC = 0.50f
        private const val WALL_JUMP_LOCK_SEC = 0.22f
    }
}
