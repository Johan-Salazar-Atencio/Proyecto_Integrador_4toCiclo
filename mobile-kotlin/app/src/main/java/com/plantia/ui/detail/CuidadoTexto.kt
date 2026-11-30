package com.plantia.ui.detail

// Del consejo de un cuidado (texto de la IA) a lo que muestra el reverso de su tarjeta.
// Mismas reglas que cuidadoTexto.js de la web; sin Android, para probarlo en pruebas unitarias.

private val CORTE_FRASE = Regex("(?<=[.!?])\\s+(?=[A-ZÁÉÍÓÚÑ¿¡])")

/** El consejo partido en pasos cortos (una frase por paso, sin el punto final). */
fun pasosDe(texto: String?): List<String> =
    texto.orEmpty()
        .split(CORTE_FRASE)
        .map { it.trim().removeSuffix(".") }
        .filter { it.isNotEmpty() }

// Cantidades que se leen de un vistazo: rangos ("6 a 8 horas", "18 °C y 30 °C"), un numero con unidad o el pH
private const val UNIDAD = "(?:°\\s?C|ºC|grados|horas?|h\\b|cm|mm|d[ií]as?|semanas?|meses|veces|litros?|ml|%)"
private const val NUMERO = "\\d+(?:[.,]\\d+)?"
private val PATRONES = listOf(
    Regex("pH[^.;]*?$NUMERO(?:\\s*(?:a|-|–|y)\\s*$NUMERO)?", RegexOption.IGNORE_CASE),
    Regex("$NUMERO\\s*$UNIDAD?\\s*(?:a|-|–|y)\\s*$NUMERO\\s*$UNIDAD", RegexOption.IGNORE_CASE),
    Regex("(?:cada|al menos|m[aá]s de|menos de)?\\s*$NUMERO\\s*$UNIDAD", RegexOption.IGNORE_CASE)
)

/** El dato rapido del consejo (p. ej. "6 a 8 horas"); null si no hay ninguna cantidad. */
fun datoRapido(texto: String?): String? {
    val t = texto.orEmpty()
    for (patron in PATRONES) {
        val m = patron.find(t) ?: continue
        return m.value.trim().replace(Regex("\\s*\\($"), "")
    }
    return null
}
