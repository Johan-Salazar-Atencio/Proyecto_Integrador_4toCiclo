// Cuidados de "Mi jardin". Los porcentajes los aplica Spring (PlantasService.cuidar);
// aqui solo estan los textos de los botones y de los avisos.
export const ACCIONES = {
  REGAR: { texto: 'Regar', icono: '💧', pista: '+20%', campo: 'humidityPercent' },
  SOL: { texto: 'Sol', icono: '☀️', pista: '+15%', campo: 'lightPercent' },
  ABONAR: { texto: 'Abonar', icono: '🌿', pista: '+10%', campo: 'healthPercent' },
}

// En recuperacion el abono rinde mucho mas (ABONO_RECUPERACION, ajustable por el admin): no se promete un numero.
// Abonar tiene un cupo diario por planta (ABONOS_POR_DIA): se muestra cuantos quedan
export function pistaDe(clave, planta) {
  if (clave !== 'ABONAR') return ACCIONES[clave].pista
  const base = planta.enRecuperacion ? 'Recupera' : ACCIONES.ABONAR.pista
  const quedan = planta.abonosRestantes
  if (quedan == null) return base
  return quedan > 0 ? `${base} · quedan ${quedan}` : 'Mañana más'
}

// Sin cupo de abonos hoy: el boton se desactiva
export const sinCupo = (clave, planta) => clave === 'ABONAR' && planta.abonosRestantes === 0

// Aviso tras un cuidado: si ya estaba al 100 % no sirvio de nada
export function mensajeCuidado(antes, despues, accion) {
  const nombre = despues.name
  const { campo } = ACCIONES[accion]
  if (antes[campo] >= 100) {
    return {
      REGAR: `${nombre} ya tiene toda el agua que necesita`,
      SOL: `${nombre} ya recibió toda la luz que necesita`,
      ABONAR: `${nombre} ya está en plena salud`,
    }[accion]
  }
  const subio = despues[campo] - antes[campo]
  return {
    REGAR: `Regaste a ${nombre}: +${subio}% de agua`,
    SOL: `${nombre} tomó sol: +${subio}% de luz`,
    ABONAR: `Abonaste a ${nombre}: +${subio}% de salud`,
  }[accion]
}
