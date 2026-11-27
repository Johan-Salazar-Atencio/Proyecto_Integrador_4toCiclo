// Del consejo de un cuidado (texto de la IA) a lo que muestra el reverso de su tarjeta, y el "lo hice hoy".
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

// "Lo hice hoy": se recuerda en este navegador (por especie y tipo de cuidado) hasta que cambia el dia
export const claveHecho = (idCatalogo, tipo) => `plantia:cuidado:${idCatalogo}:${String(tipo || '').toUpperCase()}`
export const hoy = (fecha = new Date()) =>
  `${fecha.getFullYear()}-${String(fecha.getMonth() + 1).padStart(2, '0')}-${String(fecha.getDate()).padStart(2, '0')}`

export function hechoHoy(almacen, clave, fecha = new Date()) {
  try {
    return almacen?.getItem(clave) === hoy(fecha)
  } catch {
    return false
  }
}

export function marcarHecho(almacen, clave, hecho, fecha = new Date()) {
  try {
    if (hecho) almacen?.setItem(clave, hoy(fecha))
    else almacen?.removeItem(clave)
  } catch { /* sin almacenamiento (modo privado): solo dura mientras la pagina esta abierta */ }
}
