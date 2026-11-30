package com.plantia.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** La apariencia solo guarda campos conocidos; `especie` (dibujo propio en el jardin) es uno de ellos. */
class AparienciaUtilTest {

    @Test
    void conserva_la_especie_y_descarta_campos_desconocidos() {
        Map<String, Object> limpia = AparienciaUtil.limpiar(Map.of(
                "forma", "arbol", "especie", "lucuma", "colorHoja", "#2f6e3c", "tieneFruto", true, "otro", "x"));
        assertEquals("lucuma", limpia.get("especie"));
        assertEquals("arbol", limpia.get("forma"));
        assertFalse(limpia.containsKey("otro"));
    }

    @Test
    void la_especie_sobrevive_al_guardarla_como_json() {
        String json = AparienciaUtil.aJson(Map.of("forma", "roseta", "especie", "sabila"));
        assertEquals("sabila", AparienciaUtil.deJson(json).get("especie"));
    }
}
