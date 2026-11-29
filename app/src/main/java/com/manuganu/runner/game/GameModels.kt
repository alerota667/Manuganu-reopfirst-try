package com.manuganu.runner.game

import kotlin.math.PI

/**
 * Finite-state machine states for the side-scrolling runner.
 */
enum class PlayerState {
    RUN,
    HALT,
    JUMP,
    DOUBLE_JUMP,
    WALL_SLIDE,
    WALL_JUMP,
    ROLL,
    FALL,
    HURT_RESPAWN,
    LEVEL_COMPLETE
}

enum class HazardType {
    PENDULUM,
    CRUSHER,
    SPIKE,
    CRUMBLE
}

enum class CollectibleType {
    COIN,
    STAR
}

data class Vec3Color(val r: Float, val g: Float, val b: Float)

/**
 * Solid platform block or low ceiling lintel.
 * [x] = left X, [topY] = walkable top Y, [height] extends downward from [topY].
 */
data class Platform(
    val x: Float,
    val topY: Float,
    val width: Float,
    val height: Float,
    val depth: Float = 3.4f,
    val climbable: Boolean = false,
    val hasTopTrim: Boolean = true,
    val isMetallic: Boolean = false
) {
    val rightX: Float get() = x + width
    val bottomY: Float get() = topY - height
}

/**
 * Unified hazard blueprint supporting Pendulums, Crushers, Spikes, and Crumble blocks.
 */
data class Hazard(
    val id: Int,
    val type: HazardType,
    val x: Float,
    val y: Float,
    val width: Float = 2.4f,
    val height: Float = 0.8f,
    val depth: Float = 3.0f,
    // Pendulum parameters
    val armLength: Float = 4.0f,
    val maxAngleRad: Float = 0.95f,
    val speedRad: Float = 2.6f,
    // Crusher parameters
    val moveY: Float = 2.6f,
    val cycleSeconds: Float = 2.5f,
    // Shared rhythm phase offset
    val phaseOffset: Float = 0f,
    // Crumble parameters
    val telegraphSec: Float = 0.48f,
    val respawnSec: Float = 2.0f
)

data class Collectible(
    val id: Int,
    val type: CollectibleType,
    val x: Float,
    val y: Float,
    val starIndex: Int = -1
)

data class Checkpoint(
    val id: Int,
    val x: Float,
    val y: Float
)

data class LevelTheme(
    val skyTop: Vec3Color,
    val skyHorizon: Vec3Color,
    val sunColor: Vec3Color,
    val sunDir: FloatArray,
    val ambientSky: Vec3Color,
    val ambientGround: Vec3Color,
    val fogColor: Vec3Color,
    val fogDensity: Float,
    val platformColor: Vec3Color,
    val trimColor: Vec3Color,
    val metalColor: Vec3Color,
    val hazardGlow: Vec3Color,
    val archColor: Vec3Color
)

data class LevelData(
    val id: Int,
    val name: String,
    val subtitle: String,
    val runSpeed: Float,
    val theme: LevelTheme,
    val startX: Float,
    val startY: Float,
    val goalX: Float,
    val goalY: Float,
    val fallLimitY: Float,
    val platforms: List<Platform>,
    val hazards: List<Hazard>,
    val collectibles: List<Collectible>,
    val checkpoints: List<Checkpoint>
) {
    val totalCoins: Int get() = collectibles.count { it.type == CollectibleType.COIN }
}

/**
 * Immutable-like snapshot emitted to the Android UI HUD thread.
 */
data class GameSnapshot(
    val levelId: Int,
    val levelName: String,
    val state: PlayerState,
    val coins: Int,
    val totalCoins: Int,
    val starsMask: Int,
    val progress: Float,
    val elapsedSec: Float,
    val haltToggled: Boolean,
    val checkpointReached: Boolean,
    val levelComplete: Boolean
)

/**
 * Provides 3 handcrafted levels with verified jump/double-jump/roll/wall-jump geometry.
 */
object LevelRepository {

