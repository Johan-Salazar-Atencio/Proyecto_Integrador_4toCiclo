import { useCallback, useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import PlantaPixel from '../../../components/PlantaPixel'
import { pausarCelebraciones } from '../../../services/avisoLogros'
import { estiloDe } from './mapeo'
import './revelacion.css'

// Lo primero que se ve al escanear: la foto se escanea, se pixela y se revela su gemela pixel adulta
// ("asi crecera"), y sube una carta con lo esencial y una sola accion principal: adoptarla en el jardin.
// La ficha completa (guia de cuidados, diagnostico) queda detras, a un toque ("Ver ficha completa").
//
// Fases: escanea -> pixela -> revela -> carta. Tocar en cualquier momento salta a la carta; con animaciones
// reducidas se abre directamente en la carta.
const MS_ESCANEA = 1100
const PASOS_PIXEL = [48, 32, 20, 12, 8] // lado de la foto en pixeles reales: cada paso mas grueso
const MS_PASO = 160
const MS_REVELA = 650
const LADO = 256 // 64 x 4: la gemela a escala entera

const reducido = () => typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

export default function RevelacionEscaneo({ resultado, foto, precision, cuidados, aviso, yaEnJardin, guardando, error, onAdoptar, onGuardar, onCerrar }) {
  const [fase, setFase] = useState(() => (reducido() ? 'carta' : 'escanea'))
  const lienzo = useRef(null)
  const boton = useRef(null)
  const imagen = useRef(null)

  // Linea de tiempo de la secuencia (una sola vez)
  useEffect(() => {
    if (fase === 'carta') return undefined
    const tiempos = []
    const pixela = MS_ESCANEA
    const revela = pixela + PASOS_PIXEL.length * MS_PASO
    tiempos.push(setTimeout(() => setFase((f) => (f === 'carta' ? f : 'pixela')), pixela))
    tiempos.push(setTimeout(() => setFase((f) => (f === 'carta' ? f : 'revela')), revela))
    tiempos.push(setTimeout(() => setFase('carta'), revela + MS_REVELA))
    return () => tiempos.forEach(clearTimeout)
    // Solo al montar: saltar a la carta no reinicia la secuencia
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // Pixelado de la foto: se dibuja cada vez a menos resolucion y se amplia sin suavizar
  useEffect(() => {
    if (fase !== 'pixela' || !lienzo.current) return undefined
    const ctx = lienzo.current.getContext('2d')
    const img = imagen.current
    if (!img || !img.complete || !img.naturalWidth) return undefined
    const lado = Math.min(img.naturalWidth, img.naturalHeight)
    const sx = (img.naturalWidth - lado) / 2
    const sy = (img.naturalHeight - lado) / 2
    const chico = document.createElement('canvas')
    let i = 0
    const pintar = () => {
      const n = PASOS_PIXEL[Math.min(i, PASOS_PIXEL.length - 1)]
      chico.width = chico.height = n
      chico.getContext('2d').drawImage(img, sx, sy, lado, lado, 0, 0, n, n)
      ctx.imageSmoothingEnabled = false
      ctx.clearRect(0, 0, LADO, LADO)
      ctx.drawImage(chico, 0, 0, n, n, 0, 0, LADO, LADO)
      i++
    }
    pintar()
    const id = setInterval(pintar, MS_PASO)
    return () => clearInterval(id)
  }, [fase])

  // Los logros del escaneo esperan a que se cierre la revelacion (si no, las dos pantallas se tapan)
  useEffect(() => {
    pausarCelebraciones(true)
    return () => pausarCelebraciones(false)
  }, [])

  // Mientras esta abierta: sin scroll detras, Escape abre la ficha y el foco va al boton principal
  useEffect(() => {
    const antes = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    const tecla = (e) => { if (e.key === 'Escape') onCerrar() }
    document.addEventListener('keydown', tecla)
    return () => { document.body.style.overflow = antes; document.removeEventListener('keydown', tecla) }
  }, [onCerrar])
  useEffect(() => { if (fase === 'carta') boton.current?.focus({ preventScroll: true }) }, [fase])

  const saltar = useCallback(() => setFase('carta'), [])
  const enCarta = fase === 'carta'
  const progreso = resultado.progreso
  const nueva = Boolean(resultado.nuevoEnColeccion)
  const premio = [progreso?.xpGanado > 0 && `+${progreso.xpGanado} XP`, progreso?.monedasGanadas > 0 && `+${progreso.monedasGanadas} 🍃`].filter(Boolean)
  const verFoto = fase === 'escanea' || (fase === 'pixela' && !foto)
  const verGemela = fase === 'revela' || enCarta || (fase === 'pixela' && !foto)

  return createPortal(
    <div className={`revelacion fase-${fase}`} role="dialog" aria-modal="true" aria-labelledby="revelacion-nombre" onClick={enCarta ? undefined : saltar}>
      <div className="revelacion-escena" aria-hidden="true">
        {foto && <img ref={imagen} src={foto} alt="" className={`revelacion-foto ${verFoto ? '' : 'oculta'}`} />}
        {foto && <canvas ref={lienzo} width={LADO} height={LADO} className={`revelacion-pixel ${fase === 'pixela' ? '' : 'oculta'}`} />}
        {fase === 'escanea' && <span className="revelacion-linea" />}
        {fase === 'revela' && <span className="revelacion-destello" />}
        <div className={`revelacion-gemela ${verGemela ? '' : 'oculta'}`}>
          <PlantaPixel etapa={5} apariencia={resultado.apariencia} titulo={`Gemela pixel de ${resultado.nombreComun}`} />
        </div>
        {verGemela && <span className="revelacion-etiqueta">Así crecerá</span>}
      </div>

      {!enCarta && <p className="revelacion-texto" aria-live="polite">{fase === 'escanea' ? 'Analizando tu planta…' : 'Creando su gemela pixel…'}</p>}

      {enCarta && (
        <section className="revelacion-carta" onClick={(e) => e.stopPropagation()}>
          <span className={`revelacion-chip ${nueva ? 'nueva' : ''}`}>{nueva ? '✨ ¡Especie nueva!' : '📖 Ya la conocías'}</span>
          <h2 id="revelacion-nombre">{resultado.nombreComun}</h2>
          {resultado.nombreCientifico && <p className="revelacion-cientifico">{resultado.nombreCientifico}</p>}
          <div className="revelacion-datos">
            {precision && <span>🎯 {precision}</span>}
            {premio.length > 0 && <span className="revelacion-premio">{premio.join(' · ')}</span>}
          </div>
          {cuidados.length > 0 && (
            <ul className="revelacion-cuidados">
              {cuidados.slice(0, 3).map((c) => {
                const estilo = estiloDe(c.tipo)
                return (
                  <li key={c.id || c.tipo} style={{ background: estilo.fondo }}>
                    <span aria-hidden="true">{estilo.icono}</span>
                    <b>{c.titulo || estilo.texto}</b>
                  </li>
                )
              })}
            </ul>
          )}
          {aviso && <p className="revelacion-aviso" role="status">{aviso}</p>}
          {error && <p className="revelacion-error" role="alert">{error}</p>}
          <button ref={boton} className="revelacion-adoptar" onClick={onAdoptar} disabled={guardando || yaEnJardin?.enBaul}>
            {guardando ? 'Un momento…' : yaEnJardin ? '🪴 Ver en mi jardín' : '🌱 Adoptar en mi jardín'}
          </button>
          <div className="revelacion-secundarias">
            <button onClick={onGuardar} disabled={guardando}>💾 Solo guardar</button>
            <button onClick={onCerrar}>Ver ficha completa</button>
          </div>
        </section>
      )}
      {!enCarta && <button className="revelacion-saltar" onClick={saltar}>Saltar</button>}
    </div>,
    document.body,
  )
}
