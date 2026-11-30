package com.plantia.ui.garden

import com.plantia.data.model.AccionCuidado
import com.plantia.data.model.PlantSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mismos casos que animo.test.js de la web. */
class ConsejoTest {

    private fun planta(
        salud: Int = 80, agua: Int = 80, luz: Int = 80, fase: String = "", enRecuperacion: Boolean = false
    ) = PlantSummary("Rosa", "Rosa sp.", salud, agua, luz, "hoy", fase = fase, enRecuperacion = enRecuperacion)

    @Test
    fun pide_lo_que_mas_falta_y_felicita_si_todo_va_bien() {
        assertTrue(consejo(planta(agua = 20)).contains("riégala"))
        assertTrue(consejo(planta(luz = 10)).contains("luz"))
        assertTrue(consejo(planta()).contains("excelente"))
    }

    @Test
    fun una_planta_muerta_no_recibe_consejos_de_riego() {
        val texto = consejo(planta(salud = 0, agua = 0, fase = "MUERTA"))
        assertTrue(texto.contains("revívela"))
        assertFalse(texto.contains("riégala"))
    }

    @Test
    fun abonar_muestra_cuantas_veces_quedan_y_se_apaga_sin_cupo() {
        val conCupo = planta().copy(abonosRestantes = 2)
        assertEquals("+10% · quedan 2", pistaCuidado(AccionCuidado.ABONAR, conCupo))
        assertEquals("Recupera · quedan 1", pistaCuidado(AccionCuidado.ABONAR, planta(enRecuperacion = true).copy(abonosRestantes = 1)))
        assertEquals("Mañana más", pistaCuidado(AccionCuidado.ABONAR, planta().copy(abonosRestantes = 0)))
        assertEquals("+20%", pistaCuidado(AccionCuidado.REGAR, planta().copy(abonosRestantes = 0)))
        assertTrue(sinCupo(AccionCuidado.ABONAR, planta().copy(abonosRestantes = 0)))
        assertFalse(sinCupo(AccionCuidado.REGAR, planta().copy(abonosRestantes = 0)))
        // Un servidor viejo que no manda el cupo no bloquea nada
        assertFalse(sinCupo(AccionCuidado.ABONAR, planta()))
        assertEquals("+10%", pistaCuidado(AccionCuidado.ABONAR, planta()))
    }

    @Test
    fun en_recuperacion_solo_el_abono_la_salva() {
        val texto = consejo(planta(agua = 5, enRecuperacion = true))
        assertTrue(texto.contains("abono"))
        assertFalse(texto.contains("riégala"))
    }
}