    val levels: List<LevelData> by lazy {
        listOf(
            createSunlitRuins(),
            createShiftingCaverns(),
            createClockworkPeaks()
        )
    }

    private fun createSunlitRuins(): LevelData {
        val theme = LevelTheme(
            skyTop = Vec3Color(0.16f, 0.45f, 0.80f),
            skyHorizon = Vec3Color(0.96f, 0.78f, 0.55f),
            sunColor = Vec3Color(1.0f, 0.90f, 0.68f),
            sunDir = floatArrayOf(0.46f, 0.78f, 0.42f),
            ambientSky = Vec3Color(0.55f, 0.72f, 0.95f),
            ambientGround = Vec3Color(0.40f, 0.30f, 0.19f),
            fogColor = Vec3Color(0.92f, 0.77f, 0.58f),
            fogDensity = 0.014f,
            platformColor = Vec3Color(0.76f, 0.61f, 0.43f),
            trimColor = Vec3Color(0.42f, 0.60f, 0.30f),
            metalColor = Vec3Color(0.75f, 0.55f, 0.25f),
            hazardGlow = Vec3Color(0.96f, 0.30f, 0.14f),
            archColor = Vec3Color(0.68f, 0.56f, 0.42f)
        )

        val platforms = listOf(
            // Start & warm-up gap
            Platform(x = -6f, topY = 0f, width = 20f, height = 3.6f),
            Platform(x = 17.5f, topY = 0f, width = 14f, height = 3.6f),

            // Step up + low lintel requiring ROLL (floor=1.0, ceiling bottom=2.05)
            Platform(x = 34.5f, topY = 1.0f, width = 17f, height = 4.6f),
            Platform(x = 40.5f, topY = 4.2f, width = 4.8f, height = 2.15f, depth = 3.6f, hasTopTrim = false),

            // Upper secret Star 1 perch & chasm landing
            Platform(x = 52.0f, topY = 4.0f, width = 4.2f, height = 0.85f, depth = 2.8f),
            Platform(x = 57.5f, topY = 1.0f, width = 13f, height = 4.6f),

            // Mid terrace leading to Bell Tower
            Platform(x = 73.5f, topY = 1.0f, width = 17.3f, height = 4.6f),

            // Twin-wall Bell Tower chimney (Wall-Slide & Wall-Jump from y=1.0 to y=6.5)
            Platform(x = 89.2f, topY = 6.5f, width = 1.6f, height = 5.5f, climbable = true),
            Platform(x = 89.2f, topY = 11.8f, width = 1.6f, height = 2.5f, hasTopTrim = false),
            Platform(x = 84.0f, topY = 9.5f, width = 1.5f, height = 6.3f, climbable = true),
            Platform(x = 89.2f, topY = 6.5f, width = 10.5f, height = 1.5f),
            // Star 2 high-left alcove
            Platform(x = 79.5f, topY = 9.5f, width = 4.5f, height = 1.0f),

            // Crusher + Pendulum Sanctuary
            Platform(x = 103.0f, topY = 4.0f, width = 18.0f, height = 7.5f),
            Platform(x = 124.0f, topY = 2.5f, width = 20.0f, height = 6.0f),
            // Lower secret roll tunnel under main bridge for Star 3
            Platform(x = 128.0f, topY = 0.0f, width = 12.0f, height = 2.0f),
            Platform(x = 130.5f, topY = 2.4f, width = 7.0f, height = 1.35f, hasTopTrim = false),

            // Goal Arch Terrace
            Platform(x = 147.0f, topY = 2.5f, width = 16.0f, height = 6.0f)
        )

        var hid = 0
        val hazards = listOf(
            // Crumbling slabs
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 31.8f, y = 0.4f, width = 2.4f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 70.7f, y = 1.0f, width = 2.4f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 100.0f, y = 5.2f, width = 2.6f, height = 0.75f),

            // Swinging pendulums
            Hazard(id = hid++, type = HazardType.PENDULUM, x = 24.5f, y = 5.4f, armLength = 4.1f, maxAngleRad = 0.95f, speedRad = 2.5f, phaseOffset = 0.2f),
            Hazard(id = hid++, type = HazardType.PENDULUM, x = 112.5f, y = 9.5f, armLength = 4.2f, maxAngleRad = 1.05f, speedRad = 2.8f, phaseOffset = 1.3f),
            Hazard(id = hid++, type = HazardType.PENDULUM, x = 145.5f, y = 7.9f, armLength = 4.2f, maxAngleRad = 0.92f, speedRad = 2.7f, phaseOffset = 0.0f),

            // Rhythmic crushers
            Hazard(id = hid++, type = HazardType.CRUSHER, x = 107.0f, y = 4.0f, width = 2.4f, height = 2.6f, moveY = 2.6f, cycleSeconds = 2.6f, phaseOffset = 0.0f),
            Hazard(id = hid++, type = HazardType.CRUSHER, x = 117.0f, y = 4.0f, width = 2.4f, height = 2.6f, moveY = 2.6f, cycleSeconds = 2.6f, phaseOffset = 1.3f),

            // Ground spikes
            Hazard(id = hid++, type = HazardType.SPIKE, x = 19.5f, y = 0.0f, width = 2.4f, height = 0.72f),
            Hazard(id = hid++, type = HazardType.SPIKE, x = 125.2f, y = 2.5f, width = 2.2f, height = 0.72f)
        )

