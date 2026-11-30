// Del consejo de un cuidado (texto de la IA) a lo que muestra el reverso de su tarjeta.
// Sin DOM, para probarlo con `node --test` (cuidadoTexto.test.js).

/** El consejo partido en pasos cortos (una frase por paso, sin el punto final). */
export function pasosDe(texto) {
  return String(texto || '')
    .split(/(?<=[.!?])\s+(?=[A-ZÁÉÍÓÚÑ¿¡])/)
    .map((p) => p.trim().replace(/[.]$/, ''))
    .filter(Boolean)
}

// Cantidades que se leen de un vistazo: rangos ("6 a 8 horas", "18 °C y 30 °C"), un numero con unidad o el pH
const UNIDAD = '(?:°\\s?C|ºC|grados|horas?|h\\b|cm|mm|d[ií]as?|semanas?|meses|veces|litros?|ml|%)'
const NUMERO = '\\d+(?:[.,]\\d+)?'
const PATRONES = [
  new RegExp(`pH[^.;]*?${NUMERO}(?:\\s*(?:a|-|–|y)\\s*${NUMERO})?`, 'i'),
  new RegExp(`${NUMERO}\\s*${UNIDAD}?\\s*(?:a|-|–|y)\\s*${NUMERO}\\s*${UNIDAD}`, 'i'),
  new RegExp(`(?:cada|al menos|m[aá]s de|menos de)?\\s*${NUMERO}\\s*${UNIDAD}`, 'i'),
]

/** El dato rapido del consejo (p. ej. "6 a 8 horas" o "pH ligeramente acido a neutro (6.0 a 6.8"); null si no hay. */
export function datoRapido(texto) {
  const t = String(texto || '')
  for (const patron of PATRONES) {
    const m = t.match(patron)
    if (m) return m[0].trim().replace(/\($/, '').replace(/\s*\($/, '')
  }
  return null
}
