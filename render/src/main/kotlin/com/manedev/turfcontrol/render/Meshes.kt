package com.manedev.turfcontrol.render

import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.IndexBuffer
import com.google.android.filament.MathUtils
import com.google.android.filament.VertexBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Geometria procedurale: posizioni, normali (convertite in tangent frame) e indici. */
internal class MeshBuilder {
    private val positions = ArrayList<Float>()
    private val normals = ArrayList<Float>()
    private val indices = ArrayList<Int>()
    private val colors = ArrayList<Float>()

    /** Colore lineare RGBA applicato ai vertici successivi (usato solo da [buildColored]). */
    var color: FloatArray = floatArrayOf(1f, 1f, 1f, 1f)

    val vertexCount get() = positions.size / 3

    fun vertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float): Int {
        positions += x; positions += y; positions += z
        normals += nx; normals += ny; normals += nz
        colors += color[0]; colors += color[1]; colors += color[2]; colors += color[3]
        return vertexCount - 1
    }

    fun triangle(a: Int, b: Int, c: Int) {
        indices += a; indices += b; indices += c
    }

    /** Quad con vertici in ordine antiorario visto dall'esterno. */
    fun quad(a: Int, b: Int, c: Int, d: Int) {
        triangle(a, b, c); triangle(a, c, d)
    }

    fun build(engine: Engine, bounds: Box): Mesh = build(engine, bounds, withColors = false)

    /** Come [build], con l'attributo COLOR per vertice (materiali che richiedono `color`). */
    fun buildColored(engine: Engine, bounds: Box): Mesh = build(engine, bounds, withColors = true)

    private fun build(engine: Engine, bounds: Box, withColors: Boolean): Mesh {
        val n = vertexCount
        val posBuf = directBuffer(n * 3 * 4)
        positions.forEach { posBuf.putFloat(it) }
        posBuf.flip()

        val tanBuf = directBuffer(n * 4 * 4)
        val q = FloatArray(4)
        for (i in 0 until n) {
            val nx = normals[i * 3]; val ny = normals[i * 3 + 1]; val nz = normals[i * 3 + 2]
            // Tangente qualsiasi ortogonale alla normale (non usiamo normal map).
            var tx: Float; var ty: Float; var tz: Float
            if (abs(ny) < 0.99f) { tx = nz; ty = 0f; tz = -nx } else { tx = 1f; ty = 0f; tz = 0f }
            val tl = sqrt(tx * tx + ty * ty + tz * tz)
            tx /= tl; ty /= tl; tz /= tl
            val bx = ny * tz - nz * ty
            val by = nz * tx - nx * tz
            val bz = nx * ty - ny * tx
            MathUtils.packTangentFrame(tx, ty, tz, bx, by, bz, nx, ny, nz, q)
            q.forEach { tanBuf.putFloat(it) }
        }
        tanBuf.flip()

        val wide = n > 65535
        val idxBuf = directBuffer(indices.size * if (wide) 4 else 2)
        if (wide) indices.forEach { idxBuf.putInt(it) } else indices.forEach { idxBuf.putShort(it.toShort()) }
        idxBuf.flip()

        val vbBuilder = VertexBuffer.Builder()
            .vertexCount(n)
            .bufferCount(if (withColors) 3 else 2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
        if (withColors) vbBuilder.attribute(VertexBuffer.VertexAttribute.COLOR, 2, VertexBuffer.AttributeType.FLOAT4, 0, 16)
        val vb = vbBuilder.build(engine)
        vb.setBufferAt(engine, 0, posBuf)
        vb.setBufferAt(engine, 1, tanBuf)
        if (withColors) {
            val colBuf = directBuffer(n * 4 * 4)
            colors.forEach { colBuf.putFloat(it) }
            colBuf.flip()
            vb.setBufferAt(engine, 2, colBuf)
        }

        val ib = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(if (wide) IndexBuffer.Builder.IndexType.UINT else IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, idxBuf)
        return Mesh(vb, ib, indices.size, bounds)
    }

    private fun directBuffer(bytes: Int): ByteBuffer =
        ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
}

internal class Mesh(
    val vertexBuffer: VertexBuffer,
    val indexBuffer: IndexBuffer,
    val indexCount: Int,
    val bounds: Box,
) {
    fun destroy(engine: Engine) {
        engine.destroyVertexBuffer(vertexBuffer)
        engine.destroyIndexBuffer(indexBuffer)
    }
}

internal object Meshes {