        var cid = 0
        val collectibles = listOf(
            Collectible(cid++, CollectibleType.COIN, 8f, 1.0f),
            Collectible(cid++, CollectibleType.COIN, 10f, 1.0f),
            Collectible(cid++, CollectibleType.COIN, 15.7f, 2.2f),
            Collectible(cid++, CollectibleType.COIN, 24.5f, 2.3f),
            Collectible(cid++, CollectibleType.COIN, 27.5f, 1.0f),
            Collectible(cid++, CollectibleType.COIN, 42.0f, 1.6f),
            Collectible(cid++, CollectibleType.COIN, 43.8f, 1.6f),
            Collectible(cid++, CollectibleType.COIN, 53.5f, 4.9f),
            Collectible(cid++, CollectibleType.COIN, 62f, 2.0f),
            Collectible(cid++, CollectibleType.COIN, 64f, 2.0f),
            Collectible(cid++, CollectibleType.COIN, 87.3f, 3.6f),
            Collectible(cid++, CollectibleType.COIN, 87.3f, 5.4f),
            Collectible(cid++, CollectibleType.COIN, 94f, 7.5f),
            Collectible(cid++, CollectibleType.COIN, 96.5f, 7.5f),
            Collectible(cid++, CollectibleType.COIN, 108.2f, 5.0f),
            Collectible(cid++, CollectibleType.COIN, 115.0f, 5.0f),
            Collectible(cid++, CollectibleType.COIN, 133.5f, 0.7f),
            Collectible(cid++, CollectibleType.COIN, 135.5f, 0.7f),
            Collectible(cid++, CollectibleType.COIN, 149.5f, 3.6f),
            Collectible(cid++, CollectibleType.COIN, 151.5f, 3.6f),

            Collectible(cid++, CollectibleType.STAR, 54.1f, 5.1f, starIndex = 0),
            Collectible(cid++, CollectibleType.STAR, 81.4f, 10.6f, starIndex = 1),
            Collectible(cid++, CollectibleType.STAR, 134.5f, 0.85f, starIndex = 2)
        )

        val checkpoints = listOf(
            Checkpoint(0, 66.5f, 1.0f),
            Checkpoint(1, 124.5f, 2.5f)
        )

