package com.plantia.ui.detail

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min

// Iconos de cuidado en pixel art (16x16), dibujados por codigo y animados por fotogramas: gotas que caen (riego),
// sol con rayos que giran (luz), termometro que sube (clima), brote que crece (sustrato), hojas que se mecen (abono).
// Port fiel de cuidadoSprites.js de la web: mismos pixeles y colores. Sin Android, para probarlo.

const val LADO_ICONO = 16
const val FOTOGRAMAS_ICONO = 8

/** Un pixel del icono; [color] en ARGB. */
data class PixelCuidado(val x: Int, val y: Int, val color: Int)

private val GOTA = listOf("...X...", "..XXX..", ".XXXXX.", "XXXXXXX", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..")
private val HOJA = listOf("..XX", ".XXX", "XXXX", "XXX.", "XX..")

private fun c(hex: Long): Int = (0xFF000000 or hex).toInt()

// Math.round de JS (la mitad redondea hacia arriba)
private fun redondear(v: Double): Int = floor(v + 0.5).toInt()

private class Lienzo {
    val px = mutableListOf<PixelCuidado>()
    fun p(x: Int, y: Int, color: Long) { px += PixelCuidado(x, y, c(color)) }

    // Pinta una mascara con relleno y contorno (lo que toca un pixel vacio por fuera es contorno)
    fun mascara(filas: List<String>, ox: Int, oy: Int, relleno: Long, borde: Long) {
        fun dentro(x: Int, y: Int) = filas.getOrNull(y)?.getOrNull(x) == 'X'
        filas.forEachIndexed { y, fila ->
            fila.forEachIndexed { x, ch ->
                if (ch != 'X') return@forEachIndexed
                val orilla = !dentro(x - 1, y) || !dentro(x + 1, y) || !dentro(x, y - 1) || !dentro(x, y + 1)
                p(ox + x, oy + y, if (orilla) borde else relleno)
            }
        }
    }
}

private fun riego(k: Int) = Lienzo().apply {
    val bote = if (k % 4 < 2) 0 else 1
    mascara(GOTA, 4, 1 + bote, 0x4aa3e8, 0x1e4f8a)
    p(6, 4 + bote, 0xbfe6ff); p(6, 5 + bote, 0xbfe6ff); p(7, 4 + bote, 0xe6f6ff)
    // Dos gotitas que caen desfasadas y salpican abajo
    for ((x, fase) in listOf(3 to 0, 12 to 4)) {
        val t = (k + fase) % FOTOGRAMAS_ICONO
        if (t < 5) {
            p(x, 10 + t, 0x4aa3e8); p(x, 9 + t, 0xbfe6ff)
        } else {
            p(x - 1, 15, 0x7cc4f2); p(x + 1, 15, 0x7cc4f2); p(x, 14, 0xbfe6ff)
        }
    }
}.px

private fun luz(k: Int) = Lienzo().apply {
    for (y in 0 until LADO_ICONO) for (x in 0 until LADO_ICONO) {
        val d = hypot(x - 7.5, y - 7.5)
        if (d <= 3.6) p(x, y, if (d > 2.8) 0xf59e0b else if (x + y < 13) 0xfff1a8 else 0xffcc33)
    }
    // 8 rayos; en fotogramas alternos se alargan los rectos o los diagonales (parece que giran)
    val largo = k % 2 == 0
    val rectos = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
    val diagonales = listOf(1 to -1, 1 to 1, -1 to 1, -1 to -1)
    for ((dx, dy) in rectos) for (i in 5..(if (largo) 7 else 6)) p(redondear(7.5 + dx * i), redondear(7.5 + dy * i), 0xffd866)
    for ((dx, dy) in diagonales) for (i in 4..(if (largo) 4 else 5)) p(redondear(7.5 + dx * i), redondear(7.5 + dy * i), 0xffb020)
}.px

private fun temperatura(k: Int) = Lienzo().apply {
    val nivel = 10 - min(6, k) // el mercurio sube y vuelve a empezar
    for (y in 1..11) {
        p(6, y, 0x64748b); p(9, y, 0x64748b)
        p(7, y, if (y >= nivel) 0xef4444 else 0xe2e8f0); p(8, y, if (y >= nivel) 0xf87171 else 0xf1f5f9)
    }
    p(7, 0, 0x64748b); p(8, 0, 0x64748b)
    for (y in 10 until LADO_ICONO) for (x in 4..11) {
        val d = hypot(x - 7.5, y - 12.5)
        if (d <= 3.1) p(x, y, if (d > 2.3) 0x64748b else if (x < 7 && y < 12) 0xfca5a5 else 0xef4444)
    }
    for (y in listOf(3, 6, 9)) p(10, y, 0x94a3b8)
}.px

private fun sustrato(k: Int) = Lienzo().apply {
    for (y in 12 until LADO_ICONO) for (x in 1 until 15) {
        p(x, y, if ((x * 7 + y * 3) % 5 == 0) 0xc79a5e else if (y == 12) 0x6b4428 else 0x8a5a3c)
    }
    val alto = 1 + min(6, k) // el brote crece fotograma a fotograma
    for (i in 0 until alto) p(8, 11 - i, 0x4c8a2e)
    val cima = 12 - alto
    if (alto >= 3) { p(7, cima + 1, 0x6cc04a); p(6, cima, 0x6cc04a); p(5, cima, 0x8fd16a) }
    if (alto >= 5) { p(9, cima + 2, 0x6cc04a); p(10, cima + 1, 0x6cc04a); p(11, cima + 1, 0x8fd16a) }
    if (alto >= 7) p(8, cima, 0xa9e07c)
}.px

private fun abono(k: Int) = Lienzo().apply {
    val vaiven = intArrayOf(0, 1, 1, 0, 0, -1, -1, 0)[k % FOTOGRAMAS_ICONO]
    mascara(HOJA, 3 + vaiven, 4, 0x4caf50, 0x256b2a)
    mascara(HOJA.map { it.reversed() }, 9 - vaiven, 6, 0x7cb518, 0x3f6212)
    for (y in 9 until 15) p(8, y, 0x5b3a2a)
    // Destellos de nutrientes que aparecen y se apagan
    val brillos = listOf(2 to 2, 13 to 3, 12 to 12, 3 to 13)
    val (bx, by) = brillos[k % brillos.size]
    p(bx, by, 0xfff3b0); p(bx - 1, by, 0xd9f59a); p(bx + 1, by, 0xd9f59a); p(bx, by - 1, 0xd9f59a); p(bx, by + 1, 0xd9f59a)
}.px

private fun otro(k: Int) = Lienzo().apply {
    val r = 2 + if (k % 4 < 2) 1 else 2
    for (i in -r..r) { p(8 + i, 8, 0xa3e635); p(8, 8 + i, 0xa3e635) }
    p(8, 8, 0xffffff)
}.px

/** Pixeles del fotograma [k] del icono de ese tipo de cuidado (dentro de 16x16). */
fun pixelesCuidado(tipo: String?, k: Int = 0): List<PixelCuidado> {
    val f = ((k % FOTOGRAMAS_ICONO) + FOTOGRAMAS_ICONO) % FOTOGRAMAS_ICONO
    val px = when (tipo?.uppercase()) {
        "RIEGO" -> riego(f)
        "LUZ" -> luz(f)
        "TEMPERATURA" -> temperatura(f)
        "SUSTRATO" -> sustrato(f)
        "ABONO", "PODA" -> abono(f)
        else -> otro(f)
    }
    return px.filter { it.x in 0 until LADO_ICONO && it.y in 0 until LADO_ICONO }
}

/** Fotograma en reposo: el brote crecido y el termometro alto; el resto, el primero. */
fun fotogramaReposo(tipo: String?): Int = when (tipo?.uppercase()) {
    "SUSTRATO", "TEMPERATURA" -> 6
    else -> 0
}
