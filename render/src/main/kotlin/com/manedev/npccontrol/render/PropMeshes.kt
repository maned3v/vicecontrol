package com.manedev.npccontrol.render

import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.manedev.npccontrol.core.CityLayout
import com.manedev.npccontrol.core.Prop
import com.manedev.npccontrol.core.PropType
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Geometria low-poly degli oggetti di scena, unita in un'unica mesh con colore per vertice.
 * Convenzione di rotazione (come nello shader dei personaggi): yaw ruota +Z locale verso +X.
 */
internal object PropMeshes {

    fun build(engine: Engine, city: CityLayout): Mesh {
        val mb = MeshBuilder()
        val loungers = ArrayList<Prop>()
        for (p in city.props) {
            when (p.type) {
                PropType.CAR -> car(mb, p)
                PropType.PALM -> palm(mb, p)
                PropType.LOUNGER -> { lounger(mb, p); loungers += p }
            }
        }
        // Le sdraio sono generate a coppie consecutive: un ombrellone per coppia.
        for (k in 0 until loungers.size - 1 step 2) umbrella(mb, loungers[k], loungers[k + 1])
        val h = city.halfSize + 5f
        return mb.buildColored(engine, Box(0f, 4f, 0f, h, 6f, h))
    }

    // ------------------------------------------------------------------ oggetti

    private fun car(mb: MeshBuilder, p: Prop) {
        val xf = Placement(p.x, 0f, p.z, p.yaw)
        val paint = color(Palette.carPaints[p.variant % Palette.carPaints.size])
        val dark = color(Palette.TIRE)
        for (sx in floatArrayOf(-0.82f, 0.82f)) for (sz in floatArrayOf(-1.3f, 1.3f)) {
            box(mb, xf, sx, 0.3f, sz, 0.26f, 0.6f, 0.62f, dark)
        }
        box(mb, xf, 0f, 0.62f, 0f, 1.8f, 0.6f, 4.0f, paint)
        box(mb, xf, 0f, 1.17f, -0.25f, 1.6f, 0.5f, 2.0f, color(Palette.GLASS))
        box(mb, xf, 0f, 1.45f, -0.25f, 1.66f, 0.08f, 2.1f, paint)
        for (sx in floatArrayOf(-0.6f, 0.6f)) {
            box(mb, xf, sx, 0.72f, 2.0f, 0.34f, 0.14f, 0.04f, color(Palette.HEADLIGHT))
            box(mb, xf, sx, 0.72f, -2.0f, 0.34f, 0.14f, 0.04f, color(Palette.TAILLIGHT))
        }
    }

    private fun palm(mb: MeshBuilder, p: Prop) {
        val h = p.size
        val lx = sin(p.yaw)
        val lz = cos(p.yaw)
        val trunk = color(Palette.PALM_TRUNK)
        mb.color = trunk
        val segments = 5
        var prev = floatArrayOf(p.x, 0f, p.z)
        for (i in 1..segments) {
            val t = i.toFloat() / segments
            val lean = t * t * 1.1f
            val cur = floatArrayOf(p.x + lx * lean, t * h, p.z + lz * lean)
            val r0 = 0.22f - 0.08f * (i - 1) / segments
            val r1 = 0.22f - 0.08f * i / segments
            frustum(mb, prev, cur, r0, r1, sides = 6)
            prev = cur
        }
        val crown = floatArrayOf(prev[0], prev[1] + 0.05f, prev[2])
        // noci di cocco
        box(mb, Placement(crown[0], 0f, crown[2], 0f), 0f, crown[1] - 0.2f, 0f, 0.32f, 0.22f, 0.32f, color(Palette.COCONUT))

        val fronds = 7
        for (k in 0 until fronds) {
            val a = p.yaw + k * (2f * Math.PI.toFloat() / fronds)
            val dx = sin(a)
            val dz = cos(a)
            val px = cos(a) * 0.45f
            val pz = -sin(a) * 0.45f
            val mid = floatArrayOf(crown[0] + dx * 1.2f, crown[1] + 0.35f, crown[2] + dz * 1.2f)
            val tip = floatArrayOf(crown[0] + dx * 2.5f, crown[1] - 0.75f, crown[2] + dz * 2.5f)
            val ml = floatArrayOf(mid[0] + px, mid[1], mid[2] + pz)
            val mr = floatArrayOf(mid[0] - px, mid[1], mid[2] - pz)
            mb.color = color(if (k % 2 == 0) Palette.PALM_LEAF else Palette.PALM_LEAF_LIGHT)
            doubleTriangle(mb, crown, ml, mr)
            doubleTriangle(mb, ml, tip, mr)
        }
    }