        return LevelData(
            id = 0,
            name = "Sunlit Ruins",
            subtitle = "Sandstone Temple · Stop-and-Go Basics",
            runSpeed = 7.2f,
            theme = theme,
            startX = 0f,
            startY = 0.05f,
            goalX = 156f,
            goalY = 2.5f,
            fallLimitY = -6.5f,
            platforms = platforms,
            hazards = hazards,
            collectibles = collectibles,
            checkpoints = checkpoints
        )
    }

    private fun createShiftingCaverns(): LevelData {
        val theme = LevelTheme(
            skyTop = Vec3Color(0.05f, 0.10f, 0.19f),
            skyHorizon = Vec3Color(0.11f, 0.27f, 0.36f),
            sunColor = Vec3Color(0.45f, 0.90f, 0.98f),
            sunDir = floatArrayOf(0.35f, 0.82f, 0.44f),
            ambientSky = Vec3Color(0.24f, 0.56f, 0.70f),
            ambientGround = Vec3Color(0.14f, 0.12f, 0.22f),
            fogColor = Vec3Color(0.10f, 0.23f, 0.31f),
            fogDensity = 0.017f,
            platformColor = Vec3Color(0.24f, 0.29f, 0.37f),
            trimColor = Vec3Color(0.18f, 0.62f, 0.65f),
            metalColor = Vec3Color(0.38f, 0.46f, 0.58f),
            hazardGlow = Vec3Color(1.0f, 0.34f, 0.12f),
            archColor = Vec3Color(0.18f, 0.26f, 0.34f)
        )

        val platforms = listOf(
            Platform(x = -6f, topY = 0f, width = 18f, height = 4.0f),
            Platform(x = 15f, topY = 0f, width = 19f, height = 4.0f),
            Platform(x = 34f, topY = -2.0f, width = 18f, height = 2.5f, hasTopTrim = false),
            Platform(x = 52f, topY = 0.5f, width = 14f, height = 4.5f),
            Platform(x = 60.0f, topY = 3.8f, width = 5.0f, height = 2.25f, hasTopTrim = false),

            Platform(x = 69.5f, topY = 0.5f, width = 17.4f, height = 4.5f),

            // Crystal chimney climb
            Platform(x = 86.9f, topY = 8.5f, width = 1.6f, height = 8.0f, climbable = true),
            Platform(x = 86.9f, topY = 13.8f, width = 1.6f, height = 2.6f, hasTopTrim = false),
            Platform(x = 81.7f, topY = 11.2f, width = 1.5f, height = 8.4f, climbable = true),
            Platform(x = 86.9f, topY = 8.5f, width = 14f, height = 1.6f),
            Platform(x = 92f, topY = 11.3f, width = 4.2f, height = 0.8f),

            Platform(x = 104.5f, topY = 6.5f, width = 13f, height = 9.0f),
            Platform(x = 121.0f, topY = 4.0f, width = 18f, height = 7.5f),
            Platform(x = 126.0f, topY = 1.2f, width = 10f, height = 2.0f),
            Platform(x = 127.5f, topY = 3.6f, width = 7.0f, height = 1.35f, hasTopTrim = false),

            Platform(x = 142.5f, topY = 4.0f, width = 20f, height = 7.5f)
        )

        var hid = 0
        val hazards = listOf(
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 36.2f, y = 0.4f, width = 2.8f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 41.6f, y = 1.0f, width = 2.8f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 47.0f, y = 0.7f, width = 2.8f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 101.2f, y = 7.5f, width = 2.8f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 117.8f, y = 5.2f, width = 2.8f, height = 0.75f),

            Hazard(id = hid++, type = HazardType.PENDULUM, x = 29.0f, y = 5.5f, armLength = 4.2f, maxAngleRad = 1.0f, speedRad = 2.9f, phaseOffset = 0.5f),
            Hazard(id = hid++, type = HazardType.PENDULUM, x = 96.5f, y = 13.7f, armLength = 3.9f, maxAngleRad = 0.9f, speedRad = 2.8f, phaseOffset = 0.0f),
            Hazard(id = hid++, type = HazardType.PENDULUM, x = 149.5f, y = 9.4f, armLength = 4.1f, maxAngleRad = 1.05f, speedRad = 3.1f, phaseOffset = 1.1f),

            Hazard(id = hid++, type = HazardType.CRUSHER, x = 17.5f, y = 0.0f, width = 2.5f, height = 2.8f, moveY = 2.7f, cycleSeconds = 2.4f, phaseOffset = 0.0f),
            Hazard(id = hid++, type = HazardType.CRUSHER, x = 22.8f, y = 0.0f, width = 2.5f, height = 2.8f, moveY = 2.7f, cycleSeconds = 2.4f, phaseOffset = 1.2f),
            Hazard(id = hid++, type = HazardType.CRUSHER, x = 74.5f, y = 0.5f, width = 2.4f, height = 2.7f, moveY = 2.7f, cycleSeconds = 2.2f, phaseOffset = 0.4f),
            Hazard(id = hid++, type = HazardType.CRUSHER, x = 109.5f, y = 6.5f, width = 2.5f, height = 2.8f, moveY = 2.7f, cycleSeconds = 2.3f, phaseOffset = 0.9f),

            Hazard(id = hid++, type = HazardType.SPIKE, x = 34.5f, y = -2.0f, width = 17.0f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.SPIKE, x = 55.2f, y = 0.5f, width = 2.3f, height = 0.72f),
            Hazard(id = hid++, type = HazardType.SPIKE, x = 122.5f, y = 4.0f, width = 2.2f, height = 0.72f)
        )

        var cid = 0
        val collectibles = listOf(
            Collectible(cid++, CollectibleType.COIN, 7f, 1.0f),
            Collectible(cid++, CollectibleType.COIN, 13.5f, 2.0f),
            Collectible(cid++, CollectibleType.COIN, 20.5f, 1.0f),
            Collectible(cid++, CollectibleType.COIN, 25.5f, 1.0f),
            Collectible(cid++, CollectibleType.COIN, 37.5f, 1.4f),
            Collectible(cid++, CollectibleType.COIN, 43.0f, 2.2f),
            Collectible(cid++, CollectibleType.COIN, 48.3f, 1.7f),
            Collectible(cid++, CollectibleType.COIN, 62.5f, 1.1f),
            Collectible(cid++, CollectibleType.COIN, 64.2f, 1.1f),
            Collectible(cid++, CollectibleType.COIN, 84.2f, 3.2f),
            Collectible(cid++, CollectibleType.COIN, 84.2f, 5.4f),
            Collectible(cid++, CollectibleType.COIN, 84.2f, 7.6f),
            Collectible(cid++, CollectibleType.COIN, 94.0f, 12.2f),
            Collectible(cid++, CollectibleType.COIN, 111.0f, 7.5f),
            Collectible(cid++, CollectibleType.COIN, 130.0f, 1.9f),
            Collectible(cid++, CollectibleType.COIN, 132.0f, 1.9f),
            Collectible(cid++, CollectibleType.COIN, 146f, 5.0f),
            Collectible(cid++, CollectibleType.COIN, 153f, 5.0f),

            Collectible(cid++, CollectibleType.STAR, 43.0f, 3.5f, starIndex = 0),
            Collectible(cid++, CollectibleType.STAR, 94.1f, 12.6f, starIndex = 1),
            Collectible(cid++, CollectibleType.STAR, 131.0f, 2.0f, starIndex = 2)
        )

        val checkpoints = listOf(
            Checkpoint(0, 71.5f, 0.5f),
            Checkpoint(1, 121.5f, 4.0f)
        )

        return LevelData(
            id = 1,
            name = "Shifting Caverns",
            subtitle = "Crystal Depths · Pistons & Chimney Climbs",
            runSpeed = 7.6f,
            theme = theme,
            startX = 0f,
            startY = 0.05f,
            goalX = 157f,
            goalY = 4.0f,
            fallLimitY = -6.5f,
            platforms = platforms,
            hazards = hazards,
            collectibles = collectibles,
            checkpoints = checkpoints
        )
    }

    private fun createClockworkPeaks(): LevelData {
        val theme = LevelTheme(
            skyTop = Vec3Color(0.14f, 0.12f, 0.30f),
            skyHorizon = Vec3Color(0.89f, 0.46f, 0.34f),
            sunColor = Vec3Color(1.0f, 0.68f, 0.42f),
            sunDir = floatArrayOf(-0.42f, 0.68f, 0.58f),
            ambientSky = Vec3Color(0.54f, 0.42f, 0.68f),
            ambientGround = Vec3Color(0.28f, 0.20f, 0.18f),
            fogColor = Vec3Color(0.56f, 0.36f, 0.38f),
            fogDensity = 0.015f,
            platformColor = Vec3Color(0.39f, 0.35f, 0.39f),
            trimColor = Vec3Color(0.80f, 0.58f, 0.26f),
            metalColor = Vec3Color(0.82f, 0.60f, 0.28f),
            hazardGlow = Vec3Color(1.0f, 0.28f, 0.18f),
            archColor = Vec3Color(0.32f, 0.26f, 0.36f)
        )

        val platforms = listOf(
            Platform(x = -6f, topY = 0f, width = 16f, height = 4.0f, isMetallic = true),
            Platform(x = 13.5f, topY = 0.8f, width = 20f, height = 4.5f, isMetallic = true),
            Platform(x = 37f, topY = 1.5f, width = 22f, height = 5.0f, isMetallic = true),
            Platform(x = 46.5f, topY = 5.6f, width = 3.8f, height = 0.8f, isMetallic = true),
            Platform(x = 62.5f, topY = 1.5f, width = 14f, height = 5.0f, isMetallic = true),
            Platform(x = 66.5f, topY = 4.6f, width = 5.2f, height = 2.05f, hasTopTrim = false, isMetallic = true),

            Platform(x = 80f, topY = 1.5f, width = 17.2f, height = 5.0f, isMetallic = true),

            // Steel Clockwork Chimney
            Platform(x = 97.2f, topY = 10.5f, width = 1.6f, height = 9.0f, climbable = true, isMetallic = true),
            Platform(x = 97.2f, topY = 15.8f, width = 1.6f, height = 2.6f, hasTopTrim = false, isMetallic = true),
            Platform(x = 91.8f, topY = 13.2f, width = 1.5f, height = 9.4f, climbable = true, isMetallic = true),
            Platform(x = 97.2f, topY = 10.5f, width = 15f, height = 1.8f, isMetallic = true),
            Platform(x = 87.2f, topY = 13.2f, width = 4.6f, height = 1.0f, isMetallic = true),

            Platform(x = 124f, topY = 8.5f, width = 18f, height = 10f, isMetallic = true),
            Platform(x = 145.5f, topY = 6.0f, width = 16f, height = 8.0f, isMetallic = true),
            Platform(x = 150.5f, topY = 9.0f, width = 6.0f, height = 1.95f, hasTopTrim = false, isMetallic = true),

            Platform(x = 165f, topY = 6.5f, width = 20f, height = 9.0f, isMetallic = true)
        )

        var hid = 0
        val hazards = listOf(
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 33.8f, y = 1.2f, width = 2.6f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 59.3f, y = 1.5f, width = 2.6f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 113.0f, y = 10.2f, width = 2.8f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 118.4f, y = 9.4f, width = 2.8f, height = 0.75f),
            Hazard(id = hid++, type = HazardType.CRUMBLE, x = 142.3f, y = 7.4f, width = 2.6f, height = 0.75f),

            Hazard(id = hid++, type = HazardType.PENDULUM, x = 19.5f, y = 6.2f, armLength = 4.2f, maxAngleRad = 1.02f, speedRad = 3.0f, phaseOffset = 0.0f),
            Hazard(id = hid++, type = HazardType.PENDULUM, x = 27.5f, y = 6.2f, armLength = 4.2f, maxAngleRad = 1.02f, speedRad = 3.0f, phaseOffset = PI.toFloat()),
            Hazard(id = hid++, type = HazardType.PENDULUM, x = 106.0f, y = 15.8f, armLength = 4.1f, maxAngleRad = 0.95f, speedRad = 3.2f, phaseOffset = 0.7f),
            Hazard(id = hid++, type = HazardType.PENDULUM, x = 135.5f, y = 14.0f, armLength = 4.3f, maxAngleRad = 1.05f, speedRad = 3.3f, phaseOffset = 1.4f),
            Hazard(id = hid++, type = HazardType.PENDULUM, x = 162.8f, y = 12.0f, armLength = 4.2f, maxAngleRad = 0.95f, speedRad = 3.1f, phaseOffset = 0.3f),

            Hazard(id = hid++, type = HazardType.CRUSHER, x = 40.5f, y = 1.5f, width = 2.4f, height = 2.7f, moveY = 2.6f, cycleSeconds = 2.1f, phaseOffset = 0.0f),
            Hazard(id = hid++, type = HazardType.CRUSHER, x = 47.0f, y = 1.5f, width = 2.4f, height = 2.7f, moveY = 2.6f, cycleSeconds = 2.1f, phaseOffset = 1.05f),
            Hazard(id = hid++, type = HazardType.CRUSHER, x = 53.5f, y = 1.5f, width = 2.4f, height = 2.7f, moveY = 2.6f, cycleSeconds = 2.1f, phaseOffset = 0.35f),
            Hazard(id = hid++, type = HazardType.CRUSHER, x = 128.5f, y = 8.5f, width = 2.5f, height = 2.8f, moveY = 2.7f, cycleSeconds = 2.0f, phaseOffset = 0.6f),

            Hazard(id = hid++, type = HazardType.SPIKE, x = 22.8f, y = 0.8f, width = 2.2f, height = 0.72f),
            Hazard(id = hid++, type = HazardType.SPIKE, x = 63.6f, y = 1.5f, width = 2.0f, height = 0.72f),
            Hazard(id = hid++, type = HazardType.SPIKE, x = 146.5f, y = 6.0f, width = 2.2f, height = 0.72f)
        )

        var cid = 0
        val collectibles = listOf(
            Collectible(cid++, CollectibleType.COIN, 6f, 1.1f),
            Collectible(cid++, CollectibleType.COIN, 11.8f, 2.2f),
            Collectible(cid++, CollectibleType.COIN, 19.5f, 1.9f),
            Collectible(cid++, CollectibleType.COIN, 27.5f, 1.9f),
            Collectible(cid++, CollectibleType.COIN, 44.2f, 2.6f),
            Collectible(cid++, CollectibleType.COIN, 50.7f, 2.6f),
            Collectible(cid++, CollectibleType.COIN, 68.2f, 2.1f),
            Collectible(cid++, CollectibleType.COIN, 70.0f, 2.1f),
            Collectible(cid++, CollectibleType.COIN, 94.5f, 4.0f),
            Collectible(cid++, CollectibleType.COIN, 94.5f, 6.4f),
            Collectible(cid++, CollectibleType.COIN, 94.5f, 8.8f),
            Collectible(cid++, CollectibleType.COIN, 114.4f, 11.4f),
            Collectible(cid++, CollectibleType.COIN, 119.8f, 10.6f),
            Collectible(cid++, CollectibleType.COIN, 132.0f, 9.5f),
            Collectible(cid++, CollectibleType.COIN, 153.5f, 6.6f),
            Collectible(cid++, CollectibleType.COIN, 168f, 7.5f),
            Collectible(cid++, CollectibleType.COIN, 171f, 7.5f),

            Collectible(cid++, CollectibleType.STAR, 48.4f, 6.8f, starIndex = 0),
            Collectible(cid++, CollectibleType.STAR, 89.2f, 14.3f, starIndex = 1),
            Collectible(cid++, CollectibleType.STAR, 153.5f, 6.75f, starIndex = 2)
        )

        val checkpoints = listOf(
            Checkpoint(0, 83.5f, 1.5f),
            Checkpoint(1, 125.0f, 8.5f)
        )

        return LevelData(
            id = 2,
            name = "Clockwork Peaks",
            subtitle = "Bronze Citadel · Precision Timing",
            runSpeed = 8.0f,
            theme = theme,
            startX = 0f,
            startY = 0.05f,
            goalX = 176f,
            goalY = 6.5f,
            fallLimitY = -6.5f,
            platforms = platforms,
            hazards = hazards,
            collectibles = collectibles,
            checkpoints = checkpoints
        )
    }
}
