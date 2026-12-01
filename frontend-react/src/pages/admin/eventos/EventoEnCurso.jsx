import { useEffect, useState } from 'react'
import IconoAdmin from '../../../components/admin/IconoAdmin'
import { SEV, imagenDe, nombreDe } from './util'

const dos = (n) => String(n).padStart(2, '0')

// Cuenta regresiva hasta `fin` (se actualiza cada segundo)
function useRestante(fin) {
  const [ahora, setAhora] = useState(Date.now())
  useEffect(() => {
    const id = setInterval(() => setAhora(Date.now()), 1000)
    return () => clearInterval(id)
  }, [])
  const ms = Math.max(0, new Date(fin).getTime() - ahora)
  const total = Math.floor(ms / 1000)
  return { vencido: ms === 0, h: Math.floor(total / 3600), m: Math.floor((total % 3600) / 60), s: total % 60 }
}

// Evento activo (o programado) con cuenta regresiva y boton para cancelarlo; sin ninguno, aviso de que no hay nada
export default function EventoEnCurso({ evento, programado, tipos, cancelando, onCancelar }) {
  if (evento) return <Activo evento={evento} tipos={tipos} cancelando={cancelando} onCancelar={onCancelar} />
  if (programado) return <Programado evento={programado} tipos={tipos} cancelando={cancelando} onCancelar={onCancelar} />
  return (
    <section className="ad-card ad-c">
      <h3>Evento en curso</h3>
      <div className="ad-vacio">
        <IconoAdmin n="check" />
        <b>No hay ningún evento activo</b>
        <small className="ad-small">Elige un tipo de evento y presiona Lanzar.</small>
      </div>
    </section>
  )
}

// Cuenta regresiva hasta `inicio` (se actualiza cada segundo)
function useFalta(inicio) {
  const [ahora, setAhora] = useState(Date.now())
  useEffect(() => {
    const id = setInterval(() => setAhora(Date.now()), 1000)
    return () => clearInterval(id)
  }, [])
  const ms = Math.max(0, new Date(inicio).getTime() - ahora)
  const total = Math.floor(ms / 1000)
  return { h: Math.floor(total / 3600), m: Math.floor((total % 3600) / 60), s: total % 60 }
}

// Evento programado: aun no es visible para los usuarios (el EventoScheduler de Spring lo activa en su hora, cada 30 s)
function Programado({ evento, tipos, cancelando, onCancelar }) {
  const { h, m, s } = useFalta(evento.fecha_inicio)
  const tipo = tipos.find((t) => t.codigo === evento.tipo_evento)
  const foto = imagenDe(tipo)
  const sev = SEV[evento.severidad] || { texto: evento.severidad, color: 'var(--texto-suave)' }
  const hora = new Date(evento.fecha_inicio).toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' })

  return (
    <section className="ad-card ad-c ev-encurso">
      <div className="ev-tipo-fila">
        <h3>Evento programado</h3>
        <span className="ad-chip" style={{ '--c': 'var(--agua)' }}>{sev.texto.toUpperCase()}</span>
      </div>
      <div className="ev-encurso-info">
        {foto ? <img src={foto} alt={nombreDe(tipos, evento.tipo_evento)} /> : <div className="ev-sinimg"><IconoAdmin n="img" /></div>}
        <div>
          <b className="ev-encurso-nombre">{nombreDe(tipos, evento.tipo_evento)}</b>
          <small className="ad-small">{evento.region} · #EVT-{evento.id_desastre} · empieza a las {hora}</small>
          <small className="ad-small ev-reloj-t">AÚN NO ES VISIBLE PARA LOS USUARIOS · EMPIEZA EN</small>
          <div className="ev-reloj" aria-label="Tiempo para que empiece">{dos(h)}:{dos(m)}:{dos(s)}</div>
        </div>
      </div>
      {evento.mensaje_notificacion && <p className="ev-mensaje">{evento.mensaje_notificacion}</p>}
      <button type="button" className="ad-btn ad-btn-d" onClick={onCancelar} disabled={cancelando}>{cancelando ? 'Cancelando…' : 'Cancelar antes de que empiece'}</button>
    </section>
  )
}

function Activo({ evento, tipos, cancelando, onCancelar }) {
  const { vencido, h, m, s } = useRestante(evento.fecha_fin)
  const tipo = tipos.find((t) => t.codigo === evento.tipo_evento)
  const foto = imagenDe(tipo)
  const sev = SEV[evento.severidad] || { texto: evento.severidad, color: 'var(--texto-suave)' }

  return (
    <section className="ad-card ad-c ev-encurso">
      <div className="ev-tipo-fila">
        <h3>Evento en curso</h3>
        <span className="ad-chip" style={{ '--c': sev.color }}>{sev.texto.toUpperCase()}</span>
      </div>
      <div className="ev-encurso-info">
        {foto ? <img src={foto} alt={nombreDe(tipos, evento.tipo_evento)} /> : <div className="ev-sinimg"><IconoAdmin n="img" /></div>}
        <div>
          <b className="ev-encurso-nombre">{nombreDe(tipos, evento.tipo_evento)}</b>
          <small className="ad-small">{evento.region} · #EVT-{evento.id_desastre}</small>
          <small className="ad-small ev-reloj-t">{vencido ? 'VENTANA VENCIDA' : 'TIEMPO RESTANTE'}</small>
          <div className="ev-reloj" aria-label="Tiempo restante">{dos(h)}:{dos(m)}:{dos(s)}</div>
        </div>
      </div>
      {evento.mensaje_notificacion && <p className="ev-mensaje">{evento.mensaje_notificacion}</p>}
      <button type="button" className="ad-btn ad-btn-d" onClick={onCancelar} disabled={cancelando}>{cancelando ? 'Cancelando…' : 'Cancelar emergencia'}</button>
    </section>
  )
}
