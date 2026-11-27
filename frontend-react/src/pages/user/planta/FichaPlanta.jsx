import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Boton from '../../../components/Boton'
import PlantaPixel from '../../../components/PlantaPixel'
import { RUTAS } from '../../../routes/rutas'
import { agregarColeccion } from '../../../services/coleccion'
import { urlImagen } from '../../../services/home'
import { digitalizarPlanta, listarPlantasDigitales } from '../../../services/jardin'
import { avisoAntes, avisoDespues, plantaDeLaEspecie } from './yaEnJardin'
import RevelacionEscaneo from './RevelacionEscaneo'
import { pausarCelebraciones } from '../../../services/avisoLogros'
import { estiloDe, etiquetaPrecision, identificacionFallida, tarjetasCuidado, textoDiagnostico } from './mapeo'
import './ficha.css'

const LARGO_DIAGNOSTICO = 180
const LARGO_CUIDADO = 170 // a partir de aqui el texto de un cuidado se recorta con "Leer mas"

// Contenido de la ficha de una planta (ScanResultDto). Se usa para un escaneo nuevo y para
// una planta de la coleccion; en ese caso `mostrarGuardar` es false porque ya esta guardada.
export default function FichaPlanta({ resultado, mostrarGuardar = true, mostrarAcciones = true }) {
  const irA = useNavigate()
  const [guardando, setGuardando] = useState(false)
  const [errorGuardar, setErrorGuardar] = useState('')
  const [largo, setLargo] = useState(false)
  const [yaEnJardin, setYaEnJardin] = useState(null) // planta de la misma especie que ya esta en el jardin (QA-04)
  // Escaneo recien hecho: primero la revelacion (foto -> gemela pixel); la ficha completa queda detras
  const [revelando, setRevelando] = useState(() => mostrarAcciones && mostrarGuardar && !identificacionFallida(resultado))

  const fallida = identificacionFallida(resultado)
  // Sin revelacion (identificacion fallida o ficha de la coleccion) los logros que esperaban salen ya
  useEffect(() => { if (!revelando) pausarCelebraciones(false) }, [revelando])
  const cuidados = tarjetasCuidado(resultado)
  const diagnostico = textoDiagnostico(resultado)
  const precision = etiquetaPrecision(resultado)
  const foto = urlImagen(resultado.imagenUrl)
  const diagnosticoLargo = diagnostico && diagnostico.length > LARGO_DIAGNOSTICO

  // Antes de digitalizar se mira si la especie ya esta en el jardin, para avisarlo con claridad
  const cientifico = resultado.nombreCientifico
  useEffect(() => {
    if (!mostrarAcciones || !cientifico) return undefined
    let vivo = true
    listarPlantasDigitales()
      .then((plantas) => { if (vivo) setYaEnJardin(plantaDeLaEspecie(plantas, { nombreCientifico: cientifico })) })
      .catch(() => {})
    return () => { vivo = false }
  }, [cientifico, mostrarAcciones])

  const alDigitalizar = async () => {
    if (guardando) return
    setGuardando(true)
    setErrorGuardar('')
    try {
      const planta = await digitalizarPlanta(resultado)
      // Si ya estaba, no se reinicio: el jardin lo avisa y no repite la secuencia de digitalizacion
      const aviso = avisoDespues(planta)
      irA(RUTAS.JARDIN, { state: aviso ? { aviso } : { digitalizada: true } })
    } catch (e) {
      setErrorGuardar(e?.message || 'No se pudo digitalizar la planta.')
      setGuardando(false)
    }
  }

  const alGuardar = async () => {
    if (guardando) return
    setGuardando(true)
    setErrorGuardar('')
    try {
      await agregarColeccion(resultado.idEscaneo)
      irA(RUTAS.COLECCION)
    } catch (e) {
      setErrorGuardar(e?.message || 'No se pudo guardar en la colección.')
    } finally {
      setGuardando(false)
    }
  }

  const apariencia = resultado.apariencia
  const toxica = resultado.esToxicaMascotas || (resultado.cuidados || []).some((c) => c.tipo?.toUpperCase() === 'TOXICIDAD' && c.contenido?.trim())

  return (
    <div className="ficha">
      {revelando && (
        <RevelacionEscaneo
          resultado={resultado}
          foto={foto}
          precision={precision}
          cuidados={cuidados}
          aviso={yaEnJardin ? avisoAntes(yaEnJardin) : ''}
          yaEnJardin={yaEnJardin}
          guardando={guardando}
          error={errorGuardar}
          onAdoptar={alDigitalizar}
          onGuardar={alGuardar}
          onCerrar={() => setRevelando(false)}
        />
      )}

      {/* Cabecera: la foto real junto a su gemela pixel, y el nombre con sus etiquetas */}
      <section className="ficha-hero tarjeta aparece">
        <div className={`ficha-dupla ${apariencia && !fallida ? '' : 'ficha-dupla-sola'}`}>
          <figure className="ficha-foto">
            {foto ? <img src={foto} alt={resultado.nombreComun || 'Planta'} /> : <span aria-hidden="true">🪴</span>}
            {foto && <figcaption>Tu foto</figcaption>}
          </figure>
          {apariencia && !fallida && (
            <figure className="ficha-gemela">
              <PlantaPixel etapa={5} apariencia={apariencia} titulo={`Gemela pixel de ${resultado.nombreComun}`} />
              <figcaption>Su gemela pixel</figcaption>
            </figure>
          )}
        </div>
        <div className="ficha-nombre">
          <h2>{fallida ? 'Planta no identificada' : resultado.nombreComun}</h2>
          {!fallida && resultado.nombreCientifico && <p>{resultado.nombreCientifico}</p>}
          {!fallida && (precision || toxica || !diagnostico) && (
            <div className="ficha-etiquetas">
              {precision && <span className="ficha-etiqueta">🎯 {precision}</span>}
              {toxica && <span className="ficha-etiqueta ficha-etiqueta-alerta">⚠️ Tóxica para mascotas</span>}
              {!diagnostico && <span className="ficha-etiqueta ficha-etiqueta-ok">✅ Sin problemas detectados</span>}
            </div>
          )}
        </div>
      </section>

      {fallida ? (
        <section className="ficha-fallo tarjeta aparece" style={{ animationDelay: '0.08s' }}>
          <span>⚠️</span>
          <h2>Fallo en la identificación</h2>
          <p>No pudimos reconocer la planta. Intenta de nuevo con una foto más clara y bien iluminada.</p>
          <Boton onClick={() => irA(RUTAS.ESCANEAR)}>Volver a escanear</Boton>
        </section>
      ) : (
        <>
          {cuidados.length > 0 && (
            <section className="aparece" style={{ animationDelay: '0.08s' }}>
              <h2 className="seccion-titulo">Cómo cuidarla</h2>
              <div className="ficha-guia">
                {cuidados.map((c) => <TarjetaCuidado key={c.id || c.tipo} cuidado={c} />)}
              </div>
            </section>
          )}

          {diagnostico && (
            <section className="tarjeta ficha-diagnostico aparece" style={{ animationDelay: '0.14s' }}>
              <h2>🩺 Diagnóstico botánico</h2>
              <p className={diagnosticoLargo && !largo ? 'ficha-recortado' : ''}>{diagnostico}</p>
              {diagnosticoLargo && (
                <button className="ficha-leer" onClick={() => setLargo(!largo)}>{largo ? 'Leer menos' : 'Leer más…'}</button>
              )}
            </section>
          )}

          {mostrarAcciones && (
            <div className={`ficha-acciones ${mostrarGuardar ? '' : 'ficha-acciones-sola'}`}>
              <Boton onClick={alDigitalizar} disabled={guardando || yaEnJardin?.enBaul}>
                {yaEnJardin ? '🪴 Ver en mi jardín' : '🌱 Adoptar en mi jardín'}
              </Boton>
              {mostrarGuardar && (
                <Boton onClick={alGuardar} disabled={guardando}>
                  {guardando ? 'Guardando…' : '💾 Solo guardar'}
                </Boton>
              )}
              {mostrarGuardar && (
                <button className="boton boton-suave ficha-cancelar" onClick={() => irA(RUTAS.ESCANEAR)} disabled={guardando}>
                  Cancelar
                </button>
              )}
              {yaEnJardin && <p className="ficha-nota" role="status">{avisoAntes(yaEnJardin)}</p>}
              {errorGuardar && <div className="ficha-error" role="alert">{errorGuardar}</div>}
            </div>
          )}
        </>
      )}
    </div>
  )
}

// Un cuidado a la vista (sin acordeon): icono, tipo, el titulo corto y el consejo; los textos largos se recortan
function TarjetaCuidado({ cuidado }) {
  const [abierto, setAbierto] = useState(false)
  const estilo = estiloDe(cuidado.tipo)
  const texto = cuidado.contenido?.trim() || ''
  const largo = texto.length > LARGO_CUIDADO
  return (
    <article className="ficha-cuidado tarjeta">
      <header>
        <span className="ficha-cuidado-icono" style={{ background: estilo.fondo }} aria-hidden="true">{estilo.icono}</span>
        <div>
          <small>{estilo.texto}</small>
          <b>{cuidado.titulo && cuidado.titulo !== estilo.texto ? cuidado.titulo : estilo.texto}</b>
        </div>
      </header>
      <p className={largo && !abierto ? 'ficha-recortado' : ''}>{texto}</p>
      {largo && <button className="ficha-leer" onClick={() => setAbierto(!abierto)}>{abierto ? 'Leer menos' : 'Leer más…'}</button>}
    </article>
  )
}
