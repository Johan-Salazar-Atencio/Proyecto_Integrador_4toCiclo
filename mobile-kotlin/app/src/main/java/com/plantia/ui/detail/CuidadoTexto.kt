package com.plantia.ui.detail

import java.util.Calendar

// Del consejo de un cuidado (texto de la IA) a lo que muestra el reverso de su tarjeta, y el "lo hice hoy".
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

// "Lo hice hoy": se recuerda en este telefono (por especie y tipo de cuidado) hasta que cambia el dia
fun claveHecho(idCatalogo: Int, tipo: String?): String = "plantia:cuidado:$idCatalogo:${tipo.orEmpty().uppercase()}"

fun hoy(fecha: Calendar = Calendar.getInstance()): String =
    "%04d-%02d-%02d".format(fecha.get(Calendar.YEAR), fecha.get(Calendar.MONTH) + 1, fecha.get(Calendar.DAY_OF_MONTH))

/** true si [clave] se marco hoy. [leer] devuelve lo guardado (o lanza si no hay almacenamiento). */
fun hechoHoy(leer: (String) -> String?, clave: String, dia: String = hoy()): Boolean =
    runCatching { leer(clave) == dia }.getOrDefault(false)
