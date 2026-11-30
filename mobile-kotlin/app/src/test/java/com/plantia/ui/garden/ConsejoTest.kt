package com.plantia.ui.garden

import com.plantia.data.model.PlantSummary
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
    fun en_recuperacion_solo_el_abono_la_salva() {
        val texto = consejo(planta(agua = 5, enRecuperacion = true))
        assertTrue(texto.contains("abono"))
        assertFalse(texto.contains("riégala"))
    }
}
