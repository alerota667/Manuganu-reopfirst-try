package com.manuganu.runner.render

import android.opengl.GLES20

/**
 * Compiles and manages OpenGL ES 2.0 shader programs:
 * 1. World Lit Program (MVP, Normal Matrix directional + hemisphere lighting, emissive, exponential fog)
 * 2. Sky Gradient Program (fullscreen vertical backdrop gradient + sun glow)
 * 3. Overlay Disc Program (ground-projected landing shadow disc & glowing particle puffs)
 */
class ShaderProgram {

    var worldProgram = 0
        private set
    var skyProgram = 0
        private set
    var overlayProgram = 0
        private set

    // World program locations
    var wPosLoc = 0
    var wNormLoc = 0
    var wUvLoc = 0
    var wMvpLoc = 0
    var wModelLoc = 0
    var wNormalMatLoc = 0
    var wColorLoc = 0
    var wEmissiveLoc = 0
    var wLightDirLoc = 0
    var wLightColorLoc = 0
    var wSkyAmbLoc = 0
    var wGroundAmbLoc = 0
    var wFogColorLoc = 0
    var wFogDensityLoc = 0
    var wCamPosLoc = 0
    var wRoughnessLoc = 0
    var wGrainScaleLoc = 0

    // Sky program locations
    var sPosLoc = 0
    var sTopColorLoc = 0
    var sHorizonColorLoc = 0
    var sSunColorLoc = 0

    // Overlay disc program locations
    var oPosLoc = 0
    var oUvLoc = 0
    var oMvpLoc = 0
    var oColorLoc = 0
    var oAlphaLoc = 0
    var oModeLoc = 0

    fun init() {
        worldProgram = buildProgram(WORLD_VERTEX_SHADER, WORLD_FRAGMENT_SHADER)
        wPosLoc = GLES20.glGetAttribLocation(worldProgram, "aPosition")
        wNormLoc = GLES20.glGetAttribLocation(worldProgram, "aNormal")
        wUvLoc = GLES20.glGetAttribLocation(worldProgram, "aUv")
        wMvpLoc = GLES20.glGetUniformLocation(worldProgram, "uMVP")
        wModelLoc = GLES20.glGetUniformLocation(worldProgram, "uModel")
        wNormalMatLoc = GLES20.glGetUniformLocation(worldProgram, "uNormalMatrix")
        wColorLoc = GLES20.glGetUniformLocation(worldProgram, "uColor")
        wEmissiveLoc = GLES20.glGetUniformLocation(worldProgram, "uEmissive")
        wLightDirLoc = GLES20.glGetUniformLocation(worldProgram, "uLightDir")
        wLightColorLoc = GLES20.glGetUniformLocation(worldProgram, "uLightColor")
        wSkyAmbLoc = GLES20.glGetUniformLocation(worldProgram, "uSkyAmbient")
        wGroundAmbLoc = GLES20.glGetUniformLocation(worldProgram, "uGroundAmbient")
        wFogColorLoc = GLES20.glGetUniformLocation(worldProgram, "uFogColor")
        wFogDensityLoc = GLES20.glGetUniformLocation(worldProgram, "uFogDensity")
        wCamPosLoc = GLES20.glGetUniformLocation(worldProgram, "uCamPos")
        wRoughnessLoc = GLES20.glGetUniformLocation(worldProgram, "uRoughness")
        wGrainScaleLoc = GLES20.glGetUniformLocation(worldProgram, "uGrainScale")

        skyProgram = buildProgram(SKY_VERTEX_SHADER, SKY_FRAGMENT_SHADER)
        sPosLoc = GLES20.glGetAttribLocation(skyProgram, "aPosition")
        sTopColorLoc = GLES20.glGetUniformLocation(skyProgram, "uTopColor")
        sHorizonColorLoc = GLES20.glGetUniformLocation(skyProgram, "uHorizonColor")
        sSunColorLoc = GLES20.glGetUniformLocation(skyProgram, "uSunColor")

        overlayProgram = buildProgram(OVERLAY_VERTEX_SHADER, OVERLAY_FRAGMENT_SHADER)
        oPosLoc = GLES20.glGetAttribLocation(overlayProgram, "aPosition")
        oUvLoc = GLES20.glGetAttribLocation(overlayProgram, "aUv")
        oMvpLoc = GLES20.glGetUniformLocation(overlayProgram, "uMVP")
        oColorLoc = GLES20.glGetUniformLocation(overlayProgram, "uColor")
        oAlphaLoc = GLES20.glGetUniformLocation(overlayProgram, "uAlpha")
        oModeLoc = GLES20.glGetUniformLocation(overlayProgram, "uMode")
    }