    /** Cubo unitario con base sul piano y=0: x,z in [-0.5, 0.5], y in [0, 1]. */
    fun unitBox(engine: Engine): Mesh {
        val mb = MeshBuilder()
        // normale, asse u, asse v con u × v = normale
        val faces = arrayOf(
            floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f),
            floatArrayOf(-1f, 0f, 0f, 0f, 0f, 1f, 0f, 1f, 0f),
            floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, -1f),
            floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f),
            floatArrayOf(0f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f),
            floatArrayOf(0f, 0f, -1f, -1f, 0f, 0f, 0f, 1f, 0f),
        )
        for (f in faces) {
            val (nx, ny, nz) = Triple(f[0], f[1], f[2])
            val cx = nx * 0.5f; val cy = 0.5f + ny * 0.5f; val cz = nz * 0.5f
            fun corner(su: Float, sv: Float) = mb.vertex(
                cx + (f[3] * su + f[6] * sv) * 0.5f,
                cy + (f[4] * su + f[7] * sv) * 0.5f,
                cz + (f[5] * su + f[8] * sv) * 0.5f,
                nx, ny, nz,
            )
            mb.quad(corner(-1f, -1f), corner(1f, -1f), corner(1f, 1f), corner(-1f, 1f))
        }
        return mb.build(engine, Box(0f, 0.5f, 0f, 0.5f, 0.5f, 0.5f))
    }

    /**
     * Personaggio low-poly: corpo cilindrico, testa sferica e un piccolo "naso" che indica
     * la direzione (+Z locale = avanti). Altezza totale circa 1.1 m.
     */
    fun character(engine: Engine): Mesh {
        val mb = MeshBuilder()
        val seg = 8
        val bodyR = 0.24f
        val bodyH = 0.72f

        // Corpo: lati
        for (k in 0 until seg) {
            val a0 = k * TWO_PI / seg
            val a1 = (k + 1) * TWO_PI / seg
            val s0 = sin(a0); val c0 = cos(a0); val s1 = sin(a1); val c1 = cos(a1)
            val b0 = mb.vertex(bodyR * s0, 0f, bodyR * c0, s0, 0f, c0)
            val b1 = mb.vertex(bodyR * s1, 0f, bodyR * c1, s1, 0f, c1)
            val t1 = mb.vertex(bodyR * s1, bodyH, bodyR * c1, s1, 0f, c1)
            val t0 = mb.vertex(bodyR * s0, bodyH, bodyR * c0, s0, 0f, c0)
            mb.quad(b0, b1, t1, t0)
        }
        // Corpo: tappo superiore
        val center = mb.vertex(0f, bodyH, 0f, 0f, 1f, 0f)
        for (k in 0 until seg) {
            val a0 = k * TWO_PI / seg
            val a1 = (k + 1) * TWO_PI / seg
            val v0 = mb.vertex(bodyR * sin(a0), bodyH, bodyR * cos(a0), 0f, 1f, 0f)
            val v1 = mb.vertex(bodyR * sin(a1), bodyH, bodyR * cos(a1), 0f, 1f, 0f)
            mb.triangle(center, v0, v1)
        }

        // Testa: sfera lat/long
        val headR = 0.17f
        val headY = bodyH + 0.21f
        val rings = 5
        val first = mb.vertexCount
        for (i in 0..rings) {
            val th = i * PI / rings
            for (j in 0..seg) {
                val ph = j * TWO_PI / seg
                val nx = sin(th) * sin(ph); val ny = cos(th); val nz = sin(th) * cos(ph)
                mb.vertex(headR * nx, headY + headR * ny, headR * nz, nx, ny, nz)
            }
        }
        val row = seg + 1
        for (i in 0 until rings) {
            for (j in 0 until seg) {
                val t0 = first + i * row + j
                val t1 = t0 + 1
                val b0 = t0 + row
                val b1 = b0 + 1
                mb.quad(b0, b1, t1, t0)
            }
        }

        // Naso: piccola piramide davanti alla testa
        val tip = floatArrayOf(0f, headY, headR + 0.09f)
        val base = arrayOf(
            floatArrayOf(-0.05f, headY - 0.04f, headR - 0.02f),
            floatArrayOf(0.05f, headY - 0.04f, headR - 0.02f),
            floatArrayOf(0.05f, headY + 0.04f, headR - 0.02f),
            floatArrayOf(-0.05f, headY + 0.04f, headR - 0.02f),
        )
        for (k in 0 until 4) {
            val p0 = base[k]; val p1 = base[(k + 1) % 4]
            val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
            val vx = tip[0] - p0[0]; val vy = tip[1] - p0[1]; val vz = tip[2] - p0[2]
            var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
            val l = sqrt(nx * nx + ny * ny + nz * nz)
            nx /= l; ny /= l; nz /= l
            val a = mb.vertex(p0[0], p0[1], p0[2], nx, ny, nz)
            val b = mb.vertex(p1[0], p1[1], p1[2], nx, ny, nz)
            val c = mb.vertex(tip[0], tip[1], tip[2], nx, ny, nz)
            mb.triangle(a, b, c)
        }

        return mb.build(engine, Box(0f, 0.55f, 0f, 0.3f, 0.6f, 0.35f))
    }

    private const val PI = Math.PI.toFloat()
    private const val TWO_PI = (2.0 * Math.PI).toFloat()
}
