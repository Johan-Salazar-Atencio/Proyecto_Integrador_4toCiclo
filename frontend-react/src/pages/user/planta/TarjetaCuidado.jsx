import { useEffect, useRef, useState } from 'react'
import { FOTOGRAMAS_ICONO, LADO_ICONO, pixelesCuidado } from './cuidadoSprites'
import { datoRapido, pasosDe } from './cuidadoTexto'
import { estiloDe } from './mapeo'

const MS_ICONO = 140
const ESCALA_ICONO = 3 // 16 x 3 = 48 px: escala entera
// Fotograma en reposo: el brote crecido, el termometro alto; el resto, el primero
const REPOSO = { SUSTRATO: 6, TEMPERATURA: 6 }

const reducido = () => typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

// Icono del cuidado en pixel art; se anima mientras `activo` (raton encima o foco)
function IconoCuidado({ tipo, activo, fondo }) {
  const lienzo = useRef(null)
  useEffect(() => {
    const ctx = lienzo.current.getContext('2d')
    const pintar = (k) => {
      ctx.clearRect(0, 0, LADO_ICONO, LADO_ICONO)
      for (const [x, y, color] of pixelesCuidado(tipo, k)) {
        ctx.fillStyle = color
        ctx.fillRect(x, y, 1, 1)
      }
    }
    const reposo = REPOSO[tipo?.toUpperCase()] || 0
    if (!activo || reducido()) {
      pintar(reposo)
      return undefined
    }
    let k = 0
    pintar(k)
    const id = setInterval(() => { k = (k + 1) % FOTOGRAMAS_ICONO; pintar(k) }, MS_ICONO)
    return () => clearInterval(id)
  }, [tipo, activo])
  return (
    <span className="cuidado-icono" style={{ background: fondo }} aria-hidden="true">
      <canvas ref={lienzo} width={LADO_ICONO} height={LADO_ICONO} style={{ width: LADO_ICONO * ESCALA_ICONO, height: LADO_ICONO * ESCALA_ICONO }} />
    </span>
  )
}

/**
 * Un cuidado de la ficha, interactivo:
 * - al pasar o tocar se eleva y su icono pixel cobra vida;
 * - al tocarla se voltea: el consejo en pasos y su dato rapido ("6 a 8 horas").
 * (Sin "Lo hice hoy": la ficha es de una planta escaneada, que el jugador quiza ni digitalice.)
 */
export default function TarjetaCuidado({ cuidado }) {
  const estilo = estiloDe(cuidado.tipo)
  const texto = cuidado.contenido?.trim() || ''
  const titulo = cuidado.titulo && cuidado.titulo !== estilo.texto ? cuidado.titulo : estilo.texto
  const pasos = pasosDe(texto)
  const dato = datoRapido(texto)

  const [volteada, setVolteada] = useState(false)
  const [encima, setEncima] = useState(false)

  const voltear = () => setVolteada((v) => !v)
  const alTecla = (e) => {
    if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); voltear() }
  }

  return (
    <article
      className={`cuidado tarjeta ${volteada ? 'volteada' : ''}`}
      onMouseEnter={() => setEncima(true)}
      onMouseLeave={() => setEncima(false)}
      onFocus={() => setEncima(true)}
      onBlur={() => setEncima(false)}
    >
      <div
        className="cuidado-giro"
        role="button"
        tabIndex={0}
        aria-pressed={volteada}
        aria-label={`${estilo.texto}: ${titulo}. ${volteada ? 'Toca para volver' : 'Toca para ver los pasos'}`}
        onClick={voltear}
        onKeyDown={alTecla}
      >
        <div className="cuidado-cara cuidado-frente" aria-hidden={volteada}>
          <header>
            <IconoCuidado tipo={cuidado.tipo} activo={encima} fondo={estilo.fondo} />
            <div>
              <small>{estilo.texto}</small>
              <b>{titulo}</b>
            </div>
          </header>
          <p>{texto}</p>
          <span className="cuidado-pista">↻ Ver pasos</span>
        </div>
        <div className="cuidado-cara cuidado-reverso" aria-hidden={!volteada}>
          <header>
            <small>{estilo.texto}</small>
            {dato && <span className="cuidado-dato">{dato}</span>}
          </header>
          <ol>{pasos.map((p) => <li key={p}>{p}</li>)}</ol>
          <span className="cuidado-pista">↺ Volver</span>
        </div>
      </div>
    </article>
  )
}