    private fun lounger(mb: MeshBuilder, p: Prop) {
        val xf = Placement(p.x, 0f, p.z, p.yaw + HALF_PI) // yaw 0 = rivolta verso +X
        val frame = color(Palette.LOUNGER_FRAME)
        val cushion = color(Palette.loungerCushions[p.variant % Palette.loungerCushions.size])
        // In coordinate locali la sdraio è lunga lungo Z (dopo la rotazione: lungo X).
        for (sx in floatArrayOf(-0.25f, 0.25f)) for (sz in floatArrayOf(-0.8f, 0.8f)) {
            box(mb, xf, sx, 0.15f, sz, 0.05f, 0.3f, 0.05f, frame)
        }
        box(mb, xf, 0f, 0.32f, 0f, 0.65f, 0.06f, 1.9f, frame)
        box(mb, xf, 0f, 0.38f, 0.25f, 0.6f, 0.07f, 1.3f, cushion)
        // Schienale sollevato verso l'entroterra (-Z locale), inclinato di 50°.
        box(mb, xf, 0f, 0.55f, -0.72f, 0.6f, 0.07f, 0.6f, cushion, pitch = 0.87f)
    }

    private fun umbrella(mb: MeshBuilder, a: Prop, b: Prop) {
        val x = (a.x + b.x) / 2f - 1.25f
        val z = (a.z + b.z) / 2f
        mb.color = color(Palette.LOUNGER_FRAME)
        frustum(mb, floatArrayOf(x, 0f, z), floatArrayOf(x, 2.3f, z), 0.04f, 0.04f, sides = 5)
        mb.color = color(Palette.loungerCushions[a.variant % Palette.loungerCushions.size])
        frustum(mb, floatArrayOf(x, 2.0f, z), floatArrayOf(x, 2.55f, z), 1.35f, 0.02f, sides = 8)
    }

    // ------------------------------------------------------------------ primitive

    /** Posizione e rotazione (yaw) di un oggetto nel mondo. */
    private class Placement(val x: Float, val y: Float, val z: Float, yaw: Float) {
        val c = cos(yaw)
        val s = sin(yaw)

        /** Ruota un vettore locale nel mondo (stessa convenzione dello shader). */
        fun rotate(v: FloatArray) = floatArrayOf(c * v[0] + s * v[2], v[1], -s * v[0] + c * v[2])
        fun point(v: FloatArray) = rotate(v).let { floatArrayOf(it[0] + x, it[1] + y, it[2] + z) }
    }

    /**
     * Parallelepipedo con centro (cx, cy, cz) e dimensioni (sx, sy, sz) nello spazio dell'oggetto,
     * eventualmente inclinato di [pitch] radianti attorno al proprio asse X.
     */
    private fun box(
        mb: MeshBuilder, xf: Placement,
        cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float,
        color: FloatArray, pitch: Float = 0f,
    ) {
        mb.color = color
        val cp = cos(pitch)
        val sp = sin(pitch)
        fun tilt(v: FloatArray) = floatArrayOf(v[0], cp * v[1] - sp * v[2], sp * v[1] + cp * v[2])
        for (f in FACES) {
            val n = xf.rotate(tilt(floatArrayOf(f[0], f[1], f[2])))
            fun corner(su: Float, sv: Float): Int {
                val local = floatArrayOf(
                    (f[0] + f[3] * su + f[6] * sv) * 0.5f * sx,
                    (f[1] + f[4] * su + f[7] * sv) * 0.5f * sy,
                    (f[2] + f[5] * su + f[8] * sv) * 0.5f * sz,
                )
                val t = tilt(local)
                val w = xf.point(floatArrayOf(t[0] + cx, t[1] + cy, t[2] + cz))
                return mb.vertex(w[0], w[1], w[2], n[0], n[1], n[2])
            }
            mb.quad(corner(-1f, -1f), corner(1f, -1f), corner(1f, 1f), corner(-1f, 1f))
        }
    }

