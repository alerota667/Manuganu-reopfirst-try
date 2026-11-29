# Manuganu Runner — Native Android 3D Platformer

A native Android 3D side-scrolling stop-and-go platformer built in **Kotlin**, **GLSurfaceView**, **OpenGL ES 2.0/3.0**, and **AudioTrack** procedural audio (zero WebView, zero HTML/JS, zero external binary assets).

## Features
- **Tactical "Halt" State Machine**: Auto-run forward along `+X` and hold **HALT** (or tap **LOCK**) at any moment to stop in place and read hazard cycles.
- **Responsive Platforming**: Fixed-timestep `1/60s` physics with coyote time, jump buffering, double jump somersaults, twin-wall sliding & wall-jumping, and low-clearance rolling.
- **3 Handcrafted Levels**:
  1. **Sunlit Ruins** — Sandstone temples, swinging pendulums, low stone lintels, and a bell-tower wall climb.
  2. **Shifting Caverns** — Crystal depths, rhythmic crushing pistons, fire-spike trenches, and vertical chimneys.
  3. **Clockwork Peaks** — Twilight bronze citadel with counter-swinging pendulums and multi-piston gauntlets.
- **Custom OpenGL ES Renderer**:
  - Perspective projection (`Matrix.perspectiveM`) and smooth side-scrolling camera (`Matrix.setLookAtM`) with halt zoom-settle and impact shake.
  - Custom GLSL shaders with directional sunlight, hemisphere ambient light, procedural surface grain, emissive accents, and exponential squared distance fog.
  - Articulated 3D runner with animated limbs, flowing 3-segment scarf, ground-projected landing shadow disc, and pooled 3D particle bursts.
- **Native AudioTrack Synthesizer**: Procedural 16-bit PCM SFX with mute toggle persisted in `SharedPreferences`.

## Project Structure
- `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/wrapper/gradle-wrapper.properties`
- `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/manuganu/runner/game/GameModels.kt`
- `app/src/main/java/com/manuganu/runner/game/GameEngine.kt`
- `app/src/main/java/com/manuganu/runner/render/ShaderProgram.kt`
- `app/src/main/java/com/manuganu/runner/render/MeshFactory.kt`
- `app/src/main/java/com/manuganu/runner/render/GameRenderer.kt`
- `app/src/main/java/com/manuganu/runner/audio/SoundEffects.kt`
- `app/src/main/java/com/manuganu/runner/ui/GameSurfaceView.kt`
- `app/src/main/java/com/manuganu/runner/MainActivity.kt`

## Opening in Android Studio
1. Clone or download this repository.
2. Open the repository root folder in **Android Studio** (Ladybug / Koala or newer).
3. Let Gradle sync (`compileSdk = 35`, `minSdk = 24`, Kotlin `2.0.21`, AGP `8.7.2`).
4. Run on an Android device or emulator (`sensorLandscape` OpenGL ES 2.0+).
