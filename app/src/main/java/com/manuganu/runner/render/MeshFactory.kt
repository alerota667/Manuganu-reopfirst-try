package com.manuganu.runner.render

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Manages GPU vertex/index buffers and procedural 3D geometry builders.
 * Vertex stride: [x, y, z, nx, ny, nz, u, v] (8 floats = 32 bytes).
 */
class MeshFactory {

    class MeshBuffer(
        vertices: FloatArray,
        indices: ShortArray
    ) {
        private var vboId = 0
        private var iboId = 0
        val indexCount = indices.size

        init {
            val ids = IntArray(2)
            GLES20.glGenBuffers(2, ids, 0)
            vboId = ids[0]
            iboId = ids[1]

            val vBuf = ByteBuffer.allocateDirect(vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(vertices)
            vBuf.position(0)

            val iBuf = ByteBuffer.allocateDirect(indices.size * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()
                .put(indices)
            iBuf.position(0)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vertices.size * 4, vBuf, GLES20.GL_STATIC_DRAW)

            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, iBuf, GLES20.GL_STATIC_DRAW)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        }

        fun draw(posLoc: Int, normLoc: Int, uvLoc: Int) {
            if (vboId == 0 || iboId == 0) return
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)

            val stride = 8 * 4
            GLES20.glEnableVertexAttribArray(posLoc)
            GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, stride, 0)

            if (normLoc >= 0) {
                GLES20.glEnableVertexAttribArray(normLoc)
                GLES20.glVertexAttribPointer(normLoc, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
            }
            if (uvLoc >= 0) {
                GLES20.glEnableVertexAttribArray(uvLoc)
                GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)
            }

            GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0)

            GLES20.glDisableVertexAttribArray(posLoc)
            if (normLoc >= 0) GLES20.glDisableVertexAttribArray(normLoc)
            if (uvLoc >= 0) GLES20.glDisableVertexAttribArray(uvLoc)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        }

        fun dispose() {
            val ids = intArrayOf(vboId, iboId)
            GLES20.glDeleteBuffers(2, ids, 0)
            vboId = 0
            iboId = 0
        }
    }

    lateinit var box: MeshBuffer
        private set
    lateinit var cylinder: MeshBuffer
        private set
    lateinit var sphere: MeshBuffer
        private set
    lateinit var cone: MeshBuffer
        private set
    lateinit var blade: MeshBuffer
        private set
    lateinit var starToken: MeshBuffer
        private set
    lateinit var shadowDisc: MeshBuffer
        private set
    lateinit var billboardQuad: MeshBuffer
        private set
    lateinit var skyQuad: MeshBuffer
        private set

    fun initAll() {
        box = createUnitBox()
        cylinder = createCylinder(18)
        sphere = createSphere(12, 18)
        cone = createCone(14)
        blade = createPendulumBlade()
        starToken = createStarToken()
        shadowDisc = createShadowDisc()
        billboardQuad = createBillboardQuad()
        skyQuad = createSkyQuad()
    }

    fun disposeAll() {
        if (::box.isInitialized) box.dispose()
        if (::cylinder.isInitialized) cylinder.dispose()
        if (::sphere.isInitialized) sphere.dispose()
        if (::cone.isInitialized) cone.dispose()
        if (::blade.isInitialized) blade.dispose()
        if (::starToken.isInitialized) starToken.dispose()
        if (::shadowDisc.isInitialized) shadowDisc.dispose()
        if (::billboardQuad.isInitialized) billboardQuad.dispose()
        if (::skyQuad.isInitialized) skyQuad.dispose()
    }

    private fun createUnitBox(): MeshBuffer {
        val v = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 0f, 0f,
            0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 1f, 0f,
            0.5f, 0.5f, 0.5f, 0f, 0f, 1f, 1f, 1f,
            -0.5f, 0.5f, 0.5f, 0f, 0f, 1f, 0f, 1f,
            // Back (-Z)
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f, 0f, 0f,
            -0.5f, -0.5f, -0.5f, 0f, 0f, -1f, 1f, 0f,
            -0.5f, 0.5f, -0.5f, 0f, 0f, -1f, 1f, 1f,
            0.5f, 0.5f, -0.5f, 0f, 0f, -1f, 0f, 1f,
            // Top (+Y)
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 0f, 0f,
            0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 1f, 0f,
            0.5f, 0.5f, -0.5f, 0f, 1f, 0f, 1f, 1f,
            -0.5f, 0.5f, -0.5f, 0f, 1f, 0f, 0f, 1f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 0f, 0f,
            0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 1f, 0f,
            0.5f, -0.5f, 0.5f, 0f, -1f, 0f, 1f, 1f,
            -0.5f, -0.5f, 0.5f, 0f, -1f, 0f, 0f, 1f,
            // Right (+X)
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f, 0f, 0f,
            0.5f, -0.5f, -0.5f, 1f, 0f, 0f, 1f, 0f,
            0.5f, 0.5f, -0.5f, 1f, 0f, 0f, 1f, 1f,
            0.5f, 0.5f, 0.5f, 1f, 0f, 0f, 0f, 1f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f, 0f, 0f,
            -0.5f, -0.5f, 0.5f, -1f, 0f, 0f, 1f, 0f,
            -0.5f, 0.5f, 0.5f, -1f, 0f, 0f, 1f, 1f,
            -0.5f, 0.5f, -0.5f, -1f, 0f, 0f, 0f, 1f
        )
        val idx = ShortArray(36)
        for (face in 0 until 6) {
            val base = (face * 4).toShort()
            val o = face * 6
            idx[o] = base
            idx[o + 1] = (base + 1).toShort()
            idx[o + 2] = (base + 2).toShort()
            idx[o + 3] = base
            idx[o + 4] = (base + 2).toShort()
            idx[o + 5] = (base + 3).toShort()
        }
        return MeshBuffer(v, idx)
    }

    private fun createCylinder(segments: Int): MeshBuffer {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()

        fun pushVert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(nx); verts.add(ny); verts.add(nz)
            verts.add(u); verts.add(v)
        }

        // Side wall
        val sideStart = 0
        for (i in 0..segments) {
            val t = i.toFloat() / segments
            val a = t * (2f * PI.toFloat())
            val cx = cos(a)
            val cz = sin(a)
            pushVert(cx * 0.5f, -0.5f, cz * 0.5f, cx, 0f, cz, t, 0f)
            pushVert(cx * 0.5f, 0.5f, cz * 0.5f, cx, 0f, cz, t, 1f)
        }
        for (i in 0 until segments) {
            val b = (sideStart + i * 2).toShort()
            inds.add(b); inds.add((b + 1).toShort()); inds.add((b + 3).toShort())
            inds.add(b); inds.add((b + 3).toShort()); inds.add((b + 2).toShort())
        }

        // Top cap
        val topCenter = (verts.size / 8).toShort()
        pushVert(0f, 0.5f, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
        for (i in 0..segments) {
            val a = (i.toFloat() / segments) * (2f * PI.toFloat())
            pushVert(cos(a) * 0.5f, 0.5f, sin(a) * 0.5f, 0f, 1f, 0f, 0.5f + cos(a) * 0.5f, 0.5f + sin(a) * 0.5f)
        }
        for (i in 0 until segments) {
            inds.add(topCenter)
            inds.add((topCenter + 1 + i + 1).toShort())
            inds.add((topCenter + 1 + i).toShort())
        }

        // Bottom cap
        val botCenter = (verts.size / 8).toShort()
        pushVert(0f, -0.5f, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
        for (i in 0..segments) {
            val a = (i.toFloat() / segments) * (2f * PI.toFloat())
            pushVert(cos(a) * 0.5f, -0.5f, sin(a) * 0.5f, 0f, -1f, 0f, 0.5f + cos(a) * 0.5f, 0.5f + sin(a) * 0.5f)
        }
        for (i in 0 until segments) {
            inds.add(botCenter)
            inds.add((botCenter + 1 + i).toShort())
            inds.add((botCenter + 1 + i + 1).toShort())
        }

        return MeshBuffer(verts.toFloatArray(), inds.toShortArray())
    }

    private fun createSphere(rings: Int, sectors: Int): MeshBuffer {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        val r = 0.5f
        for (y in 0..rings) {
            val v = y.toFloat() / rings
            val phi = v * PI.toFloat()
            for (x in 0..sectors) {
                val u = x.toFloat() / sectors
                val theta = u * (2f * PI.toFloat())
                val nx = cos(theta) * sin(phi)
                val ny = cos(phi)
                val nz = sin(theta) * sin(phi)
                verts.add(nx * r); verts.add(ny * r); verts.add(nz * r)
                verts.add(nx); verts.add(ny); verts.add(nz)
                verts.add(u); verts.add(v)
            }
        }
        val stride = sectors + 1
        for (y in 0 until rings) {
            for (x in 0 until sectors) {
                val a = (y * stride + x).toShort()
                val b = ((y + 1) * stride + x).toShort()
                inds.add(a); inds.add(b); inds.add((a + 1).toShort())
                inds.add((a + 1).toShort()); inds.add(b); inds.add((b + 1).toShort())
            }
        }
        return MeshBuffer(verts.toFloatArray(), inds.toShortArray())
    }

    private fun createCone(segments: Int): MeshBuffer {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        fun push(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(nx); verts.add(ny); verts.add(nz)
            verts.add(u); verts.add(v)
        }

        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
            val amid = (a0 + a1) * 0.5f
            val nx = cos(amid) * 0.89f
            val nz = sin(amid) * 0.89f
            val ny = 0.45f
            val base = (verts.size / 8).toShort()
            push(0f, 0.5f, 0f, nx, ny, nz, 0.5f, 1f)
            push(cos(a1) * 0.5f, -0.5f, sin(a1) * 0.5f, nx, ny, nz, 1f, 0f)
            push(cos(a0) * 0.5f, -0.5f, sin(a0) * 0.5f, nx, ny, nz, 0f, 0f)
            inds.add(base); inds.add((base + 1).toShort()); inds.add((base + 2).toShort())
        }

        val botCenter = (verts.size / 8).toShort()
        push(0f, -0.5f, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
        for (i in 0..segments) {
            val a = (i.toFloat() / segments) * (2f * PI.toFloat())
            push(cos(a) * 0.5f, -0.5f, sin(a) * 0.5f, 0f, -1f, 0f, 0.5f + cos(a) * 0.5f, 0.5f + sin(a) * 0.5f)
        }
        for (i in 0 until segments) {
            inds.add(botCenter)
            inds.add((botCenter + 1 + i).toShort())
            inds.add((botCenter + 1 + i + 1).toShort())
        }

        return MeshBuffer(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * Stylized double-edged swinging axe / hammer blade centered at origin.
     */
    private fun createPendulumBlade(): MeshBuffer {
        // Build from 2 beveled diamond/crescent halves extruded along Z
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        val zHalf = 0.20f

        val outline = arrayOf(
            floatArrayOf(-0.95f, -0.22f),
            floatArrayOf(-0.55f, 0.36f),
            floatArrayOf(0.0f, 0.44f),
            floatArrayOf(0.55f, 0.36f),
            floatArrayOf(0.95f, -0.22f),
            floatArrayOf(0.45f, -0.45f),
            floatArrayOf(0.0f, -0.34f),
            floatArrayOf(-0.45f, -0.45f)
        )

        val n = outline.size
        // Front face (+Z)
        val fCenter = 0.toShort()
        verts.addAll(listOf(0f, 0f, zHalf, 0f, 0f, 1f, 0.5f, 0.5f))
        for (p in outline) {
            verts.addAll(listOf(p[0], p[1], zHalf, 0f, 0f, 1f, p[0] * 0.5f + 0.5f, p[1] * 0.5f + 0.5f))
        }
        for (i in 0 until n) {
            inds.add(fCenter)
            inds.add((1 + i).toShort())
            inds.add((1 + (i + 1) % n).toShort())
        }

        // Back face (-Z)
        val bCenter = (verts.size / 8).toShort()
        verts.addAll(listOf(0f, 0f, -zHalf, 0f, 0f, -1f, 0.5f, 0.5f))
        for (p in outline) {
            verts.addAll(listOf(p[0], p[1], -zHalf, 0f, 0f, -1f, p[0] * 0.5f + 0.5f, p[1] * 0.5f + 0.5f))
        }
        for (i in 0 until n) {
            inds.add(bCenter)
            inds.add((bCenter + 1 + (i + 1) % n).toShort())
            inds.add((bCenter + 1 + i).toShort())
        }

        // Perimeter edge quads
        for (i in 0 until n) {
            val p0 = outline[i]
            val p1 = outline[(i + 1) % n]
            val dx = p1[0] - p0[0]
            val dy = p1[1] - p0[1]
            val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
            val nx = dy / len
            val ny = -dx / len
            val base = (verts.size / 8).toShort()
            verts.addAll(listOf(p0[0], p0[1], zHalf, nx, ny, 0f, 0f, 0f))
            verts.addAll(listOf(p1[0], p1[1], zHalf, nx, ny, 0f, 1f, 0f))
            verts.addAll(listOf(p1[0], p1[1], -zHalf, nx, ny, 0f, 1f, 1f))
            verts.addAll(listOf(p0[0], p0[1], -zHalf, nx, ny, 0f, 0f, 1f))
            inds.add(base); inds.add((base + 1).toShort()); inds.add((base + 2).toShort())
            inds.add(base); inds.add((base + 2).toShort()); inds.add((base + 3).toShort())
        }

        return MeshBuffer(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * 5-pointed faceted 3D star medallion for the 3 special stars per level.
     */
    private fun createStarToken(): MeshBuffer {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        val points = 10
        val ring = Array(points) { i ->
            val a = (i.toFloat() / points) * (2f * PI.toFloat()) + (PI.toFloat() * 0.5f)
            val rad = if (i % 2 == 0) 0.56f else 0.25f
            floatArrayOf(cos(a) * rad, sin(a) * rad)
        }
        val zApex = 0.18f

        fun addTri(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float
        ) {
            val ux = bx - ax; val uy = by - ay; val uz = bz - az
            val vx = cx - ax; val vy = cy - ay; val vz = cz - az
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
            nx /= len; ny /= len; nz /= len
            val base = (verts.size / 8).toShort()
            verts.addAll(listOf(ax, ay, az, nx, ny, nz, 0.5f, 0.5f))
            verts.addAll(listOf(bx, by, bz, nx, ny, nz, 1f, 0f))
            verts.addAll(listOf(cx, cy, cz, nx, ny, nz, 0f, 1f))
            inds.add(base); inds.add((base + 1).toShort()); inds.add((base + 2).toShort())
        }

        for (i in 0 until points) {
            val p0 = ring[i]
            val p1 = ring[(i + 1) % points]
            addTri(0f, 0f, zApex, p0[0], p0[1], 0f, p1[0], p1[1], 0f)
            addTri(0f, 0f, -zApex, p1[0], p1[1], 0f, p0[0], p0[1], 0f)
        }

        return MeshBuffer(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * Ground-facing XZ plane quad used for projecting the player's landing shadow disc.
     */
    private fun createShadowDisc(): MeshBuffer {
        val v = floatArrayOf(
            -0.5f, 0f, 0.5f, 0f, 1f, 0f, 0f, 0f,
            0.5f, 0f, 0.5f, 0f, 1f, 0f, 1f, 0f,
            0.5f, 0f, -0.5f, 0f, 1f, 0f, 1f, 1f,
            -0.5f, 0f, -0.5f, 0f, 1f, 0f, 0f, 1f
        )
        val idx = shortArrayOf(0, 1, 2, 0, 2, 3)
        return MeshBuffer(v, idx)
    }

    private fun createBillboardQuad(): MeshBuffer {
        val v = floatArrayOf(
            -0.5f, -0.5f, 0f, 0f, 0f, 1f, 0f, 0f,
            0.5f, -0.5f, 0f, 0f, 0f, 1f, 1f, 0f,
            0.5f, 0.5f, 0f, 0f, 0f, 1f, 1f, 1f,
            -0.5f, 0.5f, 0f, 0f, 0f, 1f, 0f, 1f
        )
        val idx = shortArrayOf(0, 1, 2, 0, 2, 3)
        return MeshBuffer(v, idx)
    }

    private fun createSkyQuad(): MeshBuffer {
        val v = floatArrayOf(
            -1f, -1f, 0f, 0f, 0f, 1f, 0f, 0f,
            1f, -1f, 0f, 0f, 0f, 1f, 1f, 0f,
            1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f,
            -1f, 1f, 0f, 0f, 0f, 1f, 0f, 1f
        )
        val idx = shortArrayOf(0, 1, 2, 0, 2, 3)
        return MeshBuffer(v, idx)
    }
}