    /** Tronco di cono tra i punti [a] e [b] (raggi r0, r1), con facce sempre rivolte all'esterno. */
    private fun frustum(mb: MeshBuilder, a: FloatArray, b: FloatArray, r0: Float, r1: Float, sides: Int) {
        val axis = normalize(sub(b, a))
        val ref = if (kotlin.math.abs(axis[1]) < 0.9f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
        val u = normalize(cross(axis, ref))
        val v = cross(axis, u)
        val h = length(sub(b, a))
        for (k in 0 until sides) {
            val a0 = k * TWO_PI / sides
            val a1 = (k + 1) * TWO_PI / sides
            val d0 = add(scale(u, cos(a0)), scale(v, sin(a0)))
            val d1 = add(scale(u, cos(a1)), scale(v, sin(a1)))
            val b0 = add(a, scale(d0, r0))
            val b1 = add(a, scale(d1, r0))
            val t0 = add(b, scale(d0, r1))
            val t1 = add(b, scale(d1, r1))
            // normale della superficie laterale (inclinata per i coni), per vertice
            val n0 = normalize(add(scale(d0, h), scale(axis, r0 - r1)))
            val n1 = normalize(add(scale(d1, h), scale(axis, r0 - r1)))
            val vb0 = mb.vertex(b0[0], b0[1], b0[2], n0[0], n0[1], n0[2])
            val vb1 = mb.vertex(b1[0], b1[1], b1[2], n1[0], n1[1], n1[2])
            val vt1 = mb.vertex(t1[0], t1[1], t1[2], n1[0], n1[1], n1[2])
            val vt0 = mb.vertex(t0[0], t0[1], t0[2], n0[0], n0[1], n0[2])
            // ordine antiorario visto da fuori: lo verifichiamo con la normale geometrica
            val face = cross(sub(b1, b0), sub(t1, b0))
            if (dot(face, add(d0, d1)) >= 0f) mb.quad(vb0, vb1, vt1, vt0) else mb.quad(vb0, vt0, vt1, vb1)
        }
    }

    /** Triangolo visibile da entrambi i lati (fronde delle palme). */
    private fun doubleTriangle(mb: MeshBuilder, p0: FloatArray, p1: FloatArray, p2: FloatArray) {
        var n = normalize(cross(sub(p1, p0), sub(p2, p0)))
        if (n[1] < 0f) n = scale(n, -1f)
        // lato superiore
        val up = if (dot(cross(sub(p1, p0), sub(p2, p0)), n) > 0f) arrayOf(p0, p1, p2) else arrayOf(p0, p2, p1)
        val i0 = mb.vertex(up[0][0], up[0][1], up[0][2], n[0], n[1], n[2])
        val i1 = mb.vertex(up[1][0], up[1][1], up[1][2], n[0], n[1], n[2])
        val i2 = mb.vertex(up[2][0], up[2][1], up[2][2], n[0], n[1], n[2])
        mb.triangle(i0, i1, i2)
        // lato inferiore
        val j0 = mb.vertex(up[0][0], up[0][1], up[0][2], -n[0], -n[1], -n[2])
        val j1 = mb.vertex(up[2][0], up[2][1], up[2][2], -n[0], -n[1], -n[2])
        val j2 = mb.vertex(up[1][0], up[1][1], up[1][2], -n[0], -n[1], -n[2])
        mb.triangle(j0, j1, j2)
    }

    private fun color(rgb: Int): FloatArray = Palette.linear(rgb).let { floatArrayOf(it[0], it[1], it[2], 1f) }

    private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    private fun add(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] + b[0], a[1] + b[1], a[2] + b[2])
    private fun scale(a: FloatArray, s: Float) = floatArrayOf(a[0] * s, a[1] * s, a[2] * s)
    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
        a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0],
    )
    private fun length(a: FloatArray) = sqrt(dot(a, a))
    private fun normalize(a: FloatArray) = length(a).let { l -> if (l > 1e-6f) scale(a, 1f / l) else a }

    /** Facce del cubo: normale, asse u, asse v con u × v = normale (come Meshes.unitBox). */
    private val FACES = arrayOf(
        floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f),
        floatArrayOf(-1f, 0f, 0f, 0f, 0f, 1f, 0f, 1f, 0f),
        floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, -1f),
        floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f),
        floatArrayOf(0f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f),
        floatArrayOf(0f, 0f, -1f, -1f, 0f, 0f, 0f, 1f, 0f),
    )

    private const val TWO_PI = (2.0 * Math.PI).toFloat()
    private const val HALF_PI = (Math.PI / 2).toFloat()
}