    fun dispose() {
        if (worldProgram != 0) GLES20.glDeleteProgram(worldProgram)
        if (skyProgram != 0) GLES20.glDeleteProgram(skyProgram)
        if (overlayProgram != 0) GLES20.glDeleteProgram(overlayProgram)
        worldProgram = 0
        skyProgram = 0
        overlayProgram = 0
    }

    private fun buildProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(prog)
            GLES20.glDeleteProgram(prog)
            throw RuntimeException("OpenGL program link failed: $log")
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw RuntimeException("Shader compilation failed: $log")
        }
        return shader
    }

    companion object {
        private const val WORLD_VERTEX_SHADER = """
            uniform mat4 uMVP;
            uniform mat4 uModel;
            uniform mat3 uNormalMatrix;

            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aUv;

            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec2 vUv;

            void main() {
                vec4 worldPos = uModel * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = normalize(uNormalMatrix * aNormal);
                vUv = aUv;
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """

        private const val WORLD_FRAGMENT_SHADER = """
            precision mediump float;

            uniform vec3 uColor;
            uniform vec3 uEmissive;
            uniform vec3 uLightDir;
            uniform vec3 uLightColor;
            uniform vec3 uSkyAmbient;
            uniform vec3 uGroundAmbient;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCamPos;
            uniform float uRoughness;
            uniform float uGrainScale;

            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec2 vUv;

            void main() {
                vec3 N = normalize(vNormal);
                vec3 L = normalize(uLightDir);
                vec3 V = normalize(uCamPos - vWorldPos);

                // Subtle procedural stone/metal grain from world coordinates
                float grain = sin(vWorldPos.x * uGrainScale) * cos(vWorldPos.y * uGrainScale * 1.15);
                vec3 albedo = uColor * (1.0 + grain * 0.045);

                // Edge highlight from UV bevels
                float edgeDist = min(min(vUv.x, 1.0 - vUv.x), min(vUv.y, 1.0 - vUv.y));
                float edgeMask = smoothstep(0.0, 0.08, edgeDist);
                albedo = mix(albedo * 0.84, albedo, edgeMask);

                // Wrapped directional diffuse
                float ndl = max(dot(N, L), 0.0);
                float halfLambert = ndl * 0.78 + 0.22;
                vec3 diffuse = albedo * uLightColor * halfLambert;

                // Hemisphere ambient light
                float hemi = N.y * 0.5 + 0.5;
                vec3 ambient = albedo * mix(uGroundAmbient, uSkyAmbient, hemi) * 0.55;

                // Blinn-Phong specular highlight scaled by smoothness
                vec3 H = normalize(L + V);
                float specPower = mix(8.0, 64.0, 1.0 - uRoughness);
                float spec = pow(max(dot(N, H), 0.0), specPower) * (1.0 - uRoughness) * 0.45;
                vec3 specular = uLightColor * spec;

                // Subtle silhouette rim
                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.18;
                vec3 litColor = diffuse + ambient + specular + uSkyAmbient * rim + uEmissive;

                // Exponential squared distance fog
                float dist = length(uCamPos - vWorldPos);
                float fogFactor = 1.0 - exp(-pow(dist * uFogDensity, 2.0));
                vec3 finalColor = mix(litColor, uFogColor, clamp(fogFactor, 0.0, 1.0));

                gl_FragColor = vec4(finalColor, 1.0);
            }
        """

        private const val SKY_VERTEX_SHADER = """
            attribute vec3 aPosition;
            varying vec2 vNdc;
            void main() {
                vNdc = aPosition.xy;
                gl_Position = vec4(aPosition.xy, 0.999, 1.0);
            }
        """

        private const val SKY_FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec3 uTopColor;
            uniform vec3 uHorizonColor;
            uniform vec3 uSunColor;
            varying vec2 vNdc;

            void main() {
                float t = clamp(vNdc.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 grad = mix(uHorizonColor, uTopColor, smoothstep(0.05, 0.95, t));
                float sunDist = length(vNdc - vec2(0.45, 0.52));
                float sunGlow = exp(-sunDist * sunDist * 6.5) * 0.36;
                gl_FragColor = vec4(grad + uSunColor * sunGlow, 1.0);
            }
        """

        private const val OVERLAY_VERTEX_SHADER = """
            uniform mat4 uMVP;
            attribute vec3 aPosition;
            attribute vec2 aUv;
            varying vec2 vUv;

            void main() {
                vUv = aUv;
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """

        private const val OVERLAY_FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec3 uColor;
            uniform float uAlpha;
            uniform int uMode;
            varying vec2 vUv;

            void main() {
                vec2 centered = vUv * 2.0 - 1.0;
                float r2 = dot(centered, centered);
                if (r2 > 1.0) discard;
                float falloff = smoothstep(1.0, 0.05, r2);
                float alpha = (uMode == 0) ? falloff * uAlpha : falloff * falloff * uAlpha;
                gl_FragColor = vec4(uColor, alpha);
            }
        """
    }
}
