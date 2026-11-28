package com.plantia.ui.detail

import com.plantia.data.remote.dto.CuidadoSeccionDto
import com.plantia.data.remote.dto.ScanResultDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Mismos casos que cuidadoTexto.test.js de la web, mas la paridad pixel a pixel de los iconos. */
class CuidadoTarjetaTest {

    @Test
    fun parte_el_consejo_en_pasos_por_frase() {
        assertEquals(
            listOf("Mantén el sustrato húmedo pero sin encharcar", "Evita mojar las hojas y frutos directamente para prevenir hongos"),
            pasosDe("Mantén el sustrato húmedo pero sin encharcar. Evita mojar las hojas y frutos directamente para prevenir hongos.")
        )
        assertEquals(listOf("Una sola frase sin punto"), pasosDe("Una sola frase sin punto"))
        assertEquals(emptyList<String>(), pasosDe(""))
        assertEquals(emptyList<String>(), pasosDe(null))
        // "6.0" no parte la frase
        assertEquals(1, pasosDe("pH de 6.0 a 6.8 ideal.").size)
    }

    @Test
    fun saca_el_dato_rapido_de_los_consejos() {
        assertEquals("6 a 8 horas", datoRapido("Requiere al menos 6 a 8 horas diarias de luz solar directa."))
        assertEquals("20 °C y 30 °C", datoRapido("Prefiere temperaturas entre 20 °C y 30 °C. Es muy sensible."))
        val ph = datoRapido("Con un pH ligeramente ácido a neutro (6.0 a 6.8).")!!
        assertTrue(ph, Regex("^pH.*6\\.0 a 6\\.8$").matches(ph))
        assertEquals("2 cm", datoRapido("Regar cuando los primeros 2 cm del sustrato estén secos."))
        assertEquals("cada 7 días", datoRapido("Riega cada 7 días en verano."))
        assertNull(datoRapido("Aplica fertilizante rico en fósforo y potasio."))
    }

    @Test
    fun lo_hice_hoy_dura_solo_el_dia_en_que_se_marco() {
        val datos = mutableMapOf<String, String>()
        val clave = claveHecho(14, "riego")
        assertEquals("plantia:cuidado:14:RIEGO", clave)
        val lunes = hoy(Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 23, 9, 0) })
        val martes = hoy(Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 24, 9, 0) })
        assertEquals("2026-11-23", lunes)
        assertFalse(hechoHoy({ datos[it] }, clave, lunes))
        datos[clave] = lunes
        assertTrue(hechoHoy({ datos[it] }, clave, lunes))
        assertFalse(hechoHoy({ datos[it] }, clave, martes))
        // Sin almacenamiento (o si lanza) no rompe
        assertFalse(hechoHoy({ throw IllegalStateException("bloqueado") }, clave, lunes))
    }

    @Test
    fun cada_icono_tiene_pixeles_dentro_de_16x16_y_se_anima() {
        for (tipo in listOf("RIEGO", "LUZ", "TEMPERATURA", "SUSTRATO", "ABONO", "OTRO")) {
            val cuadros = (0 until FOTOGRAMAS_ICONO).map { pixelesCuidado(tipo, it) }
            cuadros.forEach { px ->
                assertTrue(tipo, px.isNotEmpty())
                assertTrue(tipo, px.all { it.x in 0 until LADO_ICONO && it.y in 0 until LADO_ICONO })
            }
            assertTrue("$tipo cambia entre fotogramas", cuadros.toSet().size > 1)
        }
        assertEquals(pixelesCuidado("ABONO", 3), pixelesCuidado("poda", 3))
    }

    /** Huella FNV-1a de todos los fotogramas, calculada con cuidadoSprites.js de la web: mismos pixeles y colores. */
    @Test
    fun los_iconos_son_identicos_a_los_de_la_web() {
        val esperadas = mapOf(
            "RIEGO" to (4119349749L to 5203),
            "LUZ" to (3458713877L to 6936),
            "TEMPERATURA" to (3057892281L to 9448),
            "SUSTRATO" to (816402934L to 7842),
            "ABONO" to (883116383L to 4550),
            "OTRO" to (4137446865L to 1944)
        )
        for ((tipo, esperada) in esperadas) {
            val s = StringBuilder()
            for (k in 0 until FOTOGRAMAS_ICONO) for (p in pixelesCuidado(tipo, k)) {
                s.append("$k:${p.x},${p.y},#%06x;".format(p.color and 0xFFFFFF))
            }
            var h = 0x811c9dc5L
            for (ch in s) {
                h = h xor ch.code.toLong()
                h = (h * 0x01000193L) and 0xFFFFFFFFL
            }
            assertEquals(tipo, esperada, h to s.length)
        }
    }

    @Test
    fun toxica_si_lo_dice_el_catalogo_o_hay_seccion_de_toxicidad() {
        assertTrue(ScanResultDto(esToxicaMascotas = true).esToxica())
        assertTrue(ScanResultDto(cuidados = listOf(CuidadoSeccionDto(tipo = "toxicidad", contenido = "Irrita"))).esToxica())
        assertFalse(ScanResultDto(cuidados = listOf(CuidadoSeccionDto(tipo = "TOXICIDAD", contenido = " "))).esToxica())
        assertFalse(ScanResultDto().esToxica())
    }
}
