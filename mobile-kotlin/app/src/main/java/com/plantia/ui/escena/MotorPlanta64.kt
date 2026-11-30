package com.plantia.ui.escena

import com.plantia.data.model.Apariencia
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * Plantas en pixel art (64x64): port exacto del motor de la web
 * (`frontend-react/src/components/plantaPixelSprites.js`), para que el movil dibuje pixel a pixel lo mismo.
 *
 * Cada planta se compone con piezas parametricas (hoja, tallo, cilindro, esfera) sobre una maceta, con rampas de
 * 6 tonos, luz desde arriba a la izquierda y contorno oscuro. El balanceo redibuja cada fotograma con las hojas un
 * poco desplazadas, y la planta marchita (o muerta) dobla de verdad sus hojas.
 *
 * Para que salga identico a JavaScript se imitan sus reglas: `Math.round` (empates hacia +infinito), el azar con
 * semilla en enteros de 32 bits, `Math.hypot` de V8 y seno, coseno y potencia de fdlibm (`StrictMath`).
 * `PlantaPixel64Test` compara las huellas de cientos de fotogramas con las que da la web: si se cambia el motor
 * de la web, regenerar `planta64_huellas.txt` (ver el test) y portar aqui el mismo cambio.
 */
object MotorPlanta64 {
    const val LADO = 64
    const val FOTOGRAMAS = 12
    const val ETAPA_MARCHITA = 6
    const val MARCHITA = "marchita"
    const val MUERTA = "muerta"

    /** La maceta la dibuja otro (el estante del invernadero): solo la planta. */
    const val SIN_MACETA = "NINGUNA"

    private const val SUELO = 47
    private const val CX = 32
    private val LUZ = doubleArrayOf(-0.55, -0.83)
    private val CONTORNO = intArrayOf(44, 32, 40)
    private val ESPINA = intArrayOf(244, 236, 208)

    // ---------------------------------------------------------------------------------------------- apariencia

    data class Ap(
        val forma: String,
        val colorHoja: String,
        val tieneFlor: Boolean,
        val colorFlor: String?,
        val tieneFruto: Boolean,
        val colorFruto: String?,
        /** Especie con dibujo propio (ver ESPECIES); null = se dibuja segun la forma. */
        val especie: String? = null
    )

    val APARIENCIA_DEFECTO = Ap("arbusto", "#4f9a52", false, null, true, "#d9473b")

    private val HEX = Regex("^#?([0-9a-f]{6}|[0-9a-f]{3})$", RegexOption.IGNORE_CASE)

    private fun hex(valor: String?, defecto: String?): String? {
        val m = HEX.find((valor ?: "").trim()) ?: return defecto
        val g = m.groupValues[1]
        val h = if (g.length == 3) g.map { "$it$it" }.joinToString("") else g
        return "#${h.lowercase()}"
    }

    fun aparienciaDe(a: Apariencia?): Ap {
        if (a == null) return APARIENCIA_DEFECTO
        return Ap(
            forma = if (a.forma != null && a.forma in FORMAS) a.forma else "arbusto",
            colorHoja = hex(a.colorHoja, APARIENCIA_DEFECTO.colorHoja)!!,
            tieneFlor = a.tieneFlor == true,
            colorFlor = hex(a.colorFlor, null),
            tieneFruto = a.tieneFruto == true,
            colorFruto = hex(a.colorFruto, null),
            especie = a.especie?.takeIf { it in ESPECIES }
        )
    }

    private val SOLO_FOLLAJE = setOf("monstera", "helecho", "palmera", "trepadora")
    private val SOLO_FLOR = setOf("suculenta", "roseta", "cactus")

    /** Como madura la planta en sus dos ultimas etapas: "fruto", "flor" o "follaje". */
    fun cicloDe(ap: Ap): String {
        if (ap.forma in SOLO_FOLLAJE) return "follaje"
        if (ap.forma in SOLO_FLOR) return if (ap.tieneFlor || ap.tieneFruto) "flor" else "follaje"
        if (ap.tieneFruto) return "fruto"
        return if (ap.tieneFlor) "flor" else "follaje"
    }

    // ---------------------------------------------------------------------------------------------- aritmetica de JS

    /** `Math.round` de JavaScript: al entero mas cercano y los empates hacia +infinito. */
    internal fun redondear(x: Double): Double {
        val f = floor(x)
        return if (x - f >= 0.5) f + 1 else f
    }

    private fun ri(x: Double): Int = redondear(x).toInt()
    private fun sin(x: Double) = StrictMath.sin(x)
    private fun cos(x: Double) = StrictMath.cos(x)
    private fun pow(a: Double, b: Double) = StrictMath.pow(a, b)
    private fun sqrt(x: Double) = StrictMath.sqrt(x)

    /** `Math.hypot` de V8 (escala por el mayor y suma de Kahan): Java calcula distinto en el ultimo bit. */
    private fun hypot(a: Double, b: Double): Double {
        val x = abs(a)
        val y = abs(b)
        val mayor = max(x, y)
        if (mayor == 0.0) return 0.0
        var suma = 0.0
        var compensacion = 0.0
        for (v in doubleArrayOf(x, y)) {
            val n = v / mayor
            val sumando = n * n - compensacion
            val previa = suma + sumando
            compensacion = (previa - suma) - sumando
            suma = previa
        }
        return sqrt(suma) * mayor
    }

    // ---------------------------------------------------------------------------------------------- color

    private fun aRgb(h: String): IntArray {
        val n = h.substring(1).toInt(16)
        return intArrayOf((n shr 16) and 255, (n shr 8) and 255, n and 255)
    }

    private fun aHsl(c: IntArray): DoubleArray {
        val r = c[0] / 255.0
        val g = c[1] / 255.0
        val b = c[2] / 255.0
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val l = (mx + mn) / 2
        if (mx == mn) return doubleArrayOf(0.0, 0.0, l)
        val d = mx - mn
        val s = if (l > 0.5) d / (2 - mx - mn) else d / (mx + mn)
        val h = when (mx) {
            r -> (g - b) / d + (if (g < b) 6 else 0)
            g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        }
        return doubleArrayOf(h * 60, s, l)
    }

