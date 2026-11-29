package com.manuganu.runner.render

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.manuganu.runner.game.CollectibleType
import com.manuganu.runner.game.GameEngine
import com.manuganu.runner.game.HazardType
import com.manuganu.runner.game.PlayerState
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * OpenGL ES 2.0/3.0 Renderer implementing fixed-timestep engine stepping,
 * perspective camera + look-at tracking, articulated runner animation,
 * parallax scenery, hazards, ground shadow projection, and pooled particles.
 */
class GameRenderer(
    private val engine: GameEngine
) : GLSurfaceView.Renderer {

    private val shaders = ShaderProgram()
    private val meshes = MeshFactory()

    // Pre-allocated matrices to keep per-frame allocations at zero
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val tempMatrix = FloatArray(16)
    private val invMatrix = FloatArray(16)
    private val normalMatrix = FloatArray(9)

    private var lastFrameNanos = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glClearColor(0.08f, 0.10f, 0.14f, 1f)

        shaders.init()
        meshes.initAll()
        lastFrameNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 46f, aspect, 0.3f, 160f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0.016f else (now - lastFrameNanos) / 1_000_000_000f
        lastFrameNanos = now

        engine.step(dt)

        val level = engine.currentLevel
        val theme = level.theme

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Sky backdrop gradient
        drawSky(theme.skyTop.r, theme.skyTop.g, theme.skyTop.b,
            theme.skyHorizon.r, theme.skyHorizon.g, theme.skyHorizon.b,
            theme.sunColor.r, theme.sunColor.g, theme.sunColor.b)

        // 2. Camera View-Projection matrix
        Matrix.setLookAtM(
            viewMatrix, 0,
            engine.camX, engine.camY, engine.camZ,
            engine.camTargetX, engine.camTargetY, 0f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // 3. Setup shared world lighting & fog uniforms
        GLES20.glUseProgram(shaders.worldProgram)
        GLES20.glUniform3f(shaders.wLightDirLoc, theme.sunDir[0], theme.sunDir[1], theme.sunDir[2])
        GLES20.glUniform3f(shaders.wLightColorLoc, theme.sunColor.r, theme.sunColor.g, theme.sunColor.b)
        GLES20.glUniform3f(shaders.wSkyAmbLoc, theme.ambientSky.r, theme.ambientSky.g, theme.ambientSky.b)
        GLES20.glUniform3f(shaders.wGroundAmbLoc, theme.ambientGround.r, theme.ambientGround.g, theme.ambientGround.b)
        GLES20.glUniform3f(shaders.wFogColorLoc, theme.fogColor.r, theme.fogColor.g, theme.fogColor.b)
        GLES20.glUniform1f(shaders.wFogDensityLoc, theme.fogDensity)
        GLES20.glUniform3f(shaders.wCamPosLoc, engine.camX, engine.camY, engine.camZ)

        // 4. Parallax background arches & pillars
        drawParallaxScenery()

        // 5. Platforms & wall-climb markers
        for (plat in level.platforms) {
            if (abs(plat.x + plat.width * 0.5f - engine.camX) > 48f) continue
            val col = if (plat.isMetallic) theme.metalColor else theme.platformColor
            drawBox(
                plat.x + plat.width * 0.5f,
                plat.bottomY + plat.height * 0.5f,
                0f,
                plat.width, plat.height, plat.depth,
                col.r, col.g, col.b,
                roughness = if (plat.isMetallic) 0.35f else 0.78f,
                grain = if (plat.isMetallic) 9.0f else 4.5f
            )
            if (plat.hasTopTrim) {
                drawBox(
                    plat.x + plat.width * 0.5f,
                    plat.topY - 0.10f,
                    0f,
                    plat.width + 0.08f, 0.22f, plat.depth + 0.14f,
                    theme.trimColor.r, theme.trimColor.g, theme.trimColor.b,
                    roughness = 0.65f, grain = 5.5f
                )
            }
            if (plat.climbable) {
                // Visual climbing grip grooves along vertical face
                val gripCount = (plat.height / 1.4f).toInt().coerceAtLeast(2)
                for (g in 0 until gripCount) {
                    val gy = plat.bottomY + 0.8f + g * 1.35f
                    if (gy < plat.topY - 0.3f) {
                        drawBox(
                            plat.x + plat.width * 0.5f, gy, 0f,
                            plat.width + 0.10f, 0.16f, plat.depth + 0.10f,
                            theme.metalColor.r, theme.metalColor.g, theme.metalColor.b,
                            roughness = 0.4f
                        )
                    }
                }
            }
        }

        // 6. Crumbling bridges
        for (cr in engine.crumbleStates) {
            if (cr.fallen) continue
            val h = cr.hazard
            val warn = if (cr.triggered) 0.35f else 0f
            drawBox(
                h.x + h.width * 0.5f + cr.shakeOffsetX,
                h.y - h.height * 0.5f,
                0f,
                h.width, h.height, h.depth,
                theme.platformColor.r * 0.88f, theme.platformColor.g * 0.80f, theme.platformColor.b * 0.75f,
                emissiveR = warn * 0.85f, emissiveG = warn * 0.32f, emissiveB = 0f,
                roughness = 0.88f
            )
        }

        // 7. Rhythmic Crushers
        for (c in engine.crusherStates) {
            val h = c.hazard
            val cy = c.currentBottomY + h.height * 0.5f
            drawBox(
                h.x + h.width * 0.5f, cy, 0f,
                h.width, h.height, h.depth,
                theme.metalColor.r * 0.72f, theme.metalColor.g * 0.72f, theme.metalColor.b * 0.76f,
                emissiveR = theme.hazardGlow.r * c.warningGlow * 0.35f,
                emissiveG = theme.hazardGlow.g * c.warningGlow * 0.35f,
                emissiveB = theme.hazardGlow.b * c.warningGlow * 0.35f,
                roughness = 0.32f
            )
            // Warning bottom band
            drawBox(
                h.x + h.width * 0.5f, c.currentBottomY + 0.15f, 0f,
                h.width + 0.08f, 0.26f, h.depth + 0.08f,
                0.95f, 0.32f, 0.14f,
                emissiveR = 0.35f * c.warningGlow, emissiveG = 0.1f * c.warningGlow, emissiveB = 0f,
                roughness = 0.4f
            )
        }

        // 8. Swinging Pendulums
        for (p in engine.pendulumStates) {
            val h = p.hazard
            // Pivot housing
            drawCylinder(h.x, h.y, 0f, 0.48f, 0.7f, 0.48f, 90f, 0f, 0f,
                theme.metalColor.r, theme.metalColor.g, theme.metalColor.b)
            // Arm rod & swinging crescent blade
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, h.x, h.y, 0f)
            Matrix.rotateM(modelMatrix, 0, p.angle * (180f / PI.toFloat()), 0f, 0f, 1f)

            // Rod
            System.arraycopy(modelMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -h.armLength * 0.5f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.16f, h.armLength, 0.16f)
            drawMeshWithMatrix(meshes.cylinder, tempMatrix, 0.45f, 0.47f, 0.52f, 0f, 0f, 0f, 0.3f, 8f)

            // Blade head
            System.arraycopy(modelMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -h.armLength, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.85f, 0.85f, 0.85f)
            drawMeshWithMatrix(
                meshes.blade, tempMatrix,
                theme.metalColor.r, theme.metalColor.g, theme.metalColor.b,
                theme.hazardGlow.r * 0.25f, theme.hazardGlow.g * 0.15f, 0f,
                0.24f, 12f
            )
        }

        // 9. Ground Spikes
        for (sp in level.hazards) {
            if (sp.type != HazardType.SPIKE) continue
            val count = (sp.width / 0.55f).toInt().coerceAtLeast(3)
            val step = sp.width / count
            for (i in 0 until count) {
                val sx = sp.x + step * (i + 0.5f)
                for (rz in -1..1) {
                    drawMeshAt(
                        meshes.cone,
                        sx, sp.y + sp.height * 0.5f, rz * 0.72f,
                        0.46f, sp.height, 0.46f,
                        0f, 0f, 0f,
                        0.82f, 0.28f, 0.18f,
                        theme.hazardGlow.r * 0.45f, theme.hazardGlow.g * 0.22f, theme.hazardGlow.b * 0.10f,
                        0.4f, 6f
                    )
                }
            }
        }

        // 10. Checkpoints & Goal Arch
        level.checkpoints.forEachIndexed { idx, cp ->
            val active = engine.checkpointMask.getOrElse(idx) { false }
            drawBox(cp.x, cp.y + 0.85f, -1.1f, 0.48f, 1.7f, 0.48f, 0.42f, 0.46f, 0.52f, roughness = 0.6f)
            val flameR = if (active) 0.22f else 0.55f
            val flameG = if (active) 0.96f else 0.38f
            val flameB = if (active) 0.65f else 0.25f
            drawMeshAt(
                meshes.cone, cp.x, cp.y + 2.0f, -1.1f,
                0.42f, 0.65f + sin(engine.worldTime * 8f) * 0.06f, 0.42f,
                0f, engine.worldTime * 90f, 0f,
                flameR, flameG, flameB,
                flameR * 0.8f, flameG * 0.8f, flameB * 0.8f,
                0.3f, 2f
            )
        }

        drawGoalArch(level.goalX, level.goalY)

        // 11. Collectibles (Coins & Stars)
        level.collectibles.forEachIndexed { idx, col ->
            if (engine.collectedCoinsMask.getOrElse(idx) { false }) return@forEachIndexed
            val bob = sin(engine.worldTime * 3.4f + col.x * 0.5f) * 0.14f
            val spin = engine.worldTime * 145f + col.id * 22f
            if (col.type == CollectibleType.COIN) {
                drawCylinder(
                    col.x, col.y + bob, 0f,
                    0.56f, 0.14f, 0.56f,
                    90f, spin, 0f,
                    0.98f, 0.80f, 0.22f,
                    emR = 0.32f, emG = 0.22f, emB = 0.04f,
                    roughness = 0.22f
                )
            } else {
                drawMeshAt(
                    meshes.starToken,
                    col.x, col.y + bob, 0f,
                    0.92f, 0.92f, 0.92f,
                    0f, spin * 0.85f, 0f,
                    0.35f, 0.94f, 1.0f,
                    0.22f, 0.55f, 0.65f,
                    0.18f, 2f
                )
            }
        }

        // 12. Articulated 3D Runner Character
        drawRunnerCharacter()

        // 13. Ground-Projected Landing Shadow Disc + Pooled Particle Bursts (Transparent pass)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)

        drawGroundShadowDisc()
        drawParticles()

        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawSky(
        tr: Float, tg: Float, tb: Float,
        hr: Float, hg: Float, hb: Float,
        sr: Float, sg: Float, sb: Float
    ) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(shaders.skyProgram)
        GLES20.glUniform3f(shaders.sTopColorLoc, tr, tg, tb)
        GLES20.glUniform3f(shaders.sHorizonColorLoc, hr, hg, hb)
        GLES20.glUniform3f(shaders.sSunColorLoc, sr, sg, sb)
        meshes.skyQuad.draw(shaders.sPosLoc, -1, -1)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawParallaxScenery() {
        val theme = engine.currentLevel.theme
        val camCenter = engine.camX
        val baseIndex = ((camCenter - 40f) / 14f).toInt()
        val endIndex = ((camCenter + 48f) / 14f).toInt()

        for (i in baseIndex..endIndex) {
            val px = i * 14f
            val h = 7f + (abs(i * 37) % 7)
            // Back layer pillars & arches at Z = -14
            drawBox(px, h * 0.5f - 4f, -14f, 2.2f, h, 2.2f,
                theme.archColor.r, theme.archColor.g, theme.archColor.b, roughness = 0.85f)
            if (i % 2 == 0) {
                drawBox(px + 7f, h - 4.4f, -14f, 14.5f, 1.4f, 2.4f,
                    theme.archColor.r, theme.archColor.g, theme.archColor.b, roughness = 0.85f)
            }

            // Deeper monoliths at Z = -26
            val mh = 11f + (abs(i * 53) % 9)
            drawBox(px + 5f, mh * 0.5f - 6f, -26f, 4.5f, mh, 4.0f,
                theme.archColor.r * 0.82f, theme.archColor.g * 0.82f, theme.archColor.b * 0.85f, roughness = 0.9f)
        }
    }

    private fun drawGoalArch(gx: Float, gy: Float) {
        val theme = engine.currentLevel.theme
        drawBox(gx, gy + 2.1f, -1.6f, 0.9f, 4.2f, 0.9f, theme.metalColor.r, theme.metalColor.g, theme.metalColor.b, roughness = 0.35f)
        drawBox(gx, gy + 2.1f, 1.6f, 0.9f, 4.2f, 0.9f, theme.metalColor.r, theme.metalColor.g, theme.metalColor.b, roughness = 0.35f)
        drawBox(gx, gy + 4.35f, 0f, 1.1f, 0.85f, 4.2f, theme.trimColor.r, theme.trimColor.g, theme.trimColor.b,
            emissiveR = 0.15f, emissiveG = 0.25f, emissiveB = 0.15f, roughness = 0.3f)
        // Glowing portal core
        drawMeshAt(
            meshes.sphere, gx, gy + 2.2f, 0f,
            0.35f, 2.8f, 2.1f,
            0f, 0f, 0f,
            0.35f, 0.95f, 0.80f,
            0.25f, 0.72f, 0.58f,
            0.2f, 2f
        )
    }

    /**
     * Renders the articulated 3D runner character with distinct poses for RUN, HALT, JUMP,
     * DOUBLE_JUMP (somersault), ROLL (tucked spin), and WALL_SLIDE.
     */
    private fun drawRunnerCharacter() {
        if (engine.playerState == PlayerState.HURT_RESPAWN && ((engine.worldTime * 22f).toInt() % 2 == 0)) {
            return
        }

        val state = engine.playerState
        val cycle = engine.runCycle
        val dir = engine.facingDir

        // Compute pose angles (degrees)
        var bodyLeanZ = -12f
        var hipOffsetY = 0f
        var leftLegAngle = 0f
        var rightLegAngle = 0f
        var leftArmAngle = 0f
        var rightArmAngle = 0f
        var tumbleAngle = 0f

        when (state) {
            PlayerState.RUN -> {
                val swing = sin(cycle) * 46f
                leftLegAngle = swing
                rightLegAngle = -swing
                leftArmAngle = -swing * 0.85f
                rightArmAngle = swing * 0.85f
                hipOffsetY = abs(cos(cycle)) * 0.08f
                bodyLeanZ = -14f
            }

            PlayerState.HALT -> {
                bodyLeanZ = 14f // Leaning back bracing to stop
                leftLegAngle = 24f
                rightLegAngle = -26f
                leftArmAngle = 35f
                rightArmAngle = -20f
                hipOffsetY = -0.05f
            }

            PlayerState.JUMP, PlayerState.WALL_JUMP -> {
                bodyLeanZ = -8f
                leftLegAngle = 32f
                rightLegAngle = -24f
                leftArmAngle = 55f
                rightArmAngle = -35f
            }

            PlayerState.DOUBLE_JUMP -> {
                tumbleAngle = -engine.somersaultAngle * (180f / PI.toFloat())
                leftLegAngle = 55f
                rightLegAngle = 55f
                leftArmAngle = 45f
                rightArmAngle = 45f
            }

            PlayerState.ROLL -> {
                tumbleAngle = -engine.worldTime * 720f
                hipOffsetY = -0.25f
                leftLegAngle = 72f
                rightLegAngle = 72f
                leftArmAngle = 60f
                rightArmAngle = 60f
            }

            PlayerState.WALL_SLIDE -> {
                bodyLeanZ = 6f
                leftLegAngle = 22f
                rightLegAngle = -14f
                leftArmAngle = 110f
                rightArmAngle = 95f
            }

            PlayerState.FALL -> {
                bodyLeanZ = 4f
                leftLegAngle = -15f
                rightLegAngle = 18f
                leftArmAngle = 40f
                rightArmAngle = 30f
            }

            PlayerState.LEVEL_COMPLETE -> {
                bodyLeanZ = 0f
                leftArmAngle = 145f
                rightArmAngle = 145f
                hipOffsetY = abs(sin(engine.worldTime * 5f)) * 0.14f
            }

            PlayerState.HURT_RESPAWN -> Unit
        }

        // Root character frame at player feet
        val rootM = FloatArray(16)
        Matrix.setIdentityM(rootM, 0)
        Matrix.translateM(rootM, 0, engine.playerX, engine.playerY + hipOffsetY, engine.playerZ)
        if (dir < 0f) {
            Matrix.rotateM(rootM, 0, 180f, 0f, 1f, 0f)
        }
        Matrix.scaleM(rootM, 0, engine.scaleX, engine.scaleY, engine.scaleX)

        if (state == PlayerState.ROLL || state == PlayerState.DOUBLE_JUMP) {
            Matrix.translateM(rootM, 0, 0f, 0.55f, 0f)
            Matrix.rotateM(rootM, 0, tumbleAngle, 0f, 0f, 1f)
            Matrix.translateM(rootM, 0, 0f, -0.55f, 0f)
        } else {
            Matrix.rotateM(rootM, 0, bodyLeanZ, 0f, 0f, 1f)
        }

        // Torso & tunic
        drawChildBox(rootM, 0f, 0.92f, 0f, 0.44f, 0.60f, 0.34f, 0.16f, 0.38f, 0.58f)
        // Belt
        drawChildBox(rootM, 0f, 0.68f, 0f, 0.47f, 0.12f, 0.37f, 0.88f, 0.64f, 0.22f)

        // Head + Visor/Bandana
        drawChildSphere(rootM, 0.04f, 1.44f, 0f, 0.42f, 0.42f, 0.40f, 0.94f, 0.78f, 0.62f)
        drawChildBox(rootM, 0.06f, 1.50f, 0f, 0.42f, 0.14f, 0.42f, 0.86f, 0.24f, 0.20f)

        // Left & Right Legs (hip pivot at y=0.62)
        drawLimb(rootM, 0f, 0.62f, 0.12f, leftLegAngle, 0.18f, 0.58f, 0.18f, 0.22f, 0.24f, 0.30f)
        drawLimb(rootM, 0f, 0.62f, -0.12f, rightLegAngle, 0.18f, 0.58f, 0.18f, 0.18f, 0.20f, 0.26f)

        // Left & Right Arms (shoulder pivot at y=1.14)
        drawLimb(rootM, 0f, 1.14f, 0.24f, leftArmAngle, 0.15f, 0.50f, 0.15f, 0.92f, 0.76f, 0.60f)
        drawLimb(rootM, 0f, 1.14f, -0.24f, rightArmAngle, 0.15f, 0.50f, 0.15f, 0.88f, 0.72f, 0.56f)

        // 3-Segment Flowing Scarf
        val trail = engine.scarfTrailing
        val wave1 = sin(engine.scarfPhase) * 0.12f * trail
        val wave2 = sin(engine.scarfPhase - 1.2f) * 0.18f * trail
        drawChildBox(rootM, -0.24f * trail - 0.12f, 1.22f + wave1, 0f, 0.36f, 0.11f, 0.22f, 0.92f, 0.26f, 0.20f)
        drawChildBox(rootM, -0.56f * trail - 0.14f, 1.18f + wave2, 0f, 0.38f, 0.09f, 0.18f, 0.86f, 0.22f, 0.18f)
        drawChildBox(rootM, -0.88f * trail - 0.14f, 1.14f - wave1, 0f, 0.32f, 0.08f, 0.14f, 0.78f, 0.18f, 0.16f)
    }

    private fun drawLimb(
        parent: FloatArray,
        px: Float, py: Float, pz: Float,
        angleDeg: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float
    ) {
        System.arraycopy(parent, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, px, py, pz)
        Matrix.rotateM(tempMatrix, 0, angleDeg, 0f, 0f, 1f)
        Matrix.translateM(tempMatrix, 0, 0f, -sy * 0.5f, 0f)
        Matrix.scaleM(tempMatrix, 0, sx, sy, sz)
        drawMeshWithMatrix(meshes.box, tempMatrix, r, g, b, 0f, 0f, 0f, 0.75f, 2f)
    }

    private fun drawChildBox(
        parent: FloatArray,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float
    ) {
        System.arraycopy(parent, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, x, y, z)
        Matrix.scaleM(tempMatrix, 0, sx, sy, sz)
        drawMeshWithMatrix(meshes.box, tempMatrix, r, g, b, 0f, 0f, 0f, 0.75f, 2f)
    }

    private fun drawChildSphere(
        parent: FloatArray,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float
    ) {
        System.arraycopy(parent, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, x, y, z)
        Matrix.scaleM(tempMatrix, 0, sx, sy, sz)
        drawMeshWithMatrix(meshes.sphere, tempMatrix, r, g, b, 0f, 0f, 0f, 0.65f, 2f)
    }

    private fun drawGroundShadowDisc() {
        if (engine.shadowAlpha <= 0.01f) return
        GLES20.glUseProgram(shaders.overlayProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, engine.playerX, engine.shadowY, engine.playerZ)
        val s = 1.15f * engine.shadowScale
        Matrix.scaleM(modelMatrix, 0, s, 1f, s)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(shaders.oMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniform3f(shaders.oColorLoc, 0.04f, 0.05f, 0.08f)
        GLES20.glUniform1f(shaders.oAlphaLoc, engine.shadowAlpha)
        GLES20.glUniform1i(shaders.oModeLoc, 0)

        meshes.shadowDisc.draw(shaders.oPosLoc, -1, shaders.oUvLoc)
    }

    private fun drawParticles() {
        GLES20.glUseProgram(shaders.overlayProgram)
        GLES20.glUniform1i(shaders.oModeLoc, 1)
        for (p in engine.particles) {
            if (!p.active) continue
            val lifeRatio = (p.life / p.maxLife).coerceIn(0f, 1f)
            val s = p.size * (0.45f + 0.55f * lifeRatio)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            Matrix.scaleM(modelMatrix, 0, s, s, s)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

            GLES20.glUniformMatrix4fv(shaders.oMvpLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniform3f(shaders.oColorLoc, p.r, p.g, p.b)
            GLES20.glUniform1f(shaders.oAlphaLoc, lifeRatio * 0.9f)
            meshes.billboardQuad.draw(shaders.oPosLoc, -1, shaders.oUvLoc)
        }
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissiveR: Float = 0f, emissiveG: Float = 0f, emissiveB: Float = 0f,
        roughness: Float = 0.75f, grain: Float = 4.5f
    ) {
        drawMeshAt(meshes.box, x, y, z, sx, sy, sz, 0f, 0f, 0f, r, g, b, emissiveR, emissiveG, emissiveB, roughness, grain)
    }

    private fun drawCylinder(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        rx: Float, ry: Float, rz: Float,
        r: Float, g: Float, b: Float,
        emR: Float = 0f, emG: Float = 0f, emB: Float = 0f,
        roughness: Float = 0.35f
    ) {
        drawMeshAt(meshes.cylinder, x, y, z, sx, sy, sz, rx, ry, rz, r, g, b, emR, emG, emB, roughness, 6f)
    }

    private fun drawMeshAt(
        mesh: MeshFactory.MeshBuffer,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        rx: Float, ry: Float, rz: Float,
        r: Float, g: Float, b: Float,
        emR: Float, emG: Float, emB: Float,
        roughness: Float, grain: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (ry != 0f) Matrix.rotateM(modelMatrix, 0, ry, 0f, 1f, 0f)
        if (rx != 0f) Matrix.rotateM(modelMatrix, 0, rx, 1f, 0f, 0f)
        if (rz != 0f) Matrix.rotateM(modelMatrix, 0, rz, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMeshWithMatrix(mesh, modelMatrix, r, g, b, emR, emG, emB, roughness, grain)
    }

    private fun drawMeshWithMatrix(
        mesh: MeshFactory.MeshBuffer,
        m: FloatArray,
        r: Float, g: Float, b: Float,
        emR: Float, emG: Float, emB: Float,
        roughness: Float, grain: Float
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, m, 0)
        computeNormalMatrix(m)

        GLES20.glUniformMatrix4fv(shaders.wMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(shaders.wModelLoc, 1, false, m, 0)
        GLES20.glUniformMatrix3fv(shaders.wNormalMatLoc, 1, false, normalMatrix, 0)
        GLES20.glUniform3f(shaders.wColorLoc, r, g, b)
        GLES20.glUniform3f(shaders.wEmissiveLoc, emR, emG, emB)
        GLES20.glUniform1f(shaders.wRoughnessLoc, roughness)
        GLES20.glUniform1f(shaders.wGrainScaleLoc, grain)

        mesh.draw(shaders.wPosLoc, shaders.wNormLoc, shaders.wUvLoc)
    }

    private fun computeNormalMatrix(m: FloatArray) {
        if (Matrix.invertM(invMatrix, 0, m, 0)) {
            normalMatrix[0] = invMatrix[0]; normalMatrix[1] = invMatrix[4]; normalMatrix[2] = invMatrix[8]
            normalMatrix[3] = invMatrix[1]; normalMatrix[4] = invMatrix[5]; normalMatrix[5] = invMatrix[9]
            normalMatrix[6] = invMatrix[2]; normalMatrix[7] = invMatrix[6]; normalMatrix[8] = invMatrix[10]
        } else {
            normalMatrix[0] = 1f; normalMatrix[1] = 0f; normalMatrix[2] = 0f
            normalMatrix[3] = 0f; normalMatrix[4] = 1f; normalMatrix[5] = 0f
            normalMatrix[6] = 0f; normalMatrix[7] = 0f; normalMatrix[8] = 1f
        }
    }

    fun release() {
        shaders.dispose()
        meshes.disposeAll()
    }
}