    private fun deHsl(h: Double, s0: Double, l0: Double): IntArray {
        val s = max(0.0, min(1.0, s0))
        val l = max(0.0, min(1.0, l0))
        val c = (1 - abs(2 * l - 1)) * s
        val x = c * (1 - abs(((h / 60) % 2) - 1))
        val m = l - c / 2
        val (r, g, b) = when {
            h < 60 -> Triple(c, x, 0.0)
            h < 120 -> Triple(x, c, 0.0)
            h < 180 -> Triple(0.0, c, x)
            h < 240 -> Triple(0.0, x, c)
            h < 300 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        return intArrayOf(ri((r + m) * 255), ri((g + m) * 255), ri((b + m) * 255))
    }

    /** Acerca el tono [h] al [objetivo] por el camino corto del circulo cromatico. */
    private fun virar(h: Double, objetivo: Double, t: Double) = (h + ((((objetivo - h + 540) % 360) - 180) * t) + 360) % 360

    private fun mezclar(a: String, b: String, t: Double): String {
        val x = aRgb(a)
        val y = aRgb(b)
        fun c(i: Int) = ri(x[i] * (1 - t) + y[i] * t).toString(16).padStart(2, '0')
        return "#${c(0)}${c(1)}${c(2)}"
    }

    private class Rampa(val tonos: Array<IntArray>) {
        operator fun get(i: Int) = tonos[i]
    }

    /** Rampa de 6 tonos (0 = contorno ... 5 = brillo). La sombra vira a azul y la luz a amarillo. */
    private fun rampa(color: String, hoja: Boolean = false): Rampa {
        val hsl = aHsl(aRgb(color))
        val h = hsl[0]
        var s = hsl[1]
        var l = hsl[2]
        if (hoja) {
            l = max(0.3, min(0.5, l))
            s = max(0.22, min(0.6, s))
        }
        val fria = max(s, 0.16)
        return Rampa(
            arrayOf(
                deHsl(virar(h, 245.0, 0.34), fria * 1.05, l * 0.3),
                deHsl(virar(h, 230.0, 0.22), fria, l * 0.52),
                deHsl(virar(h, 215.0, 0.1), s, l * 0.76),
                deHsl(h, s, l),
                deHsl(virar(h, 62.0, 0.16), s * 0.95, l + (1 - l) * 0.24),
                deHsl(virar(h, 58.0, 0.28), s * 0.85, l + (1 - l) * 0.5),
            )
        )
    }

    // ---------------------------------------------------------------------------------------------- lienzo

    /** d = RGBA; m = mascara de "solido" (lo que recibe contorno). */
    private class Lienzo {
        val d = IntArray(LADO * LADO * 4)
        val m = IntArray(LADO * LADO)
    }

    private fun pon(l: Lienzo, x: Int, y: Int, c: IntArray, solido: Int = 1, alfa: Int = 255) {
        if (x < 0 || x >= LADO || y < 0 || y >= LADO) return
        val i = (y * LADO + x) * 4
        l.d[i] = c[0]; l.d[i + 1] = c[1]; l.d[i + 2] = c[2]; l.d[i + 3] = alfa
        l.m[y * LADO + x] = solido
    }

    private fun hay(l: Lienzo, x: Int, y: Int) = x >= 0 && x < LADO && y >= 0 && y < LADO && l.d[(y * LADO + x) * 4 + 3] > 0

    /** Contorno oscuro alrededor de todo lo solido (solo sobre pixeles vacios). */
    private fun contornear(l: Lienzo) {
        val marca = ArrayList<Int>()
        fun s(xx: Int, yy: Int) = xx >= 0 && xx < LADO && yy >= 0 && yy < LADO && l.m[yy * LADO + xx] == 1
        for (y in 0 until LADO) {
            for (x in 0 until LADO) {
                if (hay(l, x, y)) continue
                if (s(x - 1, y) || s(x + 1, y) || s(x, y - 1) || s(x, y + 1)) marca.add(y * LADO + x)
            }
        }
        for (p in marca) pon(l, p % LADO, p / LADO, CONTORNO, 2)
    }

    /** Azar con semilla (mulberry32): cada fotograma repite exactamente las mismas decisiones. */
    private class Azar(semilla: Int) {
        private var a = semilla
        fun siguiente(): Double {
            a += 0x6d2b79f5
            var t = (a xor (a ushr 15)) * (1 or a)
            t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
            return ((t xor (t ushr 14)).toLong() and 0xffffffffL).toDouble() / 4294967296.0
        }
    }

    // ---------------------------------------------------------------------------------------------- piezas

    private class Rampas(
        val hoja: Rampa, val amarilla: Rampa, val brote: Rampa, val tallo: Rampa, val talloSeco: Rampa,
        val punta: Rampa, val flor: Rampa, val centro: Rampa, val fruto: Rampa, val verde: Rampa,
        val tronco: Rampa, val tutor: Rampa, val semilla: Rampa
    )

    private class Pincel(
        val l: Lienzo,
        val k: Int,
        val marchita: Boolean,
        val azar: Azar,
        var amp: Double,
        var aleteo: Double,
        val caida: Double,
        val R: Rampas,
        val estado: String? = null
    ) {
        fun rng() = azar.siguiente()
    }

    private fun fase(P: Pincel) = (2 * Math.PI * P.k) / FOTOGRAMAS

    /** Viento: desplaza un punto segun su altura sobre la maceta (la base no se mueve). */
    private fun mec(P: Pincel, x: Double, y: Double): DoubleArray {
        val h = max(0.0, SUELO - y) / 44
        val f = fase(P)
        var dx = P.amp * (pow(h, 1.4) * sin(f) + 0.25 * h * sin(2 * f + 1.3))
        if (P.marchita) dx = dx * 0.3 + P.caida * h * h
        return doubleArrayOf(x + dx, y + abs(dx) * 0.12)
    }

    private fun interface Curva {
        fun en(t: Double): DoubleArray
    }

    private fun bez(x0: Double, y0: Double, cx: Double, cy: Double, x1: Double, y1: Double) = Curva { t ->
        doubleArrayOf(
            pow(1 - t, 2.0) * x0 + 2 * (1 - t) * t * cx + t * t * x1,
            pow(1 - t, 2.0) * y0 + 2 * (1 - t) * t * cy + t * t * y1
        )
    }

    private fun muestrear(curva: Curva, n: Int): List<DoubleArray> = (0..n).map { curva.en(it.toDouble() / n) }

    private class Cercano(
        var d: Double = 1e9, var t: Double = 0.0, var lado: Int = 1, var dx: Double = 0.0, var dy: Double = -1.0,
        var atras: Boolean = false, var tNeg: Double = 0.0, var dNeg: Double = 0.0
    )

    /** Punto de la polilinea mas cercano a (x, y): distancia, parametro 0..1, lado y direccion. */
    private fun cercano(pts: List<DoubleArray>, x: Double, y: Double): Cercano {
        val n = pts.size - 1
        val r = Cercano()
        for (i in 0 until n) {
            val ax = pts[i][0]
            val ay = pts[i][1]
            val vx = pts[i + 1][0] - ax
            val vy = pts[i + 1][1] - ay
            val l2 = (vx * vx + vy * vy).let { if (it == 0.0) 1e-6 else it }
            val u = ((x - ax) * vx + (y - ay) * vy) / l2
            val uc = max(0.0, min(1.0, u))
            val d2 = pow(x - ax - vx * uc, 2.0) + pow(y - ay - vy * uc, 2.0)
            if (d2 < r.d) {
                val cruz = vx * (y - ay) - vy * (x - ax)
                val largo = sqrt(l2)
                r.d = d2; r.t = (i + uc) / n; r.lado = if (cruz >= 0) 1 else -1
                r.dx = vx / largo; r.dy = vy / largo
                r.atras = i == 0 && u < 0
                r.tNeg = u / n; r.dNeg = abs(cruz) / largo
            }
        }
        r.d = sqrt(r.d)
        return r
    }

    /** Ancho relativo (0..1) de la hoja a lo largo del nervio (t: 0 = base, 1 = punta). */
    private fun perfil(nombre: String, t: Double): Double = when (nombre) {
        "lanza" -> if (t <= 0 || t >= 1) 0.0 else pow(sin(Math.PI * pow(t, 0.9)), 1.15)
        "gorda" -> if (t <= 0 || t >= 1) 0.0 else pow(sin(Math.PI * pow(t, 0.62)), 0.5)
        "corazon" -> when {
            t >= 1 || t <= -0.14 -> 0.0
            t > 0.2 -> pow(cos(((t - 0.2) / 0.8) * (Math.PI / 2)), 0.85)
            else -> sqrt(max(0.0, 1 - pow((0.2 - t) / 0.34, 2.0)))
        }
        else -> if (t <= 0 || t >= 1) 0.0 else pow(sin(Math.PI * pow(t, 0.75)), 0.8)
    }

    private data class OpHoja(
        val perfil: String = "ovada",
        val capa: Int = 0,
        val cortes: Int = 0,
        val agujeros: Boolean = false,
        val punta: Rampa? = null,
        val curva: Double = 0.14,
        val dientes: Int = 0,
        val rampa: Rampa? = null,
        val nervio: Boolean? = null,
        val nervioTono: Int? = null,
        val marcado: Boolean = false,
        /** Especies: bandas, manchas o bordes de otro color sobre el tono ya calculado (info, tono, borde, x, y, largo). */
        val patron: ((InfoHoja, Int, Boolean, Int, Int, Double) -> IntArray?)? = null
    )

    private class InfoHoja(
        val t: Double, val s: Double, val d: Double, val lado: Int, val dx: Double, val dy: Double, val hueco: Boolean
    )

    /**
     * Hoja: nace en (bx, by), apunta a [ang] grados (0 = arriba, negativo = izquierda) y mide [len] de largo y
     * [ancho] de medio ancho. Con `cortes` se abren ranuras de monstera.
     */
    private fun hoja(P: Pincel, bx: Double, by: Double, ang: Double, len: Double, ancho: Double, o: OpHoja = OpHoja()): DoubleArray {
        var R = o.rampa ?: P.R.hoja
        val desfase = P.rng() * 6.283
        var a = ang
        var L = len
        var cv = o.curva
        if (P.marchita) {
            val sentido = if (a == 0.0) (if (P.rng() < 0.5) -1.0 else 1.0) else sign(a)
            a = max(-168.0, min(168.0, a + sentido * (36 + P.rng() * 24)))
            cv = o.curva + 0.14
            L = len * 0.94
            if (R === P.R.hoja && P.rng() < 0.3) R = P.R.amarilla
        } else {
            a += P.aleteo * sin(fase(P) + desfase)
        }
        val base = mec(P, bx, by)
        val x0 = base[0]
        val y0 = base[1]
        val rad = (a * Math.PI) / 180
        val dx = sin(rad)
        val dy = -cos(rad)
        val x1 = x0 + dx * L
        val y1 = y0 + dy * L
        var nx = -dy
        var ny = dx
        if (ny > 0) { nx = -nx; ny = -ny }
        val k = cv * L * min(1.0, abs(dx) * 1.5)
        val pts = muestrear(bez(x0, y0, (x0 + x1) / 2 + nx * k, (y0 + y1) / 2 + ny * k, x1, y1), 14)
        val ext = if (o.perfil == "corazon") 0.14 else 0.0
        val fino = ancho < 2.3
        val nervio = o.nervio ?: (ancho >= 5)
        val memo = HashMap<Int, InfoHoja?>()

        fun info(x: Int, y: Int): InfoHoja? {
            val clave = y * 256 + x
            if (memo.containsKey(clave)) return memo[clave]
            val q = cercano(pts, x.toDouble(), y.toDouble())
            var t = q.t
            var d = q.d
            var p: InfoHoja? = null
            if (ext != 0.0 && q.atras) { t = q.tNeg; d = q.dNeg }
            // Borde dentado (frondas): el ancho alterna cada `dientes` pixeles a lo largo del nervio
            val diente = if (o.dientes != 0 && floor((t * L) / o.dientes) % 2 == 0.0) 0.6 else 1.0
            val hw = perfil(o.perfil, t) * ancho * diente
            val dentro = (!q.atras || ext != 0.0) && (d <= hw || (d <= 0.5 && t > 0.03 && t < 0.97))
            if (dentro && !(ext != 0.0 && t < 0.05 && d < 0.75)) {
                val s = if (hw > 0) min(1.0, d / hw) else 0.0
                var hueco = false
                if (o.cortes != 0 && t > 0.2 && t < 0.88) {
                    var i = 0
                    while (i < o.cortes && !hueco) {
                        val ti = 0.27 + ((i + 0.5) * 0.56) / o.cortes
                        if (s > 0.36 && abs(t - ti - 0.1 * (s - 0.36)) < 0.55 / L) hueco = true
                        if (o.agujeros && s > 0.13 && s < 0.34 && abs(t - ti + 0.07) < 0.8 / L) hueco = true
                        i++
                    }
                }
                p = InfoHoja(t, s, d, q.lado, q.dx, q.dy, hueco)
            }
            memo[clave] = p
            return p
        }

        val m = ceil(ancho).toInt() + 2
        val minX = pts.minOf { it[0] }
        val maxX = pts.maxOf { it[0] }
        val minY = pts.minOf { it[1] }
        val maxY = pts.maxOf { it[1] }
        for (y in floor(minY).toInt() - m..ceil(maxY).toInt() + m) {
            for (x in floor(minX).toInt() - m..ceil(maxX).toInt() + m) {
                val p = info(x, y) ?: continue
                val borde = info(x - 1, y) == null || info(x + 1, y) == null || info(x, y - 1) == null || info(x, y + 1) == null
                val luz = (-p.dy * LUZ[0] + p.dx * LUZ[1]) * p.lado > 0
                var tono = when {
                    p.hueco -> 0
                    fino -> if (p.t > 0.8) 4 else if (luz) 4 else 3
                    borde -> if (o.marcado) (if (luz) 1 else 0) else if (luz) 2 else 1
                    nervio && p.d < 0.6 && p.t > 0.06 && p.t < 0.82 -> o.nervioTono ?: 5
                    luz -> if (p.s > 0.3 && p.s < 0.6 && p.t > 0.26 && p.t < 0.46 && ancho >= 4) 5 else 4
                    else -> if (p.s > 0.6) 2 else 3
                }
                tono = max(if (p.hueco) 0 else 1, tono - o.capa)
                val propio = o.patron?.invoke(p, tono, borde, x, y, L)
                pon(P.l, x, y, propio ?: if (o.punta != null && p.t > 0.88) o.punta[tono] else R[tono])
            }
        }
        return doubleArrayOf(x1, y1)
    }

    private data class OpCurva(val grosor: Int = 1, val capa: Int = 0, val rampa: Rampa? = null, val tope: Int? = null)

    /** Tallo o rama: curva de 1 o 2 pixeles de grosor. */
    private fun curva(P: Pincel, x0: Double, y0: Double, cx: Double, cy: Double, x1: Double, y1: Double, o: OpCurva = OpCurva()) {
        val R = if (P.marchita && o.rampa == null) P.R.talloSeco else o.rampa ?: P.R.tallo
        val a = mec(P, x0, y0)
        val c = mec(P, cx, cy)
        val b = mec(P, x1, y1)
        val n = ceil((abs(x1 - x0) + abs(y1 - y0) + abs(cx - x0)) * 1.5).toInt() + 2
        val horizontal = abs(x1 - x0) > abs(y1 - y0)
        for (pt in muestrear(bez(a[0], a[1], c[0], c[1], b[0], b[1]), n)) {
            val px = ri(pt[0])
            val py = ri(pt[1])
            if (o.tope != null && py > o.tope) continue
            if (o.grosor == 1) {
                pon(P.l, px, py, R[max(1, 2 - o.capa)])
            } else if (horizontal) {
                pon(P.l, px, py, R[3])
                pon(P.l, px, py + 1, R[1])
            } else {
                pon(P.l, px, py, R[3])
                pon(P.l, px + 1, py, R[1])
            }
        }
    }

    private data class OpCilindro(
        val costillas: Boolean = false, val anillos: Boolean = false, val tope: Int = LADO,
        val rampa: Rampa? = null, val espinas: IntArray? = null
    )

    private class DatoCilindro(val u: Double, val d: Double, val r: Double)

    /** Cilindro con extremos redondos y sombreado de volumen (cactus, troncos, tutor). */
    private fun cilindro(P: Pincel, x0: Double, y0: Double, x1: Double, y1: Double, r0: Double, r1: Double, o: OpCilindro = OpCilindro()) {
        val R = o.rampa ?: P.R.hoja
        val a = mec(P, x0, y0)
        val b = mec(P, x1, y1)
        val vx = b[0] - a[0]
        val vy = b[1] - a[1]
        val l2 = (vx * vx + vy * vy).let { if (it == 0.0) 1e-6 else it }
        val largo = sqrt(l2)
        val rm = max(r0, r1) + 1
        fun dato(x: Int, y: Int): DatoCilindro? {
            val u = max(0.0, min(1.0, ((x - a[0]) * vx + (y - a[1]) * vy) / l2))
            val d = hypot(x - a[0] - vx * u, y - a[1] - vy * u)
            val r = r0 + (r1 - r0) * u
            return if (y <= o.tope && d <= r + 0.15) DatoCilindro(u, d, r) else null
        }
        for (y in floor(min(a[1], b[1]) - rm).toInt()..ceil(max(a[1], b[1]) + rm).toInt()) {
            for (x in floor(min(a[0], b[0]) - rm).toInt()..ceil(max(a[0], b[0]) + rm).toInt()) {
                val p = dato(x, y) ?: continue
                val lado = if (vx * (y - a[1]) - vy * (x - a[0]) >= 0) 1 else -1
                val luz = ((-vy / largo) * LUZ[0] + (vx / largo) * LUZ[1]) * lado > 0
                val s = min(1.0, p.d / p.r)
                val mm = if (luz) s else -s
                val borde = dato(x - 1, y) == null || dato(x + 1, y) == null || dato(x, y - 1) == null || (y < o.tope && dato(x, y + 1) == null)
                val tono = if (borde) {
                    if (luz) 1 else 0
                } else when {
                    mm > 0.82 -> 3
                    mm > 0.56 -> 4
                    mm > 0.38 -> 5
                    mm > 0.12 -> 4
                    mm > -0.3 -> 3
                    mm > -0.7 -> 2
                    else -> 1
                }
                val lateral = ri(s * p.r * lado)
                val eje = ri(p.u * largo)
                var color = R[tono]
                if (!borde) {
                    if (o.costillas && ((lateral % 3) + 3) % 3 == 1) {
                        color = if (eje % 4 == 1 && o.espinas != null) o.espinas else R[max(1, tono - 1)]
                    }
                    if (o.anillos && eje % 3 == 0) color = R[max(1, tono - 1)]
                }
                pon(P.l, x, y, color)
            }
        }
    }

    private data class OpDisco(val fijo: Boolean = false, val tope: Int? = null, val borde: Boolean = true, val capa: Int = 0)

    /** Esfera sombreada (frutos, botones, copa de arbol). */
    private fun disco(P: Pincel, cx: Double, cy: Double, r: Double, R: Rampa, o: OpDisco = OpDisco()) {
        val c = if (o.fijo) doubleArrayOf(cx, cy) else mec(P, cx, cy)
        val x0 = c[0]
        val y0 = c[1]
        fun dentro(x: Int, y: Int) = pow(x - x0, 2.0) + pow(y - y0, 2.0) <= r * r
        for (y in floor(y0 - r).toInt()..ceil(y0 + r).toInt()) {
            for (x in floor(x0 - r).toInt()..ceil(x0 + r).toInt()) {
                if (!dentro(x, y) || (o.tope != null && y > o.tope)) continue
                val luz = -((x - x0) * 0.6 + (y - y0) * 0.75) / r
                val borde = !dentro(x - 1, y) || !dentro(x + 1, y) || !dentro(x, y - 1) || !dentro(x, y + 1)
                var tono = if (luz > 0.5) 5 else if (luz > 0.15) 4 else if (luz > -0.3) 3 else if (luz > -0.62) 2 else 1
                if (borde && o.borde) tono = if (luz > 0) min(tono, 2) else 0
                pon(P.l, x, y, R[max(0, tono - o.capa)])
            }
        }
    }

    private fun flor(P: Pincel, x: Double, y: Double) {
        val c = mec(P, x, y)
        val cx = c[0]
        val cy = c[1]
        val R = P.R.flor
        for (i in 0 until 5) {
            val a = ((-90 + i * 72) * Math.PI) / 180
            val px = cx + cos(a) * 2.1
            val py = cy + sin(a) * 2.1
            for (yy in floor(py - 1.6).toInt()..ceil(py + 1.6).toInt()) {
                for (xx in floor(px - 1.6).toInt()..ceil(px + 1.6).toInt()) {
                    if (pow(xx - px, 2.0) + pow(yy - py, 2.0) > 2.3) continue
                    val luz = -((xx - cx) * 0.6 + (yy - cy) * 0.75)
                    pon(P.l, xx, yy, R[if (luz > 1.4) 5 else if (luz > -0.4) 4 else if (luz > -1.8) 3 else 2])
                }
            }
        }
        val ox = ri(cx)
        val oy = ri(cy)
        pon(P.l, ox, oy, P.R.centro[4]); pon(P.l, ox - 1, oy, P.R.centro[5])
        pon(P.l, ox, oy + 1, P.R.centro[2]); pon(P.l, ox - 1, oy + 1, P.R.centro[3])
    }

    private fun boton(P: Pincel, x: Double, y: Double) {
        disco(P, x, y, 1.5, P.R.flor)
        val c = mec(P, x, y)
        pon(P.l, ri(c[0]), ri(c[1] + 2), P.R.hoja[2])
        pon(P.l, ri(c[0] - 1), ri(c[1] + 1), P.R.hoja[1])
    }

    private fun fruto(P: Pincel, x: Double, y: Double, maduro: Boolean) {
        disco(P, x, y, if (maduro) 2.7 else 2.3, if (maduro) P.R.fruto else P.R.verde)
        val c = mec(P, x, y)
        pon(P.l, ri(c[0]), ri(c[1] - (if (maduro) 3 else 2)), P.R.hoja[1])
    }

    // ---------------------------------------------------------------------------------------------- maceta

    private data class EstiloMaceta(val color: String, val banda: Boolean = false, val acento: String? = null)

    private fun tonoMaceta(u: Double) =
        if (u < 0.08) 2 else if (u < 0.2) 4 else if (u < 0.3) 5 else if (u < 0.44) 4 else if (u < 0.64) 3 else if (u < 0.84) 2 else 1

    private fun maceta(l: Lienzo, estilo: EstiloMaceta) {
        val R = rampa(estilo.color)
        val A = rampa(estilo.acento ?: "#efe3c8")
        val T = rampa("#5b3a2a")
        // Tono segun la posicion horizontal, con tramado en los cambios de banda
        fun tono(x: Int, y: Int, x0: Int, x1: Int, extra: Int): Int {
            val u = (x - x0).toDouble() / (x1 - x0)
            val sig = tonoMaceta(min(1.0, u + 0.6 / (x1 - x0)))
            val base = if ((x + y) % 2 == 0) sig else tonoMaceta(u)
            return max(1, min(5, base + extra))
        }
        fun fila(y: Int, x0: Int, x1: Int, extra: Int, rampaFila: Rampa = R) {
            for (x in x0..x1) {
                val borde = if (x == x0) 1 else if (x == x1) 0 else null
                pon(l, x, y, rampaFila[borde ?: tono(x, y, x0, x1, extra)])
            }
        }
        // Borde trasero y tierra
        for (x in 21..42) pon(l, x, 45, R[1])
        for ((y, x0, x1) in listOf(Triple(46, 19, 44), Triple(47, 18, 45))) {
            for (x in x0..x1) {
                val dentro = x >= x0 + 2 && x <= x1 - 2
                val mota = (x * 7 + y * 13) % 5 == 0
                pon(l, x, y, if (dentro) T[if (mota) 3 else if (y == 46) 1 else 2] else R[if (x < CX) 4 else 2])
            }
        }
        // Borde delantero, sombra bajo el borde y cuerpo
        fila(48, 18, 45, 1)
        fila(49, 18, 45, 1)
        fila(50, 18, 45, 0)
        fila(51, 20, 43, -2)
        for (y in 52..61) {
            val dentro = floor((y - 52) / 3.4).toInt()
            val banda = estilo.banda && (y == 55 || y == 56)
            fila(y, 20 + dentro, 43 - dentro, if (y >= 60) -1 else 0, if (banda) A else R)
        }
        for (x in 23..40) pon(l, x, 61, R[if (x > 36) 0 else 1])
    }

    private fun sombra(l: Lienzo) {
        for ((fila, alfa) in listOf(intArrayOf(62, 19, 44) to 70, intArrayOf(63, 23, 40) to 38)) {
            val (y, x0, x1) = Triple(fila[0], fila[1], fila[2])
            for (x in x0..x1) if (!hay(l, x, y)) pon(l, x, y, intArrayOf(30, 22, 34), 0, alfa)
        }
    }

    // ---------------------------------------------------------------------------------------------- plantas

    private val S = SUELO.toDouble()
    private val C = CX.toDouble()

    private fun semilla(P: Pincel) {
        disco(P, C - 1.5, S - 1.4, 2.4, P.R.semilla, OpDisco(fijo = true))
        pon(P.l, CX - 1, SUELO - 4, P.R.semilla[1])
        curva(P, C, S - 3, C + 1, S - 5, C + 1.5, S - 7, OpCurva(rampa = P.R.brote))
        hoja(P, C + 1.5, S - 7, 42.0, 3.4, 1.6, OpHoja(rampa = P.R.brote))
    }

    /** Rama lateral del arbusto: hojas alternas y un penacho en la punta. */
    private fun rama(P: Pincel, x0: Double, y0: Double, ang: Double, len: Double, largo: Double, ancho: Double, puntos: MutableList<DoubleArray>) {
        val rad = (ang * Math.PI) / 180
        val x1 = x0 + sin(rad) * len
        val y1 = y0 - cos(rad) * len
        val lado = sign(ang)
        fun ex(t: Double) = x0 + (x1 - x0) * t
        fun ey(t: Double) = y0 + (y1 - y0) * t
        hoja(P, ex(0.6), ey(0.6), ang + lado * 34, largo, ancho, OpHoja(capa = 1))
        hoja(P, ex(0.9), ey(0.9), ang - lado * 40, largo, ancho, OpHoja(capa = 1))
        curva(P, x0, y0, (x0 + x1) / 2, (y0 + y1) / 2 - len * 0.1, x1, y1)
        hoja(P, ex(0.45), ey(0.45), ang + lado * 60, largo * 0.9, ancho)
        hoja(P, ex(0.7), ey(0.7), ang - lado * 52, largo * 0.85, ancho)
        hoja(P, x1, y1, ang + lado * 30, largo, ancho)
        hoja(P, x1, y1, ang - lado * 26, largo * 0.9, ancho)
        hoja(P, x1, y1, ang, largo * 0.7, ancho * 0.8, OpHoja(rampa = P.R.brote))
        puntos.add(doubleArrayOf(x1 + lado * 2, y1 + 4))
        puntos.add(doubleArrayOf((x0 + x1) / 2 + lado, (y0 + y1) / 2 + 4))
    }

    private fun arbusto(P: Pincel, e: Int): List<DoubleArray> {
        val alto = doubleArrayOf(0.0, 7.0, 14.0, 20.0, 24.0, 26.0)[e]
        val largo = doubleArrayOf(0.0, 7.0, 9.0, 9.5, 10.0, 10.5)[e]
        val ancho = doubleArrayOf(0.0, 2.6, 3.2, 3.5, 3.7, 3.9)[e]
        val eje = bez(C, S, C - 2, S - alto * 0.5, C + 0.5, S - alto)
        val tope = eje.en(1.0)
        val tx = tope[0]
        val ty = tope[1]
        val puntos = ArrayList<DoubleArray>()
        val ramas = when {
            e <= 2 -> emptyList()
            e == 3 -> listOf(doubleArrayOf(0.3, -52.0, 12.0), doubleArrayOf(0.44, 50.0, 12.0))
            else -> listOf(doubleArrayOf(0.22, -58.0, 15.0), doubleArrayOf(0.32, 56.0, 16.0), doubleArrayOf(0.54, -38.0, 12.0), doubleArrayOf(0.64, 40.0, 11.0))
        }
        if (e >= 2) {
            for (f in doubleArrayOf(0.55, 0.85)) {
                val p = eje.en(f)
                hoja(P, p[0], p[1], -(34 + P.rng() * 16), largo, ancho, OpHoja(capa = 1))
                hoja(P, p[0], p[1], 36 + P.rng() * 16, largo, ancho, OpHoja(capa = 1))
            }
        }
        curva(P, C, S, C - 2, S - alto * 0.5, C + 0.5, S - alto, OpCurva(grosor = if (e >= 3) 2 else 1))
        for (i in ramas.indices.reversed()) {
            val (f, ang, len) = Triple(ramas[i][0], ramas[i][1], ramas[i][2])
            val p = eje.en(f)
            rama(P, p[0], p[1], ang, len + (if (e == 5) 1 else 0), largo, ancho, puntos)
        }
        if (e == 2) {
            for ((f, ang) in listOf(0.45 to 78.0, 0.75 to 62.0)) {
                val p = eje.en(f)
                hoja(P, p[0], p[1], -ang, largo, ancho)
                hoja(P, p[0] + 1, p[1] - 1, ang, largo, ancho)
            }
        }
        if (e >= 2) {
            hoja(P, tx, ty + 2, -56.0, largo * 0.95, ancho)
            hoja(P, tx, ty + 2, 54.0, largo * 0.95, ancho)
        }
        hoja(P, tx, ty, if (e == 1) -62.0 else -22.0, largo * 0.8, ancho * 0.85, if (e == 1) OpHoja() else OpHoja(rampa = P.R.brote))
        hoja(P, tx, ty, if (e == 1) 60.0 else 20.0, largo * 0.8, ancho * 0.85, if (e == 1) OpHoja() else OpHoja(rampa = P.R.brote))
        puntos.add(doubleArrayOf(tx + 3, ty + 5))
        return puntos.take(7)
    }

    /** dx, dy, angulo, largo, ancho, capa, cortes, agujeros (1 = si). */
    private val MONSTERA: List<List<DoubleArray>> = run {
        fun h(vararg v: Double) = if (v.size == 7) v + 0.0 else v
        val m4 = listOf(
            h(0.0, -31.0, 4.0, 14.0, 7.0, 1.0, 3.0), h(-11.0, -22.0, -78.0, 12.0, 6.0, 1.0, 2.0), h(11.0, -23.0, 76.0, 12.0, 6.0, 1.0, 2.0),
            h(-6.0, -13.0, -114.0, 15.0, 7.6, 0.0, 3.0, 1.0), h(6.0, -15.0, 110.0, 15.5, 7.8, 0.0, 3.0, 1.0),
            h(-4.0, -26.0, -50.0, 15.0, 7.5, 0.0, 3.0, 1.0), h(5.0, -28.0, 44.0, 14.5, 7.3, 0.0, 3.0, 1.0), h(-1.0, -9.0, -152.0, 8.0, 4.4, 0.0, 0.0)
        )
        listOf(
            emptyList(),
            listOf(h(-3.0, -7.0, -50.0, 7.5, 3.8, 0.0, 0.0), h(3.0, -10.0, 40.0, 8.0, 4.0, 0.0, 0.0)),
            listOf(h(0.0, -22.0, 6.0, 10.0, 5.0, 1.0, 0.0), h(-5.0, -12.0, -82.0, 11.0, 5.4, 0.0, 0.0), h(5.0, -15.0, 70.0, 11.5, 5.6, 0.0, 0.0)),
            listOf(
                h(0.0, -29.0, 4.0, 13.0, 6.6, 1.0, 2.0), h(-6.0, -13.0, -112.0, 14.0, 7.0, 0.0, 2.0), h(6.0, -15.0, 108.0, 14.5, 7.2, 0.0, 2.0),
                h(-4.0, -25.0, -52.0, 14.0, 7.0, 0.0, 3.0), h(5.0, -27.0, 46.0, 13.5, 6.8, 0.0, 3.0)
            ),
            m4,
            m4 + listOf(h(2.0, -11.0, 146.0, 8.5, 4.6, 0.0, 0.0)),
        )
    }

    private fun monstera(P: Pincel, e: Int): List<DoubleArray> {
        val hojas = MONSTERA[e]
        fun peciolo(h: DoubleArray) =
            curva(P, C + h[0] * 0.15, S, C + h[0] * 0.3, S + h[1] * 0.6, C + h[0], S + h[1], OpCurva(capa = h[5].toInt()))
        fun pintar(h: DoubleArray) = hoja(
            P, C + h[0], S + h[1], h[2], h[3], h[4],
            OpHoja(perfil = "corazon", capa = h[5].toInt(), cortes = h[6].toInt(), agujeros = h[7] != 0.0, curva = 0.08, nervio = h[4] >= 5)
        )
        hojas.filter { it[5] == 1.0 }.forEach { peciolo(it); pintar(it) }
        hojas.filter { it[5] == 0.0 }.forEach { peciolo(it) }
        if (e == 5) {
            // Hoja nueva aun enrollada
            curva(P, C + 1, S, C + 3, S - 12, C + 2, S - 22)
            hoja(P, C + 2, S - 22, 10.0, 11.0, 1.8, OpHoja(perfil = "lanza", rampa = P.R.brote, nervio = false))
        }
        hojas.filter { it[5] == 0.0 }.forEach { pintar(it) }
        return emptyList()
    }

    private fun roseta(P: Pincel, x: Double, y: Double, s: Double) {
        val o = OpHoja(perfil = "gorda", curva = 0.03, punta = if (P.marchita) null else P.R.punta, marcado = true, nervio = false)
        for (a in doubleArrayOf(-24.0, 24.0)) hoja(P, x, y - 3 * s, a, 15.5 * s, 4.2 * s, o.copy(capa = 1))
        hoja(P, x, y - 3 * s, 0.0, 16.5 * s, 4.4 * s, o.copy(capa = 1))
        for (lado in intArrayOf(-1, 1)) hoja(P, x + lado * s, y - 1.5 * s, lado * 52.0, 15 * s, 4.8 * s, o)
        for (lado in intArrayOf(-1, 1)) hoja(P, x + lado * 2 * s, y, lado * 82.0, 13.5 * s, 4.8 * s, o)
        for (lado in intArrayOf(-1, 1)) hoja(P, x + lado * 1.5, y, lado * 30.0, 10.5 * s, 4.6 * s, o)
        hoja(P, x, y, 0.0, 7 * s, 4 * s, o)
    }

    private fun suculenta(P: Pincel, e: Int, ciclo: String): List<DoubleArray> {
        val florece = ciclo != "follaje" && e >= 4
        val s = if (florece) 1.02 else doubleArrayOf(0.0, 0.42, 0.7, 1.0, 1.08, 1.12)[e]
        if (florece) {
            curva(P, C, S - 8, C + 3, S - 22, C + 7, S - 30, OpCurva(rampa = P.R.punta))
            curva(P, C + 3.5, S - 22, C + 8, S - 24, C + 10, S - 26, OpCurva(rampa = P.R.punta))
            curva(P, C + 2.5, S - 18, C - 1, S - 22, C - 3, S - 24, OpCurva(rampa = P.R.punta))
        } else if (e >= 4) {
            roseta(P, 23.0, S, 0.36)
            if (e >= 5) roseta(P, 41.5, S, 0.38)
        }
        roseta(P, C, S, s)
        return if (florece) listOf(doubleArrayOf(C + 7, S - 32), doubleArrayOf(C + 11, S - 27), doubleArrayOf(C - 4, S - 25)) else emptyList()
    }

    private fun cactus(P: Pincel, e: Int, ciclo: String): List<DoubleArray> {
        val h = doubleArrayOf(0.0, 5.0, 12.0, 20.0, 23.0, 25.0)[e]
        val r = doubleArrayOf(0.0, 3.4, 4.6, 5.8, 6.2, 6.4)[e]
        val o = OpCilindro(costillas = true, espinas = if (P.marchita) null else ESPINA, tope = SUELO)
        val puntos = arrayListOf(doubleArrayOf(C, S - h - r - 1))
        if (e >= 3) {
            val y = S - h * 0.42
            val alto = if (e >= 4) 9.0 else 6.0
            cilindro(P, C - r + 1, y, C - r - 4.5, y, 2.4, 2.4, o)
            cilindro(P, C - r - 4.5, y, C - r - 4.5, y - alto, 2.6, 2.4, o)
            puntos.add(doubleArrayOf(C - r - 4.5, y - alto - 4))
        }
        if (e >= 4) {
            val y = S - h * 0.62
            val alto = if (e >= 5) 8.0 else 6.0
            cilindro(P, C + r - 1, y, C + r + 4, y, 2.2, 2.2, o)
            cilindro(P, C + r + 4, y, C + r + 4, y - alto, 2.4, 2.2, o)
            puntos.add(doubleArrayOf(C + r + 4, y - alto - 4))
        }
        cilindro(P, C, S, C, S - h, r, r * 0.94, o)
        if (ciclo == "follaje" && e >= 5) cilindro(P, C + 8, S, C + 8, S - 3, 2.6, 2.6, o)
        return puntos
    }

    private class Fronda(val a: Double, val largo: Double, val capa: Int)

    private fun helecho(P: Pincel, e: Int): List<DoubleArray> {
        val n = intArrayOf(0, 3, 5, 7, 9, 11)[e]
        val len = doubleArrayOf(0.0, 9.0, 15.0, 21.0, 24.0, 26.0)[e]
        val ancho = doubleArrayOf(0.0, 2.0, 2.6, 3.3, 3.6, 3.8)[e]
        val frondas = ArrayList<Fronda>()
        for (i in 0 until n) {
            val a = -88 + (176 * (i + 0.5)) / n + (P.rng() - 0.5) * 10
            val largo = len * (0.82 + 0.3 * cos((a * Math.PI) / 180)) + P.rng() * 2
            frondas.add(Fronda(a, largo, i % 2))
        }
        for (capa in intArrayOf(1, 0)) {
            for (f in frondas.filter { it.capa == capa }) {
                hoja(P, C + f.a / 30, S, f.a, f.largo, ancho, OpHoja(perfil = "lanza", capa = capa, dientes = 2, curva = 0.3, nervio = true, nervioTono = 2))
            }
        }
        if (e >= 5 && !P.marchita) {
            // Fronda nueva enrollada
            curva(P, C + 1, S, C + 3, S - 5, C + 2, S - 11, OpCurva(rampa = P.R.brote))
            val p = mec(P, C + 2, S - 11)
            for ((dx, dy) in listOf(1 to -1, 2 to -2, 1 to -3, 0 to -2)) pon(P.l, ri(p[0] + dx), ri(p[1] + dy), P.R.brote[4])
        }
        return emptyList()
    }

    private fun palmera(P: Pincel, e: Int): List<DoubleArray> {
        val fr = OpHoja(perfil = "lanza", dientes = 2, curva = 0.34, nervio = true, nervioTono = 2)
        if (e <= 2) {
            val hojas = if (e == 1) listOf(-16.0 to 11.0, 18.0 to 9.0) else listOf(-46.0 to 14.0, -15.0 to 17.0, 17.0 to 16.0, 48.0 to 13.0)
            for ((a, len) in hojas) hoja(P, C, S, a, len, if (e == 1) 2.4 else 3.0, if (e == 1) OpHoja(perfil = "lanza", curva = 0.2) else fr)
            return emptyList()
        }
        val alto = doubleArrayOf(0.0, 0.0, 0.0, 10.0, 14.0, 17.0)[e]
        val n = intArrayOf(0, 0, 0, 6, 7, 9)[e]
        val len = doubleArrayOf(0.0, 0.0, 0.0, 18.0, 20.0, 21.0)[e]
        val cy = S - alto - 1
        val frondas = ArrayList<Fronda>()
        for (i in 0 until n) {
            val a = -116 + (232 * (i + 0.5)) / n + (P.rng() - 0.5) * 8
            val largo = len + P.rng() * 2
            frondas.add(Fronda(a, largo, i % 2))
        }
        for (f in frondas.filter { it.capa == 1 }) hoja(P, C + 1, cy, f.a, f.largo, 4.0, fr.copy(capa = 1))
        cilindro(P, C, S, C + 1, S - alto, 2.4, 1.9, OpCilindro(rampa = P.R.tronco, anillos = true, tope = SUELO))
        for (f in frondas.filter { it.capa == 0 }) hoja(P, C + 1, cy, f.a, f.largo, 4.0, fr.copy(capa = 0))
        disco(P, C + 1, cy, 2.0, P.R.tronco)
        return emptyList()
    }

    private fun copa(P: Pincel, cx: Double, cy: Double, r: Double, capa: Int) {
        val n = ri(r * (if (capa != 0) 1.3 else 1.7))
        if (capa == 0) disco(P, cx, cy, r * 0.72, P.R.hoja, OpDisco(borde = false, capa = 1))
        for (i in 0 until n) {
            val a = (i * 360.0) / n + P.rng() * 30
            val rad = (a * Math.PI) / 180
            val d = r * (if (capa != 0) 0.3 else 0.15)
            val ang = if (a > 180) a - 360 else a
            hoja(P, cx + sin(rad) * d, cy - cos(rad) * d, ang, r * 0.98, 2.7, OpHoja(capa = capa, nervio = false))
        }
    }

    private fun arbol(P: Pincel, e: Int): List<DoubleArray> {
        val alto = doubleArrayOf(0.0, 7.0, 13.0, 17.0, 19.0, 20.0)[e]
        val cima = S - alto
        if (e == 1) {
            curva(P, C, S, C - 1, S - 4, C + 1, cima, OpCurva(rampa = P.R.tronco))
            hoja(P, C + 1, cima, -44.0, 5.5, 2.5)
            hoja(P, C + 1, cima, 40.0, 6.0, 2.6)
            return emptyList()
        }
        if (e == 2) {
            copa(P, C + 1, cima - 2, 5.5, 1)
            curva(P, C, S, C - 1, S - 6, C + 1, cima, OpCurva(rampa = P.R.tronco, grosor = 2))
            copa(P, C + 1, cima - 2, 5.5, 0)
            return emptyList()
        }
        val mas = if (e >= 4) 1 else 0
        val copas = listOf(
            doubleArrayOf(C - 8, cima - 6, 6.5 + mas), doubleArrayOf(C + 9, cima - 7, 6.5 + mas), doubleArrayOf(C + 1, cima - 12, 7.5 + mas)
        )
        for (c in copas) copa(P, c[0], c[1], c[2], 1)
        curva(P, C, cima + 4, C - 5, cima + 1, C - 8, cima - 5, OpCurva(rampa = P.R.tronco, grosor = 2))
        curva(P, C + 1, cima + 5, C + 6, cima + 1, C + 9, cima - 6, OpCurva(rampa = P.R.tronco, grosor = 2))
        cilindro(P, C, S, C + 1, cima - 2, 2.3, 1.5, OpCilindro(rampa = P.R.tronco, tope = SUELO))
        for (c in copas) copa(P, c[0], c[1], c[2], 0)
        if (e >= 4) copa(P, C + 1, cima - 4, 5.5, 0)
        return listOf(
            doubleArrayOf(C - 11, cima - 4), doubleArrayOf(C + 12, cima - 5), doubleArrayOf(C - 2, cima - 15),
            doubleArrayOf(C + 5, cima - 9), doubleArrayOf(C - 5, cima - 8), doubleArrayOf(C + 9, cima - 11)
        )
    }

    private class Nudo(val x: Double, val y: Double, val lado: Int, val len: Double)

    private fun trepadora(P: Pincel, e: Int): List<DoubleArray> {
        val cor = OpHoja(perfil = "corazon", curva = 0.06)
        if (e == 1) {
            curva(P, C, S, C - 1, S - 3, C + 1, S - 6)
            hoja(P, C, S - 4, 62.0, 5.5, 3.0, cor)
            hoja(P, C + 1, S - 6, -52.0, 6.0, 3.2, cor)
            return emptyList()
        }
        val alto = doubleArrayOf(0.0, 0.0, 15.0, 26.0, 32.0, 36.0)[e]
        val n = intArrayOf(0, 0, 4, 7, 9, 11)[e]
        cilindro(P, C, S, C, S - alto, 1.7, 1.6, OpCilindro(rampa = P.R.tutor, anillos = true, tope = SUELO))
        val nudos = ArrayList<Nudo>()
        for (i in 0 until n) {
            val f = (i + 0.5) / n
            val lado = if (i % 2 != 0) 1 else -1
            nudos.add(Nudo(C + lado * 1.5, S - 2 - f * (alto - 1), lado, 7.8 - 2.2 * f + P.rng()))
        }
        var px = C
        var py = S
        for (nudo in nudos) {
            curva(P, px, py, (px + nudo.x) / 2 + nudo.lado * 2, (py + nudo.y) / 2, nudo.x, nudo.y)
            px = nudo.x
            py = nudo.y
        }
        // Ramas que cuelgan por fuera de la maceta
        fun cuelga(lado: Int, caida: Double) {
            val finX = C + lado * 15
            val finY = S + caida
            curva(P, C + lado * 4, S, C + lado * 14, S - 6, finX, finY)
            val camino = bez(C + lado * 4, S, C + lado * 14, S - 6, finX, finY)
            for (t in doubleArrayOf(0.5, 0.78, 1.0)) {
                val p = camino.en(t)
                hoja(P, p[0], p[1], lado * (150 + P.rng() * 20), 5.6, 3.0, cor)
            }
        }
        if (e >= 3) cuelga(-1, if (e >= 4) 9.0 else 5.0)
        if (e >= 4) cuelga(1, if (e >= 5) 10.0 else 6.0)
        for (i in nudos.indices.reversed()) {
            val nudo = nudos[i]
            hoja(P, nudo.x, nudo.y, nudo.lado * (74 + P.rng() * 30), nudo.len, nudo.len * 0.5, cor)
        }
        return emptyList()
    }

    /** amp = balanceo del conjunto (px en la punta); aleteo = giro propio de cada hoja (grados). */
    private class Forma(val amp: Double, val aleteo: Double, val maceta: EstiloMaceta, val dibujo: (Pincel, Int, String) -> List<DoubleArray>)

    private val FORMAS: Map<String, Forma> = mapOf(
        "arbusto" to Forma(1.5, 5.0, EstiloMaceta("#c7683f")) { p, e, _ -> arbusto(p, e) },
        "arbol" to Forma(0.9, 6.0, EstiloMaceta("#4c6c9c", banda = true)) { p, e, _ -> arbol(p, e) },
        "helecho" to Forma(1.2, 7.0, EstiloMaceta("#a67d58")) { p, e, _ -> helecho(p, e) },
        "suculenta" to Forma(0.25, 1.2, EstiloMaceta("#e4d6b8", banda = true, acento = "#c7683f")) { p, e, c -> suculenta(p, e, c) },
        "roseta" to Forma(0.25, 1.2, EstiloMaceta("#8fa3ad")) { p, e, c -> suculenta(p, e, c) },
        "cactus" to Forma(0.0, 0.0, EstiloMaceta("#c7683f", banda = true)) { p, e, c -> cactus(p, e, c) },
        "monstera" to Forma(1.1, 3.5, EstiloMaceta("#e9e5dc")) { p, e, _ -> monstera(p, e) },
        "trepadora" to Forma(0.6, 5.0, EstiloMaceta("#d7a23f")) { p, e, _ -> trepadora(p, e) },
        "palmera" to Forma(1.5, 8.0, EstiloMaceta("#5d6672")) { p, e, _ -> palmera(p, e) },
    )

    // ---------------------------------------------------------------------------------------------- especies
    // Plantas del Peru y de casa con dibujo propio (mismo codigo que la seccion "Especies" de plantaPixelSprites.js).
    // El servidor agrega `especie` a la apariencia cuando reconoce el nombre cientifico.

    private val SECADO = mapOf(MARCHITA to ("#b0803a" to 0.62), MUERTA to ("#6e6258" to 0.92))

    /** Rampa de un color propio de la especie que tambien se seca cuando la planta se marchita o muere. */
    private fun tinte(P: Pincel, color: String): Rampa {
        val s = SECADO[P.estado]
        return rampa(if (s != null) mezclar(color, s.first, s.second) else color)
    }

    /** La misma rampa corrida [n] tonos hacia la luz. */
    private fun sube(R: Rampa, n: Int) = Rampa(Array(6) { R[min(5, it + n)] })

    /** Pixel suelto que se mece con la planta. */
    private fun pm(P: Pincel, x: Double, y: Double, c: IntArray) {
        val m = mec(P, x, y)
        pon(P.l, ri(m[0]), ri(m[1]), c)
    }

    /** Rama que se va curvando: sale mirando a [a0] grados y termina mirando a [a1]. Devuelve los nudos (x, y, angulo). */
    private fun ramaArco(P: Pincel, x0: Double, y0: Double, a0: Double, a1: Double, len: Double, pasos: Int, o: OpCurva = OpCurva()): List<DoubleArray> {
        val nudos = ArrayList<DoubleArray>()
        var x = x0
        var y = y0
        for (i in 1..pasos) {
            val a = a0 + ((a1 - a0) * (i - 0.5)) / pasos
            val rad = (a * Math.PI) / 180
            val nx = x + sin(rad) * (len / pasos)
            val ny = y - cos(rad) * (len / pasos)
            curva(P, x, y, (x + nx) / 2, (y + ny) / 2, nx, ny, o)
            nudos.add(doubleArrayOf(nx, ny, a))
            x = nx
            y = ny
        }
        return nudos
    }

    /** Fronda pinnada: raquis curvo con foliolos a ambos lados que se achican hacia la punta. Devuelve (x, y, a, t). */
    private fun fronda(
        P: Pincel, x0: Double, y0: Double, a0: Double, a1: Double, len: Double,
        pinna: Double = 3.4, ancho: Double = 1.4, angulo: Double = 68.0, capa: Int = 0, raquis: Rampa? = null,
        rampa: Rampa? = null, pasosPedidos: Int? = null
    ): List<DoubleArray> {
        val R = rampa ?: P.R.hoja
        val pasos = pasosPedidos ?: max(3, ri(len / 2))
        val pts = ArrayList<DoubleArray>()
        var x = x0
        var y = y0
        for (i in 1..pasos) {
            val t = i.toDouble() / pasos
            val a = a0 + (a1 - a0) * pow(t, 1.3)
            val rad = (a * Math.PI) / 180
            x += sin(rad) * (len / pasos)
            y -= cos(rad) * (len / pasos)
            pts.add(doubleArrayOf(x, y, a, t))
        }
        var px = x0
        var py = y0
        for (p in pts) {
            curva(P, px, py, (px + p[0]) / 2, (py + p[1]) / 2, p[0], p[1], OpCurva(rampa = raquis, capa = capa))
            px = p[0]
            py = p[1]
        }
        for (p in pts) {
            val t = p[3]
            val l = pinna * (1 - 0.55 * pow(t, 1.6)) * (if (t < 0.15) 0.75 else 1.0)
            for (lado in intArrayOf(-1, 1)) hoja(P, p[0], p[1], p[2] + lado * angulo, l, ancho, OpHoja(rampa = R, capa = capa, nervio = false, curva = 0.2))
        }
        hoja(P, x, y, a1, pinna * 0.7, ancho, OpHoja(rampa = R, capa = capa, nervio = false))
        return pts
    }

    /** Masa de follaje (elipse sombreada) detras de las hojas sueltas. */
    private fun elipse(P: Pincel, cx: Double, cy: Double, rx: Double, ry: Double, R: Rampa, capa: Int = 0) {
        val m = mec(P, cx, cy)
        val x0 = m[0]
        val y0 = m[1]
        fun dentro(x: Int, y: Int) = pow((x - x0) / rx, 2.0) + pow((y - y0) / ry, 2.0) <= 1
        for (y in floor(y0 - ry).toInt()..ceil(y0 + ry).toInt()) {
            for (x in floor(x0 - rx).toInt()..ceil(x0 + rx).toInt()) {
                if (!dentro(x, y)) continue
                val luz = -(((x - x0) / rx) * 0.6 + ((y - y0) / ry) * 0.75)
                val tono = if (luz > 0.45) 4 else if (luz > 0.05) 3 else if (luz > -0.45) 2 else 1
                pon(P.l, x, y, R[max(1, tono - capa)])
            }
        }
    }

    /** Panoja de granos o florcitas: conica, hacia arriba (hacia = -1) o colgando (1). */
    private fun panoja(P: Pincel, x: Double, y: Double, alto: Int, ancho: Double, R: Rampa, hacia: Int = -1, ralo: Boolean = false) {
        for (j in 0..alto) {
            val t = j.toDouble() / alto
            val w = ancho * pow(1 - t, 0.7) * min(1.0, t * 3 + 0.35)
            val m = mec(P, x, y + hacia * j)
            val fy = ri(m[1])
            for (dx in -ceil(w).toInt()..ceil(w).toInt()) {
                if (abs(dx) > w + 0.35) continue
                val fx = ri(m[0]) + dx
                val h = (((fx * 31 + fy * 17 + j * 7) % 11) + 11) % 11
                if ((ralo && h % 3 != 0) || (abs(dx) >= w - 0.6 && h % 4 == 0)) continue
                var tono = 3 + (if (dx < -w * 0.3) 1 else 0) - (if (dx > w * 0.35) 1 else 0) + (if (h == 0) 1 else 0) - (if (h == 5) 1 else 0)
                if (t > 0.85) tono += 1
                pon(P.l, fx, fy, R[max(1, min(5, tono))])
            }
        }
    }

    private fun d(vararg v: Number) = DoubleArray(v.size) { v[it].toDouble() }

    // --- Cantuta: ramas arqueadas con trompetas colgantes
    private fun trompeta(P: Pincel, x: Double, y: Double, abierta: Boolean, desfase: Double) {
        val m = mec(P, x, y)
        val X = ri(m[0])
        val Y = ri(m[1])
        val giro = ri(sin(fase(P) + desfase) * 0.9)
        val R = if (abierta) P.R.flor else P.R.punta
        pon(P.l, X, Y, P.R.hoja[2])
        pon(P.l, X + 1, Y, P.R.hoja[1])
        val largo = if (abierta) 6 else 4
        for (i in 1..largo) {
            val xx = X + (if (i > 3) giro else 0)
            pon(P.l, xx, Y + i, R[if (i < 3) 4 else 3])
            if (i >= 2) pon(P.l, xx + 1, Y + i, R[if (i < 3) 3 else 2])
        }
        if (abierta) {
            val xx = X + giro
            val yy = Y + largo + 1
            pon(P.l, xx - 1, yy, R[3]); pon(P.l, xx, yy, R[5]); pon(P.l, xx + 1, yy, R[3]); pon(P.l, xx + 2, yy, R[2])
            pon(P.l, xx - 1, yy + 1, R[2]); pon(P.l, xx, yy + 1, R[1]); pon(P.l, xx + 1, yy + 1, R[1]); pon(P.l, xx + 2, yy + 1, R[1])
            pon(P.l, xx, yy + 2, P.R.centro[4])
        }
    }

    private val TALLOS_CANTUTA = listOf(
        emptyList(),
        listOf(d(0, -6, -16, 10)),
        listOf(d(0, -4, -22, 16), d(1, 12, 44, 12)),
        listOf(d(-1, -8, -46, 22), d(1, 6, 44, 22), d(0, -2, -8, 26)),
        listOf(d(-1, -8, -50, 24), d(1, 6, 48, 24), d(0, -2, -10, 29), d(-2, -22, -76, 17), d(2, 20, 74, 17)),
    )

    private fun cantuta(P: Pincel, e: Int) {
        val Rt = tinte(P, "#7b5b3b")
        val tallos = TALLOS_CANTUTA[min(e, 4)]
        val flores = ArrayList<DoubleArray>()
        for (i in tallos.indices.reversed()) {
            val (dx, a0, a1, len) = tallos[i].let { listOf(it[0], it[1], it[2], it[3]) }
            val pasos = max(3, ri(len / 4))
            val nudos = ramaArco(P, C + dx, S, a0, a1, len + (if (e == 5) 2 else 0), pasos, OpCurva(rampa = Rt, grosor = if (len > 18) 2 else 1))
            nudos.forEachIndexed { j, n ->
                val lado = if (j % 2 != 0) 1 else -1
                val largo = 3.2 + min(e, 3) * 0.5
                hoja(P, n[0], n[1], n[2] + lado * 62, largo, 1.6, OpHoja(nervio = false, capa = j % 2))
                if (j >= pasos - 2) hoja(P, n[0], n[1], n[2] - lado * 48, largo * 0.9, 1.5, OpHoja(nervio = false))
                if (j >= pasos - 2 && j < pasos - 1) flores.add(d(n[0], n[1] + 1, j))
            }
            val u = nudos.last()
            hoja(P, u[0], u[1], u[2], 3.6, 1.6, OpHoja(rampa = P.R.brote, nervio = false))
            flores.add(d(u[0], u[1] + 1, 9))
        }
        if (e >= 4 && !P.marchita) {
            flores.take(if (e == 5) 9 else 5).forEachIndexed { i, f -> trompeta(P, f[0], f[1], e == 5, i * 1.7 + f[2]) }
        }
    }

    // --- Quina: hojas grandes de nervio rojo y paniculas rosadas
    private fun quina(P: Pincel, e: Int) {
        val Rt = tinte(P, "#8b4a33")
        val Rn = tinte(P, "#b8433a")
        val patron = { p: InfoHoja, tono: Int, borde: Boolean, _: Int, _: Int, _: Double ->
            if (!borde && p.d < 0.6 && p.t > 0.05 && p.t < 0.8) Rn[min(4, tono)] else null
        }
        fun hq(x: Double, y: Double, a: Double, len: Double, ancho: Double, capa: Int = 0) =
            hoja(P, x, y, a, len, ancho, OpHoja(capa = capa, curva = 0.1, nervio = false, patron = patron))
        if (e == 1) {
            curva(P, C, S, C, S - 4, C + 0.5, S - 8, OpCurva(rampa = Rt))
            hq(C + 0.5, S - 8, -58.0, 7.0, 3.2)
            hq(C + 0.5, S - 8, 54.0, 7.5, 3.3)
            return
        }
        if (e == 2) {
            curva(P, C, S, C - 1, S - 8, C + 0.5, S - 16, OpCurva(rampa = Rt, grosor = 2))
            hq(C, S - 8, -72.0, 8.0, 3.4, 1)
            hq(C, S - 9, 70.0, 8.0, 3.4, 1)
            hq(C + 0.5, S - 16, -34.0, 8.0, 3.5)
            hq(C + 0.5, S - 16, 32.0, 8.5, 3.6)
            return
        }
        val alto = intArrayOf(0, 0, 0, 18, 21, 23)[e]
        val cima = S - alto
        val grupos = mutableListOf(d(C - 10, cima - 3), d(C + 11, cima - 4), d(C + 1, cima - 10))
        if (e >= 4) grupos.addAll(listOf(d(C - 5, cima - 12), d(C + 7, cima - 12)))
        for (g in grupos) for (a in intArrayOf(-140, -60, 60, 140)) hq(g[0], g[1], a + (P.rng() - 0.5) * 16, 7.0, 3.0, 1)
        curva(P, C, cima + 6, C - 5, cima + 2, C - 10, cima - 3, OpCurva(rampa = Rt, grosor = 2))
        curva(P, C + 1, cima + 4, C + 7, cima + 1, C + 11, cima - 4, OpCurva(rampa = Rt, grosor = 2))
        curva(P, C + 1, cima + 2, C, cima - 4, C + 1, cima - 10, OpCurva(rampa = Rt, grosor = 2))
        cilindro(P, C, S, C + 1, cima + 3, 2.4, 1.6, OpCilindro(rampa = Rt, tope = SUELO, anillos = true))
        for (g in grupos) for (a in intArrayOf(-100, -30, 30, 100, 180)) hq(g[0], g[1], a + (P.rng() - 0.5) * 14, 7.5, 3.3)
        if (e >= 4 && !P.marchita) {
            val R = if (e == 5) P.R.flor else P.R.punta
            for (g in grupos) panoja(P, g[0], g[1] - 6, if (e == 5) 6 else 3, if (e == 5) 3.0 else 1.6, R, ralo = e == 5)
        }
    }

    // --- Puya de Raimondi: roseta de hojas con espinas y la espiga de flores mas alta
    private fun puya(P: Pincel, e: Int) {
        val s = doubleArrayOf(0.0, 0.45, 0.65, 0.85, 0.95, 1.0)[e]
        val n = intArrayOf(0, 7, 11, 15, 17, 19)[e]
        val espinas = OpHoja(perfil = "lanza", dientes = 1, curva = 0.04, nervio = false, marcado = true)
        if (e >= 3) {
            val Rs = tinte(P, "#9b7b4f")
            for (lado in intArrayOf(-1, 1)) for (a in intArrayOf(108, 124)) hoja(P, C + lado * 2, S - 1, (lado * a).toDouble(), 13 * s, 1.8, espinas.copy(rampa = Rs, capa = 1))
        }
        if (e >= 4) {
            val alta = e == 5
            cilindro(
                P, C, S - 6, C, if (alta) S - 44 else S - 27, if (alta) 3.4 else 2.6, if (alta) 1.9 else 2.0,
                OpCilindro(rampa = tinte(P, "#8f9a58"), costillas = true, espinas = if (P.marchita) null else intArrayOf(239, 236, 206), tope = SUELO)
            )
            if (alta && !P.marchita) {
                val F = P.R.flor
                var y = SUELO - 42
                while (y < SUELO - 10) {
                    val r = 1.9 + (3.4 - 1.9) * ((y - (SUELO - 44)).toDouble() / 38)
                    pm(P, C - r - 0.5, y.toDouble(), F[if (y % 2 != 0) 4 else 5])
                    pm(P, C + r + 0.5, (y + 1).toDouble(), F[3])
                    y += 3
                }
            }
        }
        class H(val a: Double, val largo: Double, val capa: Int)
        val hojas = ArrayList<H>()
        for (i in 0 until n) {
            val a = -96 + (192 * (i + 0.5)) / n + (P.rng() - 0.5) * 6
            hojas.add(H(a, (17 - (4 * abs(a)) / 96) * s + P.rng() * 1.5, i % 2))
        }
        for (capa in intArrayOf(1, 0)) {
            for (f in hojas.filter { it.capa == capa }) hoja(P, C + f.a / 40, S - 2 * s, f.a, f.largo, 2.3 * s + 0.4, espinas.copy(capa = capa))
        }
    }

    // --- Orquidea wakanki: hojas erguidas y flores naranjas de tres colas
    private fun florWakanki(P: Pincel, x: Double, y: Double) {
        val m = mec(P, x, y)
        val X = ri(m[0])
        val Y = ri(m[1])
        val R = P.R.flor
        val M = tinte(P, "#7a2152")
        for (dx in -1..1) pon(P.l, X + dx, Y - 1, R[if (dx < 0) 5 else 4])
        for (dx in -2..2) pon(P.l, X + dx, Y, R[if (dx == -1) 5 else if (dx == 2) 2 else 4])
        for (dx in -2..2) pon(P.l, X + dx, Y + 1, R[if (dx < 0) 3 else 2])
        for (dx in -1..1) pon(P.l, X + dx, Y + 2, R[2])
        pon(P.l, X, Y, M[3]); pon(P.l, X + 1, Y + 1, M[2]); pon(P.l, X - 1, Y + 1, M[3]); pon(P.l, X, Y + 1, M[1])
        val colas = listOf(listOf(0 to -2, 0 to -3, 0 to -4), listOf(-3 to 2, -4 to 3, -5 to 4), listOf(3 to 2, 4 to 3, 5 to 4))
        for (cola in colas) cola.forEachIndexed { i, (dx, dy) -> pon(P.l, X + dx, Y + dy, if (i < 2) R[3 - i] else M[2]) }
    }

    private fun wakanki(P: Pincel, e: Int) {
        val n = intArrayOf(0, 2, 3, 5, 6, 7)[e]
        val s = doubleArrayOf(0.0, 0.5, 0.7, 0.9, 1.0, 1.0)[e]
        for (i in 0 until n) {
            val a = -26 + (52 * (i + 0.5)) / n + (P.rng() - 0.5) * 6
            val largo = (14 + 5 * cos((a * Math.PI) / 90)) * s + P.rng()
            hoja(P, C + a / 12, S, a, largo, 2.1 * s + 0.5, OpHoja(perfil = "lanza", curva = 0.14, capa = i % 2, nervio = false))
        }
        if (e >= 4 && !P.marchita) {
            val tallos = if (e == 5) listOf(d(-1, -9, 28), d(1, 10, 31), d(0, 1, 34)) else listOf(d(-1, -7, 22), d(1, 8, 24))
            for (t in tallos) {
                val (dx, ex, ey) = Triple(t[0], t[1], t[2])
                curva(P, C + dx, S - 2, C + dx * 3, S - ey * 0.7, C + ex, S - ey)
                if (e == 5) florWakanki(P, C + ex, S - ey + 3) else disco(P, C + ex, S - ey + 1, 1.5, P.R.punta)
            }
        }
    }

    // --- Huarango: tronco torcido, copa plana de hojitas, amentos y vainas
    private fun huarango(P: Pincel, e: Int) {
        val Rt = tinte(P, "#6b4a33")
        fun fr(x: Double, y: Double, a0: Double, a1: Double, len: Double) = fronda(P, x, y, a0, a1, len, pinna = 2.6, ancho = 1.1, angulo = 62.0)
        if (e == 1) {
            curva(P, C, S, C - 1, S - 4, C, S - 7, OpCurva(rampa = Rt))
            fr(C, S - 7, -40.0, -62.0, 7.0)
            fr(C, S - 7, 40.0, 62.0, 7.0)
            return
        }
        if (e == 2) {
            curva(P, C, S, C + 3, S - 8, C - 1, S - 14, OpCurva(rampa = Rt, grosor = 2))
            for (f in listOf(d(-62, -92, 10), d(56, 86, 10), d(-16, -32, 10), d(20, 36, 9))) fr(C - 1, S - 14, f[0], f[1], f[2])
            return
        }
        val cima = S - intArrayOf(0, 0, 0, 15, 17, 19)[e]
        val ancho = intArrayOf(0, 0, 0, 16, 19, 21)[e]
        elipse(P, C, cima - 5, ancho.toDouble(), 5.5, P.R.hoja, 1)
        cilindro(P, C - 1, S, C + 3, S - 8, 3.2, 2.4, OpCilindro(rampa = Rt, tope = SUELO))
        cilindro(P, C + 3, S - 8, C - 1, cima, 2.4, 1.8, OpCilindro(rampa = Rt))
        curva(P, C - 1, cima + 2, C - 8, cima, C - ancho + 4, cima - 3, OpCurva(rampa = Rt, grosor = 2))
        curva(P, C, cima + 1, C + 8, cima - 1, C + ancho - 3, cima - 2, OpCurva(rampa = Rt, grosor = 2))
        val n = 26 + e * 5
        for (i in 0 until n) {
            val x = C + (P.rng() * 2 - 1) * (ancho - 1)
            val y = cima - 5 + (P.rng() * 2 - 1) * 4.5 - 1.5
            hoja(P, x, y, (x - C) * 3 + (P.rng() - 0.5) * 50, 3.2, 1.2, OpHoja(nervio = false, capa = if (P.rng() < 0.4) 1 else 0))
        }
        if (e >= 4 && !P.marchita) {
            for (i in 0 until 7) {
                val x = C - ancho + 5 + (i * (2 * ancho - 10)).toDouble() / 6
                val y = cima + 0.5 - abs(x - C) * 0.08
                if (e == 4) {
                    for (j in 0 until 4) pm(P, x, y + j, P.R.flor[if (j < 2) 4 else 3])
                } else {
                    val lado = if (i % 2 != 0) 1 else -1
                    curva(P, x, y, x + lado * 3, y + 3, x + lado * 2, y + 7, OpCurva(rampa = P.R.fruto, grosor = 2))
                }
            }
        }
    }

    // --- Ichu: mata de paja de la puna con plumas de semillas
    private fun ichu(P: Pincel, e: Int) {
        val n = intArrayOf(0, 7, 12, 18, 24, 30)[e]
        val alto = intArrayOf(0, 9, 15, 21, 25, 28)[e]
        val Rp = tinte(P, "#d4b56a")
        for (i in 0 until n) {
            val f = (i + 0.5) / n
            val lado = (f - 0.5) * 2
            val h = alto * (0.65 + 0.35 * cos(lado * 1.2)) + P.rng() * 3
            val x1 = C + lado * (10 + h * 0.55) + (P.rng() - 0.5) * 3
            val y1 = S - h + abs(lado) * h * 0.35
            val R = if (i % 3 == 0) Rp else P.R.hoja
            curva(P, C + lado * 3, S, C + lado * 4, S - h * 0.85, x1, y1, OpCurva(rampa = sube(R, if (i % 2 != 0) 1 else 2)))
        }
        if (e >= 4) {
            val m = if (e == 4) 3 else 6
            for (i in 0 until m) {
                val lado = ((i + 0.5) / m - 0.5) * 2
                val x1 = C + lado * 14
                val y1 = S - alto - 5 + abs(lado) * 6
                curva(P, C + lado * 2, S, C + lado * 3, S - alto, x1, y1, OpCurva(rampa = sube(Rp, 1)))
                for (j in 0 until 7) pm(P, x1 + (if (j % 2 != 0) 1 else -1) * (1 + j * 0.3) + lado * j * 0.6, y1 + j, Rp[if (j % 3 != 0) 5 else 4])
            }
        }
    }

    // --- Quenua: arbolito de altura con corteza roja que se pela
    private fun quenua(P: Pincel, e: Int) {
        val Rt = tinte(P, "#b4552f")
        val Rl = tinte(P, "#e6a77c")
        fun mata(cx: Double, cy: Double, r: Double, capa: Int) {
            val n = ri(r * 2.2)
            for (i in 0 until n) {
                val a = (i * 360).toDouble() / n + P.rng() * 25
                val rad = (a * Math.PI) / 180
                hoja(P, cx + sin(rad) * r * 0.35, cy - cos(rad) * r * 0.35, if (a > 180) a - 360 else a, r * 0.75, 1.9, OpHoja(capa = capa, nervio = false, curva = 0.2))
            }
        }
        if (e == 1) {
            curva(P, C, S, C + 1, S - 4, C, S - 8, OpCurva(rampa = Rt))
            mata(C, S - 9, 4.0, 0)
            return
        }
        if (e == 2) {
            mata(C + 1, S - 15, 5.5, 1)
            curva(P, C, S, C - 3, S - 8, C + 1, S - 14, OpCurva(rampa = Rt, grosor = 2))
            mata(C + 1, S - 15, 5.5, 0)
            mata(C - 3, S - 8, 3.5, 0)
            return
        }
        val cima = S - intArrayOf(0, 0, 0, 17, 19, 21)[e]
        val grupos = mutableListOf(d(C - 9, cima + 1, 5.5), d(C + 9, cima, 6), d(C + 1, cima - 6, 6.5))
        if (e >= 4) grupos.addAll(listOf(d(C - 3, cima - 2, 5), d(C + 5, cima + 4, 4.5)))
        for (g in grupos) elipse(P, g[0], g[1], g[2] * 0.95, g[2] * 0.75, P.R.hoja, 1)
        for (g in grupos) mata(g[0], g[1], g[2], 1)
        cilindro(P, C - 2, S, C - 6, S - 12, 2.2, 1.6, OpCilindro(rampa = Rt, anillos = true, tope = SUELO))
        cilindro(P, C + 1, S, C + 6, S - 14, 2.1, 1.5, OpCilindro(rampa = Rt, anillos = true, tope = SUELO))
        cilindro(P, C, S, C + 1, cima, 2.6, 1.7, OpCilindro(rampa = Rt, anillos = true, tope = SUELO))
        curva(P, C - 6, S - 12, C - 8, cima + 4, C - 9, cima + 1, OpCurva(rampa = Rt, grosor = 2))
        curva(P, C + 6, S - 14, C + 8, cima + 3, C + 9, cima, OpCurva(rampa = Rt, grosor = 2))
        for (p in listOf(d(C - 1, S - 3), d(C + 1, S - 8), d(C - 4, S - 9), d(C + 4, S - 10), d(C, S - 13))) {
            pm(P, p[0], p[1], Rl[4])
            pm(P, p[0] + 1, p[1], Rl[3])
        }
        for (g in grupos) mata(g[0], g[1], g[2], 0)
        if (e == 5 && !P.marchita) for (g in grupos) hoja(P, g[0], g[1] - 3, 8.0, 3.0, 1.6, OpHoja(rampa = P.R.brote, nervio = false))
    }

    // --- Lucuma: hojas largas en roseta y frutos verdes de pulpa naranja
    private fun frutoLucuma(P: Pincel, x: Double, y: Double, partida: Boolean) {
        disco(P, x, y, 3.4, P.R.fruto)
        val m = mec(P, x, y)
        val cx = m[0]
        val cy = m[1]
        val X = ri(cx)
        val Y = ri(cy)
        pon(P.l, X, Y - 4, P.R.tallo[1])
        if (!partida) return
        val N = tinte(P, "#f0a030")
        for (yy in Y - 2..Y + 2) {
            for (xx in X..X + 2) {
                if (pow(xx - cx, 2.0) + pow(yy - cy, 2.0) > 4.6) continue
                pon(P.l, xx, yy, N[if (xx == X) 5 else if (yy < Y) 4 else 3])
            }
        }
        val Sm = tinte(P, "#5a3a22")
        pon(P.l, X + 1, Y, Sm[2])
        pon(P.l, X + 1, Y - 1, Sm[3])
    }

    private fun lucuma(P: Pincel, e: Int) {
        val Rt = tinte(P, "#6e5a48")
        fun roseta(x: Double, y: Double, r: Double, capa: Int) {
            for (a in intArrayOf(-150, -105, -60, -20, 20, 60, 105, 150)) {
                hoja(P, x, y, a + (P.rng() - 0.5) * 10, r, 2.4, OpHoja(perfil = "lanza", capa = capa, curva = 0.12, nervio = false))
            }
        }
        if (e == 1) {
            curva(P, C, S, C, S - 4, C + 0.5, S - 8, OpCurva(rampa = Rt))
            hoja(P, C + 0.5, S - 8, -42.0, 6.5, 2.0, OpHoja(perfil = "lanza", nervio = false))
            hoja(P, C + 0.5, S - 8, 38.0, 7.0, 2.1, OpHoja(perfil = "lanza", nervio = false))
            return
        }
        if (e == 2) {
            curva(P, C, S, C - 1, S - 7, C + 0.5, S - 14, OpCurva(rampa = Rt, grosor = 2))
            roseta(C + 0.5, S - 14, 7.0, 0)
            return
        }
        val cima = S - intArrayOf(0, 0, 0, 17, 19, 21)[e]
        val puntas = mutableListOf(d(C - 10, cima - 3), d(C + 11, cima - 4), d(C + 1, cima - 10))
        if (e >= 4) puntas.addAll(listOf(d(C - 5, cima - 12), d(C + 7, cima - 11)))
        for (p in puntas) roseta(p[0], p[1], 8.0, 1)
        cilindro(P, C, S, C + 1, cima + 3, 2.4, 1.6, OpCilindro(rampa = Rt, tope = SUELO))
        for (p in puntas) curva(P, C + 0.5, cima + 4, (C + p[0]) / 2, cima + 2, p[0], p[1], OpCurva(rampa = Rt, grosor = 2))
        for (p in puntas) roseta(p[0], p[1], 7.5, 0)
        if (e >= 4 && !P.marchita) {
            puntas.take(4).forEachIndexed { i, p ->
                if (e == 4) disco(P, p[0] + (if (i % 2 != 0) 2 else -2), p[1] + 4, 1.8, P.R.verde)
                else frutoLucuma(P, p[0] + (if (i % 2 != 0) 2 else -2), p[1] + 7, i == 1)
            }
        }
    }

    // --- Aguaymanto: hojas acorazonadas, campanitas amarillas y farolitos de papel
    private fun campana(P: Pincel, x: Double, y: Double) {
        val m = mec(P, x, y)
        val X = ri(m[0])
        val Y = ri(m[1])
        val R = P.R.flor
        val M = tinte(P, "#6b4a1e")
        pon(P.l, X, Y, P.R.hoja[2])
        pon(P.l, X - 1, Y + 1, R[4]); pon(P.l, X, Y + 1, R[5]); pon(P.l, X + 1, Y + 1, R[3])
        listOf(R[3], R[4], M[2], R[3], R[2]).forEachIndexed { i, c -> pon(P.l, X - 2 + i, Y + 2, c) }
        listOf(R[3], M[1], R[2], M[1], R[1]).forEachIndexed { i, c -> pon(P.l, X - 2 + i, Y + 3, c) }
    }

    private fun farolito(P: Pincel, x: Double, y: Double, abierto: Boolean) {
        val m = mec(P, x, y)
        val X = ri(m[0])
        val Y = ri(m[1])
        val H = tinte(P, "#d8bf7e")
        val B = tinte(P, "#f29a1f")
        pon(P.l, X, Y, P.R.tallo[2])
        intArrayOf(1, 3, 5, 5, 5, 3, 1).forEachIndexed { i, w ->
            val yy = Y + 1 + i
            val mitad = w shr 1
            for (dx in -mitad..mitad) {
                val borde = abs(dx) == mitad && w > 1
                var c = if (borde) H[if (dx < 0) 2 else 1] else H[if (dx % 2 == 0) (if (dx < 0) 4 else 3) else 2]
                if (i == 0) c = H[3]
                if (abierto && i >= 2 && i <= 5 && abs(dx) <= 1) c = B[if (dx < 0) 5 else if (dx == 0) (if (i < 4) 4 else 3) else 2]
                pon(P.l, X + dx, yy, c)
            }
        }
    }

    private fun aguaymanto(P: Pincel, e: Int) {
        val cor = OpHoja(perfil = "corazon", curva = 0.08, nervio = false)
        val alto = intArrayOf(0, 8, 14, 19, 22, 24)[e]
        val eje = bez(C, S, C + 2, S - alto * 0.5, C - 0.5, S - alto)
        val ramas = if (e <= 1) emptyList() else if (e == 2) listOf(d(0.5, -60, 9)) else listOf(d(0.3, -62, 13), d(0.42, 58, 13), d(0.66, -40, 10), d(0.75, 44, 10))
        val puntos = ArrayList<DoubleArray>()
        curva(P, C, S, C + 2, S - alto * 0.5, C - 0.5, S - alto, OpCurva(grosor = if (e >= 3) 2 else 1))
        ramas.forEachIndexed { i, r ->
            val p0 = eje.en(r[0])
            val nudos = ramaArco(P, p0[0], p0[1], r[1], r[1] * 1.2, r[2], 3)
            nudos.forEachIndexed { j, n ->
                hoja(P, n[0], n[1], n[2] + (if (j % 2 != 0) 50 else -50), 5.5, 3.1, cor.copy(capa = (i + j) % 2))
                puntos.add(d(n[0] + sign(r[1]) * 1, n[1] + 2))
            }
        }
        val tope = eje.en(1.0)
        hoja(P, tope[0], tope[1], -40.0, if (e == 1) 5.0 else 6.0, if (e == 1) 2.8 else 3.3, cor)
        hoja(P, tope[0], tope[1], 36.0, if (e == 1) 5.0 else 6.0, if (e == 1) 2.8 else 3.3, cor)
        if (e >= 2) {
            val mm = eje.en(0.55)
            hoja(P, mm[0], mm[1], -80.0, 6.0, 3.2, cor)
            hoja(P, mm[0], mm[1], 78.0, 6.0, 3.2, cor)
        }
        if (e >= 4 && !P.marchita) {
            puntos.take(7).forEachIndexed { i, p -> if (e == 4) campana(P, p[0], p[1]) else farolito(P, p[0], p[1], i % 3 == 1) }
        }
    }

    // --- Quinua: tallo recto, hojas de pata de ganso y panoja de colores
    private fun quinua(P: Pincel, e: Int) {
        val alto = intArrayOf(0, 9, 16, 24, 30, 34)[e]
        val Rt = tinte(P, "#86803a")
        val eje = bez(C, S, C - 1, S - alto * 0.5, C, S - alto)
        val n = intArrayOf(0, 2, 4, 6, 8, 9)[e]
        val hojas = ArrayList<DoubleArray>()
        for (i in 0 until n) {
            val f = 0.12 + (0.78 * i) / max(1, n)
            val p = eje.en(f)
            val lado = if (i % 2 != 0) 1 else -1
            val largo = (8 - 3.5 * f) * (if (e == 1) 0.7 else 1.0)
            hojas.add(d(p[0], p[1], lado * (52 + f * 18), largo, i % 2))
        }
        for (h in hojas.filter { it[4] == 1.0 }) hoja(P, h[0], h[1], h[2], h[3], h[3] * 0.55, OpHoja(dientes = 2, curva = 0.18, capa = 1, nervio = h[3] > 5))
        curva(P, C, S, C - 1, S - alto * 0.5, C, S - alto, OpCurva(rampa = Rt, grosor = if (e >= 3) 2 else 1))
        for (h in hojas.filter { it[4] == 0.0 }) hoja(P, h[0], h[1], h[2], h[3], h[3] * 0.55, OpHoja(dientes = 2, curva = 0.18, nervio = h[3] > 5))
        if (e >= 3) {
            val R = if (e == 5) P.R.flor else if (e == 4) tinte(P, "#b9b84a") else tinte(P, "#8fae4a")
            panoja(P, C, S - alto + 2, intArrayOf(0, 0, 0, 5, 10, 14)[e], doubleArrayOf(0.0, 0.0, 0.0, 2.2, 3.6, 4.6)[e], R)
            if (e == 5) {
                val p1 = eje.en(0.72)
                val p2 = eje.en(0.62)
                panoja(P, p1[0] - 4, p1[1] - 1, 7, 2.2, R)
                panoja(P, p2[0] + 4, p2[1] - 1, 6, 2.0, R)
            }
        } else {
            val t = eje.en(1.0)
            hoja(P, t[0], t[1], -20.0, 4.0, 2.0, OpHoja(rampa = P.R.brote, nervio = false))
            hoja(P, t[0], t[1], 22.0, 4.0, 2.0, OpHoja(rampa = P.R.brote, nervio = false))
        }
    }

    // --- Chancapiedra: ramitas con hojitas en dos filas y frutitos debajo
    private fun chancapiedra(P: Pincel, e: Int) {
        val alto = intArrayOf(0, 8, 13, 18, 21, 23)[e]
        val Rt = tinte(P, "#9a6a4a")
        val eje = bez(C, S, C + 1, S - alto * 0.5, C, S - alto)
        curva(P, C, S, C + 1, S - alto * 0.5, C, S - alto, OpCurva(rampa = Rt))
        val n = intArrayOf(0, 2, 4, 6, 7, 8)[e]
        val bajo = ArrayList<DoubleArray>()
        for (i in n - 1 downTo 0) {
            val f = 0.25 + (0.68 * i) / max(1, n)
            val p = eje.en(f)
            val lado = if (i % 2 != 0) 1 else -1
            val pts = fronda(P, p[0], p[1], lado * 66.0, lado * 96.0, 8.5 - 3 * f, pinna = 2.2, ancho = 1.0, angulo = 78.0, pasosPedidos = 5, raquis = Rt, capa = i % 2)
            for (q in pts.drop(1)) bajo.add(d(q[0], q[1] + 1.5))
        }
        val t = eje.en(1.0)
        hoja(P, t[0], t[1], -18.0, 3.0, 1.3, OpHoja(rampa = P.R.brote, nervio = false))
        hoja(P, t[0], t[1], 18.0, 3.0, 1.3, OpHoja(rampa = P.R.brote, nervio = false))
        if (e >= 4 && !P.marchita) {
            bajo.forEachIndexed { i, q ->
                if (i % 2 != 0) return@forEachIndexed
                if (e == 4) pm(P, q[0], q[1], P.R.flor[5])
                else {
                    pm(P, q[0], q[1], P.R.verde[4])
                    pm(P, q[0] + 1, q[1], P.R.verde[3])
                    pm(P, q[0], q[1] + 1, P.R.verde[2])
                }
            }
        }
    }

    // --- Matico: tallos con nudos, hojas rugosas y espigas curvas como ganchos
    private val TALLOS_MATICO = listOf(
        emptyList(),
        listOf(d(0, -4, 9)),
        listOf(d(0, -6, 15)),
        listOf(d(-1, -14, 20), d(1, 16, 18)),
        listOf(d(-1, -16, 23), d(1, 18, 21), d(0, -2, 26)),
    )

    private fun matico(P: Pincel, e: Int) {
        val Rt = tinte(P, "#6f7a3e")
        val Rs = P.R.flor
        val patron = { p: InfoHoja, tono: Int, borde: Boolean, _: Int, _: Int, L: Double ->
            if (!borde && p.s > 0.22 && p.s < 0.9 && ri(p.t * L * 1.2 + p.s * 2) % 3 == 0) P.R.hoja[max(1, tono - 1)] else null
        }
        val tallos = TALLOS_MATICO[min(e, 4)]
        for (i in tallos.indices.reversed()) {
            val (dx, ang, len) = Triple(tallos[i][0], tallos[i][1], tallos[i][2])
            val pasos = max(2, ri(len / 6))
            val nudos = ramaArco(P, C + dx, S, ang * 0.4, ang, len + (if (e == 5) 2 else 0), pasos, OpCurva(rampa = Rt, grosor = 2))
            nudos.forEachIndexed { j, n ->
                disco(P, n[0], n[1], 1.2, Rt)
                val lado = if (j % 2 != 0) 1 else -1
                val largo = min(e, 3) * 2.6 + 3.5
                hoja(P, n[0], n[1], n[2] + lado * 64, largo, largo * 0.3, OpHoja(perfil = "lanza", curva = 0.24, nervio = largo > 8, patron = patron, capa = j % 2))
                if (e >= 4 && !P.marchita && j < nudos.size - 1) {
                    val l = if (e == 5) 8.0 else 5.0
                    curva(P, n[0], n[1], n[0] - lado * l * 0.7, n[1] - l * 0.15, n[0] - lado * l * 0.55, n[1] - l, OpCurva(rampa = Rs, grosor = 2))
                }
            }
            val u = nudos.last()
            hoja(P, u[0], u[1], u[2], 5.0, 1.6, OpHoja(perfil = "lanza", rampa = P.R.brote, nervio = false))
        }
    }

    // --- Molle: arbol lloron de hojas colgantes y racimos de pimienta rosada
    private fun bayas(P: Pincel, x: Double, y: Double) {
        val R = P.R.fruto
        for ((dx, dy) in listOf(0 to 0, -2 to 2, 1 to 2, -1 to 4, 2 to 4, 0 to 6)) {
            pm(P, x + dx, y + dy, R[4])
            pm(P, x + dx + 1, y + dy, R[2])
            pm(P, x + dx, y + dy + 1, R[3])
            pm(P, x + dx + 1, y + dy + 1, R[1])
        }
    }

    private fun molle(P: Pincel, e: Int) {
        val Rt = tinte(P, "#6d5340")
        fun fr(x: Double, y: Double, a0: Double, a1: Double, len: Double, capa: Int = 0) =
            fronda(P, x, y, a0, a1, len, pinna = 2.4, ancho = 1.0, angulo = 58.0, capa = capa)
        if (e == 1) {
            curva(P, C, S, C, S - 4, C, S - 8, OpCurva(rampa = Rt))
            fr(C, S - 8, -50.0, -84.0, 7.0)
            fr(C, S - 8, 50.0, 84.0, 7.0)
            return
        }
        if (e == 2) {
            curva(P, C, S, C - 2, S - 7, C, S - 14, OpCurva(rampa = Rt, grosor = 2))
            for (f in listOf(d(-70, -150, 12), d(70, 150, 12), d(-30, -110, 10), d(30, 110, 10))) fr(C, S - 14, f[0], f[1], f[2])
            return
        }
        val cima = S - intArrayOf(0, 0, 0, 19, 21, 23)[e]
        cilindro(P, C - 1, S, C + 2, cima + 3, 2.6, 1.7, OpCilindro(rampa = Rt, tope = SUELO))
        curva(P, C + 2, cima + 4, C - 6, cima - 4, C - 12, cima - 3, OpCurva(rampa = Rt, grosor = 2))
        curva(P, C + 2, cima + 4, C + 9, cima - 4, C + 13, cima - 2, OpCurva(rampa = Rt, grosor = 2))
        curva(P, C + 2, cima + 4, C + 1, cima - 4, C, cima - 9, OpCurva(rampa = Rt, grosor = 2))
        val anclas = mutableListOf(
            d(C - 12, cima - 3, -1, 16), d(C + 13, cima - 2, 1, 16), d(C, cima - 9, -1, 13), d(C, cima - 9, 1, 13),
            d(C - 6, cima - 3, -1, 14), d(C + 7, cima - 3, 1, 13)
        )
        if (e >= 4) anclas.addAll(listOf(d(C - 3, cima - 7, -1, 11), d(C + 4, cima - 7, 1, 11)))
        anclas.forEachIndexed { i, a -> fr(a[0], a[1], a[2] * 55, a[2] * 172, a[3] + (if (e == 5) 1 else 0), i % 2) }
        if (e >= 4 && !P.marchita) {
            for (a in anclas.take(6)) {
                val bx = a[0] + a[2] * 4
                val by = a[1] + a[3] * 0.45
                if (e == 4) panoja(P, bx, by, 4, 1.4, P.R.flor, hacia = 1, ralo = true) else bayas(P, bx, by)
            }
        }
    }

    // --- Lengua de suegra: hojas espada con bandas claras y borde amarillo
    private val HOJAS_LENGUA = listOf(
        emptyList(),
        listOf(d(-1, 9, -8, 0), d(1, 7, 12, 0)),
        listOf(d(-3, 13, -14, 1), d(3, 12, 16, 1), d(0, 16, 2, 0)),
        listOf(d(-6, 17, -16, 1), d(5, 16, 18, 1), d(-2, 24, -5, 0), d(2, 22, 7, 0), d(0, 13, -1, 0)),
        listOf(d(-7, 19, -18, 1), d(6, 18, 19, 1), d(-3, 27, -6, 0), d(3, 25, 8, 0), d(0, 15, -1, 0), d(-5, 12, -24, 0)),
        listOf(d(-7, 20, -18, 1), d(6, 19, 19, 1), d(-3, 30, -6, 0), d(3, 27, 8, 0), d(0, 17, -1, 0), d(-5, 13, -24, 0), d(1, 22, 3, 1)),
    )

    private fun lenguaSuegra(P: Pincel, e: Int) {
        val Rb = tinte(P, "#d8c24a")
        val Rc = tinte(P, "#7aa060")
        val patron = { p: InfoHoja, tono: Int, borde: Boolean, _: Int, _: Int, L: Double ->
            if (borde || p.s > 0.8) Rb[max(2, tono)]
            else {
                val banda = floor((p.t * L) / 2.2 + sin(p.s * 4 + p.t * 9) * 0.8).toInt()
                if (banda % 3 == 0) Rc[tono] else null
            }
        }
        val o = OpHoja(perfil = "gorda", curva = 0.04, nervio = false, patron = patron)
        for (h in HOJAS_LENGUA[e].sortedByDescending { it[3] }) {
            hoja(P, C + h[0], S, h[2], h[1], if (h[1] > 15) 3.4 else 2.6, o.copy(capa = h[3].toInt()))
        }
        if (e == 5) {
            hoja(P, C + 11, S, 12.0, 8.0, 2.2, o)
            hoja(P, C + 12, S, 26.0, 6.0, 2.0, o)
        }
    }

    // --- Sabila: roseta de hojas carnosas con manchas, dientes y vara de flores
    private fun sabila(P: Pincel, e: Int) {
        val Rm = tinte(P, "#dfe9cf")
        val Rd = tinte(P, "#eef0c8")
        val patron = { p: InfoHoja, tono: Int, borde: Boolean, x: Int, y: Int, L: Double ->
            if (borde) {
                if (tono >= 2 && floor(p.t * L).toInt() % 4 == 0 && p.t > 0.15 && p.t < 0.85) Rd[3] else null
            } else if (p.t > 0.12 && p.t < 0.8 && p.s < 0.75 && (((x * 7 + y * 11) % 17) + 17) % 17 == 0) {
                Rm[if (tono >= 4) 4 else 3]
            } else null
        }
        val s = doubleArrayOf(0.0, 0.45, 0.65, 0.85, 0.95, 1.0)[e]
        if (e >= 4) {
            val tope = if (e == 5) S - 41 else S - 30
            val Rv = tinte(P, "#8fa07a")
            curva(P, C + 1, S - 6, C + 3, (S + tope) / 2, C + 2, tope, OpCurva(rampa = Rv, grosor = 2))
            if (!P.marchita) {
                if (e == 4) disco(P, C + 2, tope - 1, 1.8, P.R.punta)
                else {
                    for (j in 0 until 6) {
                        val lado = if (j % 2 != 0) 1 else -1
                        val y = tope + j * 1.7
                        pm(P, C + 2 + lado * 2, y, P.R.flor[4])
                        pm(P, C + 2 + lado * 2, y + 1, P.R.flor[3])
                        pm(P, C + 2 + lado * 2, y + 2, P.R.flor[2])
                        pm(P, C + 2 + lado, y, Rv[3])
                    }
                }
            }
        }
        val angulos = intArrayOf(-64, 60, -44, 42, -25, 23, -9, 8, 0).take(intArrayOf(0, 3, 5, 7, 8, 9)[e])
        for (capa in intArrayOf(1, 0)) {
            for (a in angulos.filter { (if (abs(it) > 45) 1 else 0) == capa }) {
                val largo = (20 - abs(a) / 9.0) * s + 3
                hoja(P, C + a / 22.0, S - 1, a.toDouble(), largo, 3 * s + 0.8, OpHoja(perfil = "lanza", curva = 0.12, nervio = false, marcado = true, patron = patron, capa = capa))
            }
        }
    }

    // --- Helecho espada: frondas largas que se arquean y caen sobre la maceta
    private fun helechoEspada(P: Pincel, e: Int) {
        val n = intArrayOf(0, 3, 6, 9, 12, 14)[e]
        val len = intArrayOf(0, 9, 14, 19, 23, 26)[e]
        class F(val a0: Double, val a1: Double, val largo: Double, val capa: Int)
        val frondas = ArrayList<F>()
        for (i in 0 until n) {
            val f = (i + 0.5) / n
            val a0 = -78 + 156 * f + (P.rng() - 0.5) * 8
            val lado = if (a0 < 0) -1 else 1
            val a1 = a0 + lado * (40 + abs(a0) * 0.9)
            frondas.add(F(a0, a1, len * (0.85 + 0.25 * cos((a0 * Math.PI) / 180)) + P.rng() * 2, i % 2))
        }
        for (capa in intArrayOf(1, 0)) {
            for (f in frondas.filter { it.capa == capa }) {
                fronda(P, C + f.a0 / 26, S - 1, f.a0, f.a1, f.largo, pinna = if (e < 3) 2.7 else 3.6, ancho = 1.3, angulo = 72.0, capa = capa)
            }
        }
        if (e >= 5 && !P.marchita) {
            curva(P, C + 1, S, C + 3, S - 5, C + 2, S - 11, OpCurva(rampa = P.R.brote))
            val m = mec(P, C + 2, S - 11)
            for ((dx, dy) in listOf(1 to -1, 2 to -2, 1 to -3, 0 to -2)) pon(P.l, ri(m[0] + dx), ri(m[1] + dy), P.R.brote[4])
        }
    }

    /** amp = balanceo; aleteo = giro de cada hoja; hoja/flor/fruto = colores propios de la especie. */
    private class Especie(
        val amp: Double, val aleteo: Double, val hoja: String, val flor: String?, val fruto: String?,
        val maceta: EstiloMaceta, val dibujo: (Pincel, Int) -> Unit
    )

    private val ESPECIES: Map<String, Especie> by lazy {
        mapOf(
            "cantuta" to Especie(1.2, 4.0, "#5b8f4a", "#d81b60", null, EstiloMaceta("#c7683f")) { p, e -> cantuta(p, e) },
            "quina" to Especie(0.8, 4.0, "#3d7d3f", "#f4a6c6", null, EstiloMaceta("#4c6c9c", banda = true)) { p, e -> quina(p, e) },
            "puya" to Especie(0.25, 1.0, "#74958c", "#efe8c2", null, EstiloMaceta("#8f8a80", banda = true, acento = "#6b675f")) { p, e -> puya(p, e) },
            "wakanki" to Especie(0.7, 3.0, "#3f7d47", "#f2661c", null, EstiloMaceta("#e9e5dc")) { p, e -> wakanki(p, e) },
            "huarango" to Especie(0.7, 5.0, "#7a9e40", "#f2d23a", "#cfa54a", EstiloMaceta("#d7a23f")) { p, e -> huarango(p, e) },
            "ichu" to Especie(2.2, 0.0, "#a3a04a", null, null, EstiloMaceta("#a67d58")) { p, e -> ichu(p, e) },
            "quenua" to Especie(0.7, 4.0, "#3d6e3b", null, null, EstiloMaceta("#5d6672")) { p, e -> quenua(p, e) },
            "lucuma" to Especie(0.8, 4.0, "#2f6e3c", null, "#d2c85a", EstiloMaceta("#c7683f", banda = true)) { p, e -> lucuma(p, e) },
            "aguaymanto" to Especie(1.3, 5.0, "#5f9c4c", "#f3cf3a", "#f29a1f", EstiloMaceta("#e4d6b8", banda = true, acento = "#c7683f")) { p, e -> aguaymanto(p, e) },
            "quinua" to Especie(1.4, 4.0, "#6b9b3f", "#c8365a", null, EstiloMaceta("#c7683f")) { p, e -> quinua(p, e) },
            "chancapiedra" to Especie(1.2, 5.0, "#6fae55", "#eef3d8", null, EstiloMaceta("#a67d58")) { p, e -> chancapiedra(p, e) },
            "matico" to Especie(1.1, 4.0, "#4d8240", "#e8dfa6", null, EstiloMaceta("#4c6c9c")) { p, e -> matico(p, e) },
            "molle" to Especie(1.0, 6.0, "#709f48", "#f1e9c4", "#e0506b", EstiloMaceta("#d7a23f", banda = true)) { p, e -> molle(p, e) },
            "lengua_suegra" to Especie(0.15, 0.6, "#2f5f3b", null, null, EstiloMaceta("#e9e5dc", banda = true, acento = "#2f5f3b")) { p, e -> lenguaSuegra(p, e) },
            "sabila" to Especie(0.2, 1.2, "#7ea58c", "#f2b83a", null, EstiloMaceta("#8fa3ad")) { p, e -> sabila(p, e) },
            "helecho_espada" to Especie(1.2, 6.0, "#4f9b40", null, null, EstiloMaceta("#a67d58")) { p, e -> helechoEspada(p, e) },
        )
    }

    // ---------------------------------------------------------------------------------------------- fotogramas

    private fun rampas(ap: Ap, estado: String?): Rampas {
        val verde = ap.colorHoja
        val muerta = estado == MUERTA
        val seco = if (muerta) mezclar(verde, "#6e6258", 0.95) else mezclar(verde, "#b0803a", 0.74)
        val marchita = !estado.isNullOrEmpty()
        val esHoja = !muerta
        return Rampas(
            hoja = rampa(if (marchita) seco else verde, esHoja),
            amarilla = rampa(if (muerta) seco else mezclar(verde, "#c2a83e", 0.55), esHoja),
            brote = rampa(if (marchita) seco else mezclar(verde, "#cfe86e", 0.45), esHoja),
            tallo = rampa(if (muerta) "#5b5149" else mezclar(verde, "#5d6b24", 0.4), esHoja),
            talloSeco = rampa(if (muerta) "#5b5149" else "#7a5a34"),
            punta = rampa(mezclar(verde, ap.colorFlor ?: "#e2637f", 0.5)),
            flor = rampa(ap.colorFlor ?: ap.colorFruto ?: "#f08ab0"),
            centro = rampa("#f2c230"),
            fruto = rampa(ap.colorFruto ?: ap.colorFlor ?: "#d9473b"),
            // Fruto sin madurar: verde lima claro, para que se distinga de las hojas
            verde = rampa(mezclar("#dbe96a", ap.colorFruto ?: "#d9473b", 0.12)),
            tronco = rampa(if (muerta) "#5e554d" else if (marchita) "#7d6650" else "#8a5a3c"),
            tutor = rampa("#a47a52"),
            semilla = rampa("#c79a5e"),
        )
    }

    /** Color del cuerpo de cada maceta de la tienda: los mismos que macetas.js y MacetaPixel.kt. */
    private val CUERPO_MACETA = mapOf(
        "AZUL" to "#4A7FC1", "CREMA" to "#EBD9B0", "ROSA" to "#E88FB0", "DORADA" to "#D9A441", "TERRACOTA" to "#C46A3C"
    )

    private fun estiloMaceta(forma: Forma, codigo: String?): EstiloMaceta = estiloMaceta(forma.maceta, codigo)

    private fun estiloMaceta(base: EstiloMaceta, codigo: String?): EstiloMaceta {
        if (codigo.isNullOrEmpty()) return base
        return base.copy(color = CUERPO_MACETA[codigo] ?: CUERPO_MACETA.getValue("TERRACOTA"))
    }

    private fun dibujar(ap: Ap, etapaPedida: Int, k: Int, codigoMaceta: String?, estadoPedido: String?): IntArray {
        val especie = ap.especie?.let { ESPECIES[it] }
        val forma = FORMAS.getValue(ap.forma)
        // La especie trae sus propios colores (la IA solo aproxima los de la forma generica)
        val colores = if (especie != null) ap.copy(colorHoja = especie.hoja, colorFlor = especie.flor, colorFruto = especie.fruto) else ap
        val ciclo = cicloDe(ap)
        var etapa = etapaPedida
        var estado = estadoPedido?.takeIf { it.isNotEmpty() }
        // ETAPA_MARCHITA (6) es el formato antiguo: marchita con el tamano de la adulta
        if (etapa == ETAPA_MARCHITA) {
            etapa = 3
            estado = estado ?: MARCHITA
        }
        val marchita = estado != null
        val l = Lienzo()
        if (codigoMaceta != SIN_MACETA) maceta(l, estiloMaceta(especie?.maceta ?: forma.maceta, codigoMaceta))
        val semillaAzar = if (especie != null) ap.especie!!.length * 7919 + 13 + etapa * 104729 else ap.forma.length * 7919 + etapa * 104729
        val P = Pincel(
            l, k, marchita, Azar(semillaAzar),
            especie?.amp ?: forma.amp, especie?.aleteo ?: forma.aleteo, if (estado == MUERTA) 5.5 else 3.5, rampas(colores, estado),
            estado
        )
        if (etapa == 0) {
            P.amp = 0.8
            P.aleteo = 9.0
            semilla(P)
        } else if (especie != null) {
            // Las especies dibujan sus propias flores y frutos
            especie.dibujo(P, etapa)
        } else {
            val puntos = forma.dibujo(P, etapa, ciclo)
            if (!marchita && etapa >= 4 && ciclo != "follaje") {
                for (p in puntos) {
                    when {
                        ciclo == "fruto" -> fruto(P, p[0], p[1], etapa == 5)
                        etapa == 5 -> flor(P, p[0], p[1])
                        else -> boton(P, p[0], p[1])
                    }
                }
            }
        }
        contornear(l)
        sombra(l)
        return l.d
    }

    // Cache acotada: cada fotograma son 4096 pixeles y un jardin tiene pocas plantas a la vista
    private val cache = object : LinkedHashMap<String, IntArray>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, IntArray>?) = size > 400
    }

    /** Pixeles RGBA (4 valores 0..255 por pixel, 64x64) del fotograma [k] de la planta en esa etapa (0..6). */
    fun fotogramaRgba(apariencia: Apariencia?, etapa: Int, k: Int = 0, codigoMaceta: String? = null, estado: String? = null): IntArray {
        val ap = aparienciaDe(apariencia)
        val e = max(0, min(ETAPA_MARCHITA, etapa))
        val i = ((k % FOTOGRAMAS) + FOTOGRAMAS) % FOTOGRAMAS
        return dibujar(ap, e, i, codigoMaceta, estado)
    }

    /** Mismo fotograma en ARGB (un Int por pixel), listo para un Bitmap; se guarda en cache. */
    fun fotograma(apariencia: Apariencia?, etapa: Int, k: Int = 0, codigoMaceta: String? = null, estado: String? = null): IntArray {
        val ap = aparienciaDe(apariencia)
        val e = max(0, min(ETAPA_MARCHITA, etapa))
        val i = ((k % FOTOGRAMAS) + FOTOGRAMAS) % FOTOGRAMAS
        val clave = "${ap.forma}|${ap.especie.orEmpty()}|${ap.colorHoja}|${ap.colorFlor}|${ap.colorFruto}|${cicloDe(ap)}|$e|$i|${codigoMaceta.orEmpty()}|${estado.orEmpty()}"
        synchronized(cache) { cache[clave]?.let { return it } }
        val argb = aArgb(dibujar(ap, e, i, codigoMaceta, estado))
        synchronized(cache) { cache[clave] = argb }
        return argb
    }

    /** La maceta de esa forma sin nada plantado (RGBA). */
    fun macetaVaciaRgba(apariencia: Apariencia?, codigoMaceta: String? = null): IntArray {
        val ap = aparienciaDe(apariencia)
        val l = Lienzo()
        maceta(l, estiloMaceta(ap.especie?.let { ESPECIES[it]?.maceta } ?: FORMAS.getValue(ap.forma).maceta, codigoMaceta))
        contornear(l)
        sombra(l)
        return l.d
    }

    fun aArgb(rgba: IntArray): IntArray = IntArray(LADO * LADO) { p ->
        val i = p * 4
        (rgba[i + 3] shl 24) or (rgba[i] shl 16) or (rgba[i + 1] shl 8) or rgba[i + 2]
    }
}
