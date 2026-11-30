// Plantas en pixel art (64x64) para el jardin, generadas segun la APARIENCIA que da la IA al
// escanear: forma de crecimiento, color de hoja y si tiene flores o frutos (y de que color).
//
// Nada se dibuja pixel a pixel: cada planta se compone con piezas parametricas (hoja, tallo,
// cilindro, fronda, esfera) sobre una maceta, con rampas de 6 tonos que viran a frio en la
// sombra y a calido en la luz, luz desde arriba a la izquierda y contorno oscuro. Como las
// piezas son parametricas, el balanceo no rota el dibujo: se redibuja cada fotograma con las
// hojas un poco desplazadas, y la planta marchita dobla de verdad sus hojas.
import { paletaDeMaceta } from './macetas'

export const LADO = 64
export const FOTOGRAMAS = 12

const SUELO = 47 // fila donde nace la planta (tierra de la maceta)
const CX = 32
const LUZ = [-0.55, -0.83]
const CONTORNO = [44, 32, 40]

// ---------------------------------------------------------------------------------------
// Apariencia
// ---------------------------------------------------------------------------------------

// Plantas digitalizadas antes de existir la apariencia (o si la IA no la envia)
export const APARIENCIA_DEFECTO = {
  forma: 'arbusto',
  colorHoja: '#4f9a52',
  tieneFlor: false,
  colorFlor: null,
  tieneFruto: true,
  colorFruto: '#d9473b',
}

const HEX = /^#?([0-9a-f]{6}|[0-9a-f]{3})$/i

// '#rrggbb' valido o el valor por defecto (la IA o el cliente pueden mandar cualquier cosa)
function hex(valor, defecto) {
  const m = HEX.exec(String(valor ?? '').trim())
  if (!m) return defecto
  const h = m[1].length === 3 ? [...m[1]].map((c) => c + c).join('') : m[1]
  return `#${h.toLowerCase()}`
}

export function aparienciaDe(apariencia) {
  if (!apariencia || typeof apariencia !== 'object') return APARIENCIA_DEFECTO
  return {
    forma: FORMAS[apariencia.forma] ? apariencia.forma : 'arbusto',
    // Especie con dibujo propio (la reconoce Django por el nombre cientifico); si no, se usa la forma
    especie: ESPECIES[apariencia.especie] ? apariencia.especie : null,
    colorHoja: hex(apariencia.colorHoja, APARIENCIA_DEFECTO.colorHoja),
    tieneFlor: Boolean(apariencia.tieneFlor),
    colorFlor: hex(apariencia.colorFlor, null),
    tieneFruto: Boolean(apariencia.tieneFruto),
    colorFruto: hex(apariencia.colorFruto, null),
  }
}

const SOLO_FOLLAJE = new Set(['monstera', 'helecho', 'palmera', 'trepadora'])
const SOLO_FLOR = new Set(['suculenta', 'roseta', 'cactus'])

// Como "madura" la planta en sus dos ultimas etapas: dando fruto, floreciendo o solo con mas hojas
export function cicloDe(apariencia) {
  const ap = aparienciaDe(apariencia)
  if (SOLO_FOLLAJE.has(ap.forma)) return 'follaje'
  if (SOLO_FLOR.has(ap.forma)) return ap.tieneFlor || ap.tieneFruto ? 'flor' : 'follaje'
  if (ap.tieneFruto) return 'fruto'
  return ap.tieneFlor ? 'flor' : 'follaje'
}

// ---------------------------------------------------------------------------------------
// Color
// ---------------------------------------------------------------------------------------

const aRgb = (h) => {
  const n = parseInt(h.slice(1), 16)
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255]
}

function aHsl([r, g, b]) {
  r /= 255; g /= 255; b /= 255
  const max = Math.max(r, g, b)
  const min = Math.min(r, g, b)
  const l = (max + min) / 2
  if (max === min) return [0, 0, l]
  const d = max - min
  const s = l > 0.5 ? d / (2 - max - min) : d / (max + min)
  let h
  if (max === r) h = (g - b) / d + (g < b ? 6 : 0)
  else if (max === g) h = (b - r) / d + 2
  else h = (r - g) / d + 4
  return [h * 60, s, l]
}

function deHsl(h, s, l) {
  s = Math.max(0, Math.min(1, s))
  l = Math.max(0, Math.min(1, l))
  const c = (1 - Math.abs(2 * l - 1)) * s
  const x = c * (1 - Math.abs(((h / 60) % 2) - 1))
  const m = l - c / 2
  const [r, g, b] = h < 60 ? [c, x, 0] : h < 120 ? [x, c, 0] : h < 180 ? [0, c, x] : h < 240 ? [0, x, c] : h < 300 ? [x, 0, c] : [c, 0, x]
  return [Math.round((r + m) * 255), Math.round((g + m) * 255), Math.round((b + m) * 255)]
}

// Acerca el tono `h` al `objetivo` por el camino corto del circulo cromatico
const virar = (h, objetivo, t) => (h + ((((objetivo - h + 540) % 360) - 180) * t) + 360) % 360

function mezclar(a, b, t) {
  const [r1, g1, b1] = aRgb(a)
  const [r2, g2, b2] = aRgb(b)
  const c = (x, y) => Math.round(x * (1 - t) + y * t).toString(16).padStart(2, '0')
  return `#${c(r1, r2)}${c(g1, g2)}${c(b1, b2)}`
}

// Rampa de 6 tonos (0 = contorno ... 5 = brillo). La sombra vira a azul y la luz a amarillo.
function rampa(color, { hoja = false } = {}) {
  let [h, s, l] = aHsl(aRgb(color))
  if (hoja) {
    l = Math.max(0.3, Math.min(0.5, l))
    s = Math.max(0.22, Math.min(0.6, s))
  }
  const fria = Math.max(s, 0.16)
  return [
    deHsl(virar(h, 245, 0.34), fria * 1.05, l * 0.3),
    deHsl(virar(h, 230, 0.22), fria, l * 0.52),
    deHsl(virar(h, 215, 0.1), s, l * 0.76),
    deHsl(h, s, l),
    deHsl(virar(h, 62, 0.16), s * 0.95, l + (1 - l) * 0.24),
    deHsl(virar(h, 58, 0.28), s * 0.85, l + (1 - l) * 0.5),
  ]
}

// ---------------------------------------------------------------------------------------
// Lienzo
// ---------------------------------------------------------------------------------------

// d = RGBA; m = mascara de "solido" (lo que recibe contorno)
const lienzo = () => ({ d: new Uint8ClampedArray(LADO * LADO * 4), m: new Uint8Array(LADO * LADO) })

function pon(l, x, y, c, solido = 1, alfa = 255) {
  if (x < 0 || x >= LADO || y < 0 || y >= LADO) return
  const i = (y * LADO + x) * 4
  l.d[i] = c[0]; l.d[i + 1] = c[1]; l.d[i + 2] = c[2]; l.d[i + 3] = alfa
  l.m[y * LADO + x] = solido
}

const hay = (l, x, y) => x >= 0 && x < LADO && y >= 0 && y < LADO && l.d[(y * LADO + x) * 4 + 3] > 0

// Contorno oscuro alrededor de todo lo solido (solo sobre pixeles vacios)
function contornear(l) {
  const marca = []
  for (let y = 0; y < LADO; y++) {
    for (let x = 0; x < LADO; x++) {
      if (hay(l, x, y)) continue
      const s = (xx, yy) => xx >= 0 && xx < LADO && yy >= 0 && yy < LADO && l.m[yy * LADO + xx] === 1
      if (s(x - 1, y) || s(x + 1, y) || s(x, y - 1) || s(x, y + 1)) marca.push([x, y])
    }
  }
  for (const [x, y] of marca) pon(l, x, y, CONTORNO, 2)
}

// Azar con semilla: cada fotograma repite exactamente las mismas decisiones
function azar(semilla) {
  let a = semilla >>> 0
  return () => {
    a = (a + 0x6d2b79f5) | 0
    let t = Math.imul(a ^ (a >>> 15), 1 | a)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

// ---------------------------------------------------------------------------------------
// Piezas
// ---------------------------------------------------------------------------------------

const fase = (P) => (2 * Math.PI * P.k) / FOTOGRAMAS

// Viento: desplaza un punto segun su altura sobre la maceta (la base no se mueve)
function mec(P, x, y) {
  const h = Math.max(0, SUELO - y) / 44
  const f = fase(P)
  let dx = P.amp * (h ** 1.4 * Math.sin(f) + 0.25 * h * Math.sin(2 * f + 1.3))
  if (P.marchita) dx = dx * 0.3 + P.caida * h * h
  return [x + dx, y + Math.abs(dx) * 0.12]
}

const bez = (x0, y0, cx, cy, x1, y1) => (t) => [
  (1 - t) ** 2 * x0 + 2 * (1 - t) * t * cx + t * t * x1,
  (1 - t) ** 2 * y0 + 2 * (1 - t) * t * cy + t * t * y1,
]

function muestrear(curva, n) {
  const pts = []
  for (let i = 0; i <= n; i++) pts.push(curva(i / n))
  return pts
}

// Punto de la polilinea mas cercano a (x, y): distancia, parametro 0..1, lado y direccion
function cercano(pts, x, y) {
  const n = pts.length - 1
  const r = { d: 1e9, t: 0, lado: 1, dx: 0, dy: -1, atras: false, tNeg: 0, dNeg: 0 }
  for (let i = 0; i < n; i++) {
    const [ax, ay] = pts[i]
    const vx = pts[i + 1][0] - ax
    const vy = pts[i + 1][1] - ay
    const l2 = vx * vx + vy * vy || 1e-6
    const u = ((x - ax) * vx + (y - ay) * vy) / l2
    const uc = Math.max(0, Math.min(1, u))
    const d2 = (x - ax - vx * uc) ** 2 + (y - ay - vy * uc) ** 2
    if (d2 < r.d) {
      const cruz = vx * (y - ay) - vy * (x - ax)
      const largo = Math.sqrt(l2)
      r.d = d2; r.t = (i + uc) / n; r.lado = cruz >= 0 ? 1 : -1
      r.dx = vx / largo; r.dy = vy / largo
      r.atras = i === 0 && u < 0
      r.tNeg = u / n; r.dNeg = Math.abs(cruz) / largo
    }
  }
  r.d = Math.sqrt(r.d)
  return r
}

// Ancho relativo (0..1) de la hoja a lo largo del nervio (t: 0 = base, 1 = punta)
const PERFIL = {
  ovada: (t) => (t <= 0 || t >= 1 ? 0 : Math.sin(Math.PI * t ** 0.75) ** 0.8),
  lanza: (t) => (t <= 0 || t >= 1 ? 0 : Math.sin(Math.PI * t ** 0.9) ** 1.15),
  gorda: (t) => (t <= 0 || t >= 1 ? 0 : Math.sin(Math.PI * t ** 0.62) ** 0.5),
  corazon: (t) => {
    if (t >= 1 || t <= -0.14) return 0
    if (t > 0.2) return Math.cos(((t - 0.2) / 0.8) * (Math.PI / 2)) ** 0.85
    return Math.sqrt(Math.max(0, 1 - ((0.2 - t) / 0.34) ** 2))
  },
}

// Hoja: nace en (bx, by), apunta a `ang` grados (0 = arriba, negativo = izquierda) y mide
// `len` de largo y `ancho` de medio ancho. Con `cortes` se abren ranuras de monstera.
function hoja(P, bx, by, ang, len, ancho, o = {}) {
  const { perfil = 'ovada', capa = 0, cortes = 0, agujeros = false, punta = null, curva = 0.14, dientes = 0 } = o
  let R = o.rampa || P.R.hoja
  const desfase = P.rng() * 6.283
  let a = ang
  let L = len
  let cv = curva
  if (P.marchita) {
    const sentido = a === 0 ? (P.rng() < 0.5 ? -1 : 1) : Math.sign(a)
    a = Math.max(-168, Math.min(168, a + sentido * (36 + P.rng() * 24)))
    cv = curva + 0.14
    L = len * 0.94
    if (R === P.R.hoja && P.rng() < 0.3) R = P.R.amarilla
  } else {
    a += P.aleteo * Math.sin(fase(P) + desfase)
  }
  const [x0, y0] = mec(P, bx, by)
  const rad = (a * Math.PI) / 180
  const dx = Math.sin(rad)
  const dy = -Math.cos(rad)
  const x1 = x0 + dx * L
  const y1 = y0 + dy * L
  let nx = -dy
  let ny = dx
  if (ny > 0) { nx = -nx; ny = -ny }
  const k = cv * L * Math.min(1, Math.abs(dx) * 1.5)
  const pts = muestrear(bez(x0, y0, (x0 + x1) / 2 + nx * k, (y0 + y1) / 2 + ny * k, x1, y1), 14)
  const ext = perfil === 'corazon' ? 0.14 : 0
  const w = PERFIL[perfil]
  const fino = ancho < 2.3
  const nervio = o.nervio ?? ancho >= 5
  const memo = new Map()

  const info = (x, y) => {
    const clave = y * 256 + x
    if (memo.has(clave)) return memo.get(clave)
    const q = cercano(pts, x, y)
    let t = q.t
    let d = q.d
    let p = null
    if (ext && q.atras) { t = q.tNeg; d = q.dNeg }
    // Borde dentado (frondas): el ancho alterna cada `dientes` pixeles a lo largo del nervio
    const diente = dientes && Math.floor((t * L) / dientes) % 2 === 0 ? 0.6 : 1
    const hw = w(t) * ancho * diente
    const dentro = (!q.atras || ext) && (d <= hw || (d <= 0.5 && t > 0.03 && t < 0.97))
    if (dentro && !(ext && t < 0.05 && d < 0.75)) {
      const s = hw > 0 ? Math.min(1, d / hw) : 0
      let hueco = false
      if (cortes && t > 0.2 && t < 0.88) {
        for (let i = 0; i < cortes && !hueco; i++) {
          const ti = 0.27 + ((i + 0.5) * 0.56) / cortes
          if (s > 0.36 && Math.abs(t - ti - 0.1 * (s - 0.36)) < 0.55 / L) hueco = true
          if (agujeros && s > 0.13 && s < 0.34 && Math.abs(t - ti + 0.07) < 0.8 / L) hueco = true
        }
      }
      p = { t, s, d, lado: q.lado, dx: q.dx, dy: q.dy, hueco }
    }
    memo.set(clave, p)
    return p
  }

  const m = Math.ceil(ancho) + 2
  const xs = pts.map((p) => p[0])
  const ys = pts.map((p) => p[1])
  for (let y = Math.floor(Math.min(...ys)) - m; y <= Math.ceil(Math.max(...ys)) + m; y++) {
    for (let x = Math.floor(Math.min(...xs)) - m; x <= Math.ceil(Math.max(...xs)) + m; x++) {
      const p = info(x, y)
      if (!p) continue
      const borde = !info(x - 1, y) || !info(x + 1, y) || !info(x, y - 1) || !info(x, y + 1)
      const luz = (-p.dy * LUZ[0] + p.dx * LUZ[1]) * p.lado > 0
      let tono
      if (p.hueco) tono = 0
      else if (fino) tono = p.t > 0.8 ? 4 : luz ? 4 : 3
      else if (borde) tono = o.marcado ? (luz ? 1 : 0) : luz ? 2 : 1
      else if (nervio && p.d < 0.6 && p.t > 0.06 && p.t < 0.82) tono = o.nervioTono ?? 5
      else if (luz) tono = p.s > 0.3 && p.s < 0.6 && p.t > 0.26 && p.t < 0.46 && ancho >= 4 ? 5 : 4
      else tono = p.s > 0.6 ? 2 : 3
      tono = Math.max(p.hueco ? 0 : 1, tono - capa)
      // `patron` (especies): bandas, manchas o bordes de otro color sobre el tono ya calculado
      const propio = o.patron ? o.patron(p, tono, borde, x, y, L) : null
      pon(P.l, x, y, propio || (punta && p.t > 0.88 ? punta[tono] : R[tono]))
    }
  }
  return [x1, y1]
}

// Tallo o rama: curva de 1 o 2 pixeles de grosor
function curva(P, x0, y0, cx, cy, x1, y1, o = {}) {
  const { grosor = 1, capa = 0 } = o
  const R = P.marchita && !o.rampa ? P.R.talloSeco : o.rampa || P.R.tallo
  const a = mec(P, x0, y0)
  const c = mec(P, cx, cy)
  const b = mec(P, x1, y1)
  const n = Math.ceil((Math.abs(x1 - x0) + Math.abs(y1 - y0) + Math.abs(cx - x0)) * 1.5) + 2
  const horizontal = Math.abs(x1 - x0) > Math.abs(y1 - y0)
  for (const [x, y] of muestrear(bez(a[0], a[1], c[0], c[1], b[0], b[1]), n)) {
    const px = Math.round(x)
    const py = Math.round(y)
    if (o.tope != null && py > o.tope) continue
    if (grosor === 1) {
      pon(P.l, px, py, R[Math.max(1, 2 - capa)])
    } else if (horizontal) {
      pon(P.l, px, py, R[3])
      pon(P.l, px, py + 1, R[1])
    } else {
      pon(P.l, px, py, R[3])
      pon(P.l, px + 1, py, R[1])
    }
  }
}

// Cilindro con extremos redondos y sombreado de volumen (cactus, troncos, tutor)
function cilindro(P, x0, y0, x1, y1, r0, r1, o = {}) {
  const { costillas = false, anillos = false, tope = LADO } = o
  const R = o.rampa || P.R.hoja
  const a = mec(P, x0, y0)
  const b = mec(P, x1, y1)
  const vx = b[0] - a[0]
  const vy = b[1] - a[1]
  const l2 = vx * vx + vy * vy || 1e-6
  const largo = Math.sqrt(l2)
  const rm = Math.max(r0, r1) + 1
  const dato = (x, y) => {
    const u = Math.max(0, Math.min(1, ((x - a[0]) * vx + (y - a[1]) * vy) / l2))
    const d = Math.hypot(x - a[0] - vx * u, y - a[1] - vy * u)
    const r = r0 + (r1 - r0) * u
    return y <= tope && d <= r + 0.15 ? { u, d, r } : null
  }
  for (let y = Math.floor(Math.min(a[1], b[1]) - rm); y <= Math.ceil(Math.max(a[1], b[1]) + rm); y++) {
    for (let x = Math.floor(Math.min(a[0], b[0]) - rm); x <= Math.ceil(Math.max(a[0], b[0]) + rm); x++) {
      const p = dato(x, y)
      if (!p) continue
      const lado = vx * (y - a[1]) - vy * (x - a[0]) >= 0 ? 1 : -1
      const luz = ((-vy / largo) * LUZ[0] + (vx / largo) * LUZ[1]) * lado > 0
      const s = Math.min(1, p.d / p.r)
      const mm = luz ? s : -s
      const borde = !dato(x - 1, y) || !dato(x + 1, y) || !dato(x, y - 1) || (y < tope && !dato(x, y + 1))
      let tono
      if (borde) tono = luz ? 1 : 0
      else tono = mm > 0.82 ? 3 : mm > 0.56 ? 4 : mm > 0.38 ? 5 : mm > 0.12 ? 4 : mm > -0.3 ? 3 : mm > -0.7 ? 2 : 1
      const lateral = Math.round(s * p.r * lado)
      const eje = Math.round(p.u * largo)
      let color = R[tono]
      if (!borde) {
        if (costillas && ((lateral % 3) + 3) % 3 === 1) {
          color = eje % 4 === 1 && o.espinas ? o.espinas : R[Math.max(1, tono - 1)]
        }
        if (anillos && eje % 3 === 0) color = R[Math.max(1, tono - 1)]
      }
      pon(P.l, x, y, color)
    }
  }
}

// Esfera sombreada (frutos, botones, copa de arbol)
function disco(P, cx, cy, r, R, o = {}) {
  const [x0, y0] = o.fijo ? [cx, cy] : mec(P, cx, cy)
  const dentro = (x, y) => (x - x0) ** 2 + (y - y0) ** 2 <= r * r
  for (let y = Math.floor(y0 - r); y <= Math.ceil(y0 + r); y++) {
    for (let x = Math.floor(x0 - r); x <= Math.ceil(x0 + r); x++) {
      if (!dentro(x, y) || (o.tope != null && y > o.tope)) continue
      const luz = -((x - x0) * 0.6 + (y - y0) * 0.75) / r
      const borde = !dentro(x - 1, y) || !dentro(x + 1, y) || !dentro(x, y - 1) || !dentro(x, y + 1)
      let tono = luz > 0.5 ? 5 : luz > 0.15 ? 4 : luz > -0.3 ? 3 : luz > -0.62 ? 2 : 1
      if (borde && o.borde !== false) tono = luz > 0 ? Math.min(tono, 2) : 0
      pon(P.l, x, y, R[Math.max(0, tono - (o.capa || 0))])
    }
  }
}

function flor(P, x, y) {
  const [cx, cy] = mec(P, x, y)
  const R = P.R.flor
  for (let i = 0; i < 5; i++) {
    const a = ((-90 + i * 72) * Math.PI) / 180
    const px = cx + Math.cos(a) * 2.1
    const py = cy + Math.sin(a) * 2.1
    for (let yy = Math.floor(py - 1.6); yy <= Math.ceil(py + 1.6); yy++) {
      for (let xx = Math.floor(px - 1.6); xx <= Math.ceil(px + 1.6); xx++) {
        if ((xx - px) ** 2 + (yy - py) ** 2 > 2.3) continue
        const luz = -((xx - cx) * 0.6 + (yy - cy) * 0.75)
        pon(P.l, xx, yy, R[luz > 1.4 ? 5 : luz > -0.4 ? 4 : luz > -1.8 ? 3 : 2])
      }
    }
  }
  const ox = Math.round(cx)
  const oy = Math.round(cy)
  pon(P.l, ox, oy, P.R.centro[4]); pon(P.l, ox - 1, oy, P.R.centro[5])
  pon(P.l, ox, oy + 1, P.R.centro[2]); pon(P.l, ox - 1, oy + 1, P.R.centro[3])
}

function boton(P, x, y) {
  disco(P, x, y, 1.5, P.R.flor)
  const [cx, cy] = mec(P, x, y)
  pon(P.l, Math.round(cx), Math.round(cy + 2), P.R.hoja[2])
  pon(P.l, Math.round(cx - 1), Math.round(cy + 1), P.R.hoja[1])
}

function fruto(P, x, y, maduro) {
  disco(P, x, y, maduro ? 2.7 : 2.3, maduro ? P.R.fruto : P.R.verde)
  const [cx, cy] = mec(P, x, y)
  pon(P.l, Math.round(cx), Math.round(cy - (maduro ? 3 : 2)), P.R.hoja[1])
}

// ---------------------------------------------------------------------------------------
// Maceta
// ---------------------------------------------------------------------------------------

const TONO_MACETA = (u) => (u < 0.08 ? 2 : u < 0.2 ? 4 : u < 0.3 ? 5 : u < 0.44 ? 4 : u < 0.64 ? 3 : u < 0.84 ? 2 : 1)

function maceta(l, estilo) {
  const R = rampa(estilo.color)
  const A = rampa(estilo.acento || '#efe3c8')
  const T = rampa('#5b3a2a')
  // Tono segun la posicion horizontal, con tramado en los cambios de banda
  const tono = (x, y, x0, x1, extra = 0) => {
    const u = (x - x0) / (x1 - x0)
    const sig = TONO_MACETA(Math.min(1, u + 0.6 / (x1 - x0)))
    const base = (x + y) % 2 === 0 ? sig : TONO_MACETA(u)
    return Math.max(1, Math.min(5, base + extra))
  }
  const fila = (y, x0, x1, extra, rampaFila = R) => {
    for (let x = x0; x <= x1; x++) {
      const borde = x === x0 ? 1 : x === x1 ? 0 : null
      pon(l, x, y, rampaFila[borde ?? tono(x, y, x0, x1, extra)])
    }
  }
  // Borde trasero y tierra
  for (let x = 21; x <= 42; x++) pon(l, x, 45, R[1])
  for (const [y, x0, x1] of [[46, 19, 44], [47, 18, 45]]) {
    for (let x = x0; x <= x1; x++) {
      const dentro = x >= x0 + 2 && x <= x1 - 2
      const mota = (x * 7 + y * 13) % 5 === 0
      pon(l, x, y, dentro ? T[mota ? 3 : y === 46 ? 1 : 2] : R[x < CX ? 4 : 2])
    }
  }
  // Borde delantero, sombra bajo el borde y cuerpo
  fila(48, 18, 45, 1)
  fila(49, 18, 45, 1)
  fila(50, 18, 45, 0)
  fila(51, 20, 43, -2)
  for (let y = 52; y <= 61; y++) {
    const dentro = Math.floor((y - 52) / 3.4)
    const banda = estilo.banda && (y === 55 || y === 56)
    fila(y, 20 + dentro, 43 - dentro, y >= 60 ? -1 : 0, banda ? A : R)
  }
  for (let x = 23; x <= 40; x++) pon(l, x, 61, R[x > 36 ? 0 : 1])
}

function sombra(l) {
  for (const [y, x0, x1, alfa] of [[62, 19, 44, 70], [63, 23, 40, 38]]) {
    for (let x = x0; x <= x1; x++) if (!hay(l, x, y)) pon(l, x, y, [30, 22, 34], 0, alfa)
  }
}

// ---------------------------------------------------------------------------------------
// Plantas (e = etapa 1..5; devuelven los puntos donde van frutos o flores)
// ---------------------------------------------------------------------------------------

function semilla(P) {
  disco(P, CX - 1.5, SUELO - 1.4, 2.4, P.R.semilla, { fijo: true })
  pon(P.l, CX - 1, SUELO - 4, P.R.semilla[1])
  curva(P, CX, SUELO - 3, CX + 1, SUELO - 5, CX + 1.5, SUELO - 7, { rampa: P.R.brote })
  hoja(P, CX + 1.5, SUELO - 7, 42, 3.4, 1.6, { rampa: P.R.brote })
  return []
}

// Rama lateral del arbusto: hojas alternas y un penacho en la punta
function rama(P, x0, y0, ang, len, largo, ancho, puntos) {
  const rad = (ang * Math.PI) / 180
  const x1 = x0 + Math.sin(rad) * len
  const y1 = y0 - Math.cos(rad) * len
  const lado = Math.sign(ang)
  const en = (t) => [x0 + (x1 - x0) * t, y0 + (y1 - y0) * t]
  hoja(P, ...en(0.6), ang + lado * 34, largo, ancho, { capa: 1 })
  hoja(P, ...en(0.9), ang - lado * 40, largo, ancho, { capa: 1 })
  curva(P, x0, y0, (x0 + x1) / 2, (y0 + y1) / 2 - len * 0.1, x1, y1)
  hoja(P, ...en(0.45), ang + lado * 60, largo * 0.9, ancho)
  hoja(P, ...en(0.7), ang - lado * 52, largo * 0.85, ancho)
  hoja(P, x1, y1, ang + lado * 30, largo, ancho)
  hoja(P, x1, y1, ang - lado * 26, largo * 0.9, ancho)
  hoja(P, x1, y1, ang, largo * 0.7, ancho * 0.8, { rampa: P.R.brote })
  puntos.push([x1 + lado * 2, y1 + 4], [(x0 + x1) / 2 + lado, (y0 + y1) / 2 + 4])
}

function arbusto(P, e) {
  const alto = [0, 7, 14, 20, 24, 26][e]
  const largo = [0, 7, 9, 9.5, 10, 10.5][e]
  const ancho = [0, 2.6, 3.2, 3.5, 3.7, 3.9][e]
  const eje = bez(CX, SUELO, CX - 2, SUELO - alto * 0.5, CX + 0.5, SUELO - alto)
  const [tx, ty] = eje(1)
  const puntos = []
  const ramas = e <= 2 ? [] : e === 3 ? [[0.3, -52, 12], [0.44, 50, 12]] : [[0.22, -58, 15], [0.32, 56, 16], [0.54, -38, 12], [0.64, 40, 11]]
  if (e >= 2) {
    for (const f of [0.55, 0.85]) {
      const [x, y] = eje(f)
      hoja(P, x, y, -(34 + P.rng() * 16), largo, ancho, { capa: 1 })
      hoja(P, x, y, 36 + P.rng() * 16, largo, ancho, { capa: 1 })
    }
  }
  curva(P, CX, SUELO, CX - 2, SUELO - alto * 0.5, CX + 0.5, SUELO - alto, { grosor: e >= 3 ? 2 : 1 })
  for (let i = ramas.length - 1; i >= 0; i--) {
    const [f, ang, len] = ramas[i]
    const [x, y] = eje(f)
    rama(P, x, y, ang, len + (e === 5 ? 1 : 0), largo, ancho, puntos)
  }
  if (e === 2) {
    for (const [f, ang] of [[0.45, 78], [0.75, 62]]) {
      const [x, y] = eje(f)
      hoja(P, x, y, -ang, largo, ancho)
      hoja(P, x + 1, y - 1, ang, largo, ancho)
    }
  }
  if (e >= 2) {
    hoja(P, tx, ty + 2, -56, largo * 0.95, ancho)
    hoja(P, tx, ty + 2, 54, largo * 0.95, ancho)
  }
  hoja(P, tx, ty, e === 1 ? -62 : -22, largo * 0.8, ancho * 0.85, e === 1 ? {} : { rampa: P.R.brote })
  hoja(P, tx, ty, e === 1 ? 60 : 20, largo * 0.8, ancho * 0.85, e === 1 ? {} : { rampa: P.R.brote })
  puntos.push([tx + 3, ty + 5])
  return puntos.slice(0, 7)
}

const MONSTERA = [
  null,
  [[-3, -7, -50, 7.5, 3.8, 0, 0], [3, -10, 40, 8, 4, 0, 0]],
  [[0, -22, 6, 10, 5, 1, 0], [-5, -12, -82, 11, 5.4, 0, 0], [5, -15, 70, 11.5, 5.6, 0, 0]],
  [[0, -29, 4, 13, 6.6, 1, 2], [-6, -13, -112, 14, 7, 0, 2], [6, -15, 108, 14.5, 7.2, 0, 2], [-4, -25, -52, 14, 7, 0, 3], [5, -27, 46, 13.5, 6.8, 0, 3]],
  [[0, -31, 4, 14, 7, 1, 3], [-11, -22, -78, 12, 6, 1, 2], [11, -23, 76, 12, 6, 1, 2], [-6, -13, -114, 15, 7.6, 0, 3, 1], [6, -15, 110, 15.5, 7.8, 0, 3, 1], [-4, -26, -50, 15, 7.5, 0, 3, 1], [5, -28, 44, 14.5, 7.3, 0, 3, 1], [-1, -9, -152, 8, 4.4, 0, 0]],
]
MONSTERA[5] = [...MONSTERA[4], [2, -11, 146, 8.5, 4.6, 0, 0]]

function monstera(P, e) {
  const hojas = MONSTERA[e]
  const peciolo = ([dx, dy, , , , capa]) =>
    curva(P, CX + dx * 0.15, SUELO, CX + dx * 0.3, SUELO + dy * 0.6, CX + dx, SUELO + dy, { capa })
  const pintar = ([dx, dy, ang, len, ancho, capa, cortes, agujeros]) =>
    hoja(P, CX + dx, SUELO + dy, ang, len, ancho, { perfil: 'corazon', capa, cortes, agujeros: Boolean(agujeros), curva: 0.08, nervio: ancho >= 5 })
  hojas.filter((h) => h[5] === 1).forEach((h) => { peciolo(h); pintar(h) })
  hojas.filter((h) => h[5] === 0).forEach(peciolo)
  if (e === 5) {
    // Hoja nueva aun enrollada
    curva(P, CX + 1, SUELO, CX + 3, SUELO - 12, CX + 2, SUELO - 22)
    hoja(P, CX + 2, SUELO - 22, 10, 11, 1.8, { perfil: 'lanza', rampa: P.R.brote, nervio: false })
  }
  hojas.filter((h) => h[5] === 0).forEach(pintar)
  return []
}

function roseta(P, x, y, s) {
  const o = { perfil: 'gorda', curva: 0.03, punta: P.marchita ? null : P.R.punta, marcado: true, nervio: false }
  for (const a of [-24, 24]) hoja(P, x, y - 3 * s, a, 15.5 * s, 4.2 * s, { ...o, capa: 1 })
  hoja(P, x, y - 3 * s, 0, 16.5 * s, 4.4 * s, { ...o, capa: 1 })
  for (const lado of [-1, 1]) hoja(P, x + lado * s, y - 1.5 * s, lado * 52, 15 * s, 4.8 * s, o)
  for (const lado of [-1, 1]) hoja(P, x + lado * 2 * s, y, lado * 82, 13.5 * s, 4.8 * s, o)
  for (const lado of [-1, 1]) hoja(P, x + lado * 1.5, y, lado * 30, 10.5 * s, 4.6 * s, o)
  hoja(P, x, y, 0, 7 * s, 4 * s, o)
}

function suculenta(P, e, ciclo) {
  const florece = ciclo !== 'follaje' && e >= 4
  const s = florece ? 1.02 : [0, 0.42, 0.7, 1, 1.08, 1.12][e]
  if (florece) {
    curva(P, CX, SUELO - 8, CX + 3, SUELO - 22, CX + 7, SUELO - 30, { rampa: P.R.punta })
    curva(P, CX + 3.5, SUELO - 22, CX + 8, SUELO - 24, CX + 10, SUELO - 26, { rampa: P.R.punta })
    curva(P, CX + 2.5, SUELO - 18, CX - 1, SUELO - 22, CX - 3, SUELO - 24, { rampa: P.R.punta })
  } else if (e >= 4) {
    roseta(P, 23, SUELO, 0.36)
    if (e >= 5) roseta(P, 41.5, SUELO, 0.38)
  }
  roseta(P, CX, SUELO, s)
  return florece ? [[CX + 7, SUELO - 32], [CX + 11, SUELO - 27], [CX - 4, SUELO - 25]] : []
}

const ESPINA = [244, 236, 208]

function cactus(P, e, ciclo) {
  const h = [0, 5, 12, 20, 23, 25][e]
  const r = [0, 3.4, 4.6, 5.8, 6.2, 6.4][e]
  const o = { costillas: true, espinas: P.marchita ? null : ESPINA, tope: SUELO }
  const puntos = [[CX, SUELO - h - r - 1]]
  if (e >= 3) {
    const y = SUELO - h * 0.42
    const alto = e >= 4 ? 9 : 6
    cilindro(P, CX - r + 1, y, CX - r - 4.5, y, 2.4, 2.4, o)
    cilindro(P, CX - r - 4.5, y, CX - r - 4.5, y - alto, 2.6, 2.4, o)
    puntos.push([CX - r - 4.5, y - alto - 4])
  }
  if (e >= 4) {
    const y = SUELO - h * 0.62
    const alto = e >= 5 ? 8 : 6
    cilindro(P, CX + r - 1, y, CX + r + 4, y, 2.2, 2.2, o)
    cilindro(P, CX + r + 4, y, CX + r + 4, y - alto, 2.4, 2.2, o)
    puntos.push([CX + r + 4, y - alto - 4])
  }
  cilindro(P, CX, SUELO, CX, SUELO - h, r, r * 0.94, o)
  if (ciclo === 'follaje' && e >= 5) cilindro(P, CX + 8, SUELO, CX + 8, SUELO - 3, 2.6, 2.6, o)
  return puntos
}

function helecho(P, e) {
  const n = [0, 3, 5, 7, 9, 11][e]
  const len = [0, 9, 15, 21, 24, 26][e]
  const ancho = [0, 2, 2.6, 3.3, 3.6, 3.8][e]
  const frondas = []
  for (let i = 0; i < n; i++) {
    const a = -88 + (176 * (i + 0.5)) / n + (P.rng() - 0.5) * 10
    frondas.push({ a, largo: len * (0.82 + 0.3 * Math.cos((a * Math.PI) / 180)) + P.rng() * 2, capa: i % 2 })
  }
  for (const capa of [1, 0]) {
    for (const f of frondas.filter((x) => x.capa === capa)) {
      hoja(P, CX + f.a / 30, SUELO, f.a, f.largo, ancho, { perfil: 'lanza', capa, dientes: 2, curva: 0.3, nervio: true, nervioTono: 2 })
    }
  }
  if (e >= 5 && !P.marchita) {
    // Fronda nueva enrollada
    curva(P, CX + 1, SUELO, CX + 3, SUELO - 5, CX + 2, SUELO - 11, { rampa: P.R.brote })
    const [x, y] = mec(P, CX + 2, SUELO - 11)
    for (const [dx, dy] of [[1, -1], [2, -2], [1, -3], [0, -2]]) pon(P.l, Math.round(x + dx), Math.round(y + dy), P.R.brote[4])
  }
  return []
}

function palmera(P, e) {
  const fr = { perfil: 'lanza', dientes: 2, curva: 0.34, nervio: true, nervioTono: 2 }
  if (e <= 2) {
    const hojas = e === 1 ? [[-16, 11], [18, 9]] : [[-46, 14], [-15, 17], [17, 16], [48, 13]]
    for (const [a, len] of hojas) hoja(P, CX, SUELO, a, len, e === 1 ? 2.4 : 3, e === 1 ? { perfil: 'lanza', curva: 0.2 } : fr)
    return []
  }
  const alto = [0, 0, 0, 10, 14, 17][e]
  const n = [0, 0, 0, 6, 7, 9][e]
  const len = [0, 0, 0, 18, 20, 21][e]
  const cy = SUELO - alto - 1
  const frondas = []
  for (let i = 0; i < n; i++) {
    frondas.push({ a: -116 + (232 * (i + 0.5)) / n + (P.rng() - 0.5) * 8, largo: len + P.rng() * 2, capa: i % 2 })
  }
  for (const f of frondas.filter((x) => x.capa === 1)) hoja(P, CX + 1, cy, f.a, f.largo, 4, { ...fr, capa: 1 })
  cilindro(P, CX, SUELO, CX + 1, SUELO - alto, 2.4, 1.9, { rampa: P.R.tronco, anillos: true, tope: SUELO })
  for (const f of frondas.filter((x) => x.capa === 0)) hoja(P, CX + 1, cy, f.a, f.largo, 4, { ...fr, capa: 0 })
  disco(P, CX + 1, cy, 2, P.R.tronco)
  return []
}

function copa(P, cx, cy, r, capa) {
  const n = Math.round(r * (capa ? 1.3 : 1.7))
  if (!capa) disco(P, cx, cy, r * 0.72, P.R.hoja, { borde: false, capa: 1 })
  for (let i = 0; i < n; i++) {
    const a = (i * 360) / n + P.rng() * 30
    const rad = (a * Math.PI) / 180
    const d = r * (capa ? 0.3 : 0.15)
    const ang = a > 180 ? a - 360 : a
    hoja(P, cx + Math.sin(rad) * d, cy - Math.cos(rad) * d, ang, r * 0.98, 2.7, { capa, nervio: false })
  }
}

function arbol(P, e) {
  const alto = [0, 7, 13, 17, 19, 20][e]
  const cima = SUELO - alto
  if (e === 1) {
    curva(P, CX, SUELO, CX - 1, SUELO - 4, CX + 1, cima, { rampa: P.R.tronco })
    hoja(P, CX + 1, cima, -44, 5.5, 2.5)
    hoja(P, CX + 1, cima, 40, 6, 2.6)
    return []
  }
  if (e === 2) {
    copa(P, CX + 1, cima - 2, 5.5, 1)
    curva(P, CX, SUELO, CX - 1, SUELO - 6, CX + 1, cima, { rampa: P.R.tronco, grosor: 2 })
    copa(P, CX + 1, cima - 2, 5.5, 0)
    return []
  }
  const mas = e >= 4 ? 1 : 0
  const copas = [[CX - 8, cima - 6, 6.5 + mas], [CX + 9, cima - 7, 6.5 + mas], [CX + 1, cima - 12, 7.5 + mas]]
  for (const [x, y, r] of copas) copa(P, x, y, r, 1)
  curva(P, CX, cima + 4, CX - 5, cima + 1, CX - 8, cima - 5, { rampa: P.R.tronco, grosor: 2 })
  curva(P, CX + 1, cima + 5, CX + 6, cima + 1, CX + 9, cima - 6, { rampa: P.R.tronco, grosor: 2 })
  cilindro(P, CX, SUELO, CX + 1, cima - 2, 2.3, 1.5, { rampa: P.R.tronco, tope: SUELO })
  for (const [x, y, r] of copas) copa(P, x, y, r, 0)
  if (e >= 4) copa(P, CX + 1, cima - 4, 5.5, 0)
  return [[CX - 11, cima - 4], [CX + 12, cima - 5], [CX - 2, cima - 15], [CX + 5, cima - 9], [CX - 5, cima - 8], [CX + 9, cima - 11]]
}

function trepadora(P, e) {
  const cor = { perfil: 'corazon', curva: 0.06 }
  if (e === 1) {
    curva(P, CX, SUELO, CX - 1, SUELO - 3, CX + 1, SUELO - 6)
    hoja(P, CX, SUELO - 4, 62, 5.5, 3, cor)
    hoja(P, CX + 1, SUELO - 6, -52, 6, 3.2, cor)
    return []
  }
  const alto = [0, 0, 15, 26, 32, 36][e]
  const n = [0, 0, 4, 7, 9, 11][e]
  cilindro(P, CX, SUELO, CX, SUELO - alto, 1.7, 1.6, { rampa: P.R.tutor, anillos: true, tope: SUELO })
  const nudos = []
  for (let i = 0; i < n; i++) {
    const f = (i + 0.5) / n
    const lado = i % 2 ? 1 : -1
    nudos.push({ x: CX + lado * 1.5, y: SUELO - 2 - f * (alto - 1), lado, len: 7.8 - 2.2 * f + P.rng() })
  }
  let [px, py] = [CX, SUELO]
  for (const nudo of nudos) {
    curva(P, px, py, (px + nudo.x) / 2 + nudo.lado * 2, (py + nudo.y) / 2, nudo.x, nudo.y)
    px = nudo.x
    py = nudo.y
  }
  // Ramas que cuelgan por fuera de la maceta
  const cuelga = (lado, caida) => {
    const fin = [CX + lado * 15, SUELO + caida]
    curva(P, CX + lado * 4, SUELO, CX + lado * 14, SUELO - 6, fin[0], fin[1])
    const camino = bez(CX + lado * 4, SUELO, CX + lado * 14, SUELO - 6, fin[0], fin[1])
    for (const t of [0.5, 0.78, 1]) {
      const [x, y] = camino(t)
      hoja(P, x, y, lado * (150 + P.rng() * 20), 5.6, 3, cor)
    }
  }
  if (e >= 3) cuelga(-1, e >= 4 ? 9 : 5)
  if (e >= 4) cuelga(1, e >= 5 ? 10 : 6)
  for (let i = nudos.length - 1; i >= 0; i--) {
    const nudo = nudos[i]
    hoja(P, nudo.x, nudo.y, nudo.lado * (74 + P.rng() * 30), nudo.len, nudo.len * 0.5, cor)
  }
  return []
}

// amp = balanceo del conjunto (px en la punta); aleteo = giro propio de cada hoja (grados)
const FORMAS = {
  arbusto: { dibujo: arbusto, amp: 1.5, aleteo: 5, maceta: { color: '#c7683f' } },
  arbol: { dibujo: arbol, amp: 0.9, aleteo: 6, maceta: { color: '#4c6c9c', banda: true } },
  helecho: { dibujo: helecho, amp: 1.2, aleteo: 7, maceta: { color: '#a67d58' } },
  suculenta: { dibujo: suculenta, amp: 0.25, aleteo: 1.2, maceta: { color: '#e4d6b8', banda: true, acento: '#c7683f' } },
  roseta: { dibujo: suculenta, amp: 0.25, aleteo: 1.2, maceta: { color: '#8fa3ad' } },
  cactus: { dibujo: cactus, amp: 0, aleteo: 0, maceta: { color: '#c7683f', banda: true } },
  monstera: { dibujo: monstera, amp: 1.1, aleteo: 3.5, maceta: { color: '#e9e5dc' } },
  trepadora: { dibujo: trepadora, amp: 0.6, aleteo: 5, maceta: { color: '#d7a23f' } },
  palmera: { dibujo: palmera, amp: 1.5, aleteo: 8, maceta: { color: '#5d6672' } },
}

// ---------------------------------------------------------------------------------------
// Especies con dibujo propio: plantas del Peru y de casa. La IA da la forma generica; si Django
// reconoce la especie por su nombre cientifico agrega `especie` y se usa uno de estos dibujos,
// cada uno con sus colores, su maceta y sus propias flores o frutos.
// ---------------------------------------------------------------------------------------

const SECADO = { marchita: ['#b0803a', 0.62], muerta: ['#6e6258', 0.92] }

// Rampa de un color propio de la especie que tambien se seca cuando la planta se marchita o muere
function tinte(P, color) {
  const s = SECADO[P.estado]
  return rampa(s ? mezclar(color, s[0], s[1]) : color)
}

// La misma rampa corrida `n` tonos hacia la luz (para tallos finos de 1 pixel mas claros)
const sube = (R, n) => R.map((_, i) => R[Math.min(5, i + n)])

// Pixel suelto que se mece con la planta
function pm(P, x, y, c) {
  const [a, b] = mec(P, x, y)
  pon(P.l, Math.round(a), Math.round(b), c)
}

// Rama que se va curvando: sale mirando a `a0` grados y termina mirando a `a1`. Devuelve los nudos.
function ramaArco(P, x0, y0, a0, a1, len, pasos, o = {}) {
  const nudos = []
  let x = x0
  let y = y0
  for (let i = 1; i <= pasos; i++) {
    const a = a0 + ((a1 - a0) * (i - 0.5)) / pasos
    const rad = (a * Math.PI) / 180
    const nx = x + Math.sin(rad) * (len / pasos)
    const ny = y - Math.cos(rad) * (len / pasos)
    curva(P, x, y, (x + nx) / 2, (y + ny) / 2, nx, ny, o)
    nudos.push([nx, ny, a])
    x = nx
    y = ny
  }
  return nudos
}

// Fronda pinnada: raquis curvo con foliolos a ambos lados que se achican hacia la punta
function fronda(P, x0, y0, a0, a1, len, o = {}) {
  const { pinna = 3.4, ancho = 1.4, angulo = 68, capa = 0, raquis = null, conPunta = true } = o
  const R = o.rampa || P.R.hoja
  const pasos = o.pasos || Math.max(3, Math.round(len / 2))
  const pts = []
  let x = x0
  let y = y0
  for (let i = 1; i <= pasos; i++) {
    const t = i / pasos
    const a = a0 + (a1 - a0) * t ** 1.3
    const rad = (a * Math.PI) / 180
    x += Math.sin(rad) * (len / pasos)
    y -= Math.cos(rad) * (len / pasos)
    pts.push([x, y, a, t])
  }
  let px = x0
  let py = y0
  for (const [nx, ny] of pts) {
    curva(P, px, py, (px + nx) / 2, (py + ny) / 2, nx, ny, { rampa: raquis, capa })
    px = nx
    py = ny
  }
  for (const [nx, ny, a, t] of pts) {
    const l = pinna * (1 - 0.55 * t ** 1.6) * (t < 0.15 ? 0.75 : 1)
    for (const lado of [-1, 1]) hoja(P, nx, ny, a + lado * angulo, l, ancho, { rampa: R, capa, nervio: false, curva: 0.2 })
  }
  if (conPunta) hoja(P, x, y, a1, pinna * 0.7, ancho, { rampa: R, capa, nervio: false })
  return pts
}

// Masa de follaje (elipse sombreada) detras de las hojas sueltas
function elipse(P, cx, cy, rx, ry, R, capa = 0) {
  const [x0, y0] = mec(P, cx, cy)
  const dentro = (x, y) => ((x - x0) / rx) ** 2 + ((y - y0) / ry) ** 2 <= 1
  for (let y = Math.floor(y0 - ry); y <= Math.ceil(y0 + ry); y++) {
    for (let x = Math.floor(x0 - rx); x <= Math.ceil(x0 + rx); x++) {
      if (!dentro(x, y)) continue
      const luz = -(((x - x0) / rx) * 0.6 + ((y - y0) / ry) * 0.75)
      const tono = luz > 0.45 ? 4 : luz > 0.05 ? 3 : luz > -0.45 ? 2 : 1
      pon(P.l, x, y, R[Math.max(1, tono - capa)])
    }
  }
}

// Panoja de granos o florcitas (quinua, quina, molle): conica, hacia arriba (hacia = -1) o colgando (1)
function panoja(P, x, y, alto, ancho, R, o = {}) {
  const { hacia = -1, ralo = false } = o
  for (let j = 0; j <= alto; j++) {
    const t = j / alto
    const w = ancho * (1 - t) ** 0.7 * Math.min(1, t * 3 + 0.35)
    const [cx, cy] = mec(P, x, y + hacia * j)
    const fy = Math.round(cy)
    for (let dx = -Math.ceil(w); dx <= Math.ceil(w); dx++) {
      if (Math.abs(dx) > w + 0.35) continue
      const fx = Math.round(cx) + dx
      const h = (((fx * 31 + fy * 17 + j * 7) % 11) + 11) % 11
      if ((ralo && h % 3 !== 0) || (Math.abs(dx) >= w - 0.6 && h % 4 === 0)) continue
      let tono = 3 + (dx < -w * 0.3 ? 1 : 0) - (dx > w * 0.35 ? 1 : 0) + (h === 0 ? 1 : 0) - (h === 5 ? 1 : 0)
      if (t > 0.85) tono += 1
      pon(P.l, fx, fy, R[Math.max(1, Math.min(5, tono))])
    }
  }
}

// --- Cantuta (Cantua buxifolia): flor nacional, ramas arqueadas con trompetas colgantes
function trompeta(P, x, y, abierta, desfase) {
  const [cx, cy] = mec(P, x, y)
  const X = Math.round(cx)
  const Y = Math.round(cy)
  const giro = Math.round(Math.sin(fase(P) + desfase) * 0.9)
  const R = abierta ? P.R.flor : P.R.punta
  pon(P.l, X, Y, P.R.hoja[2])
  pon(P.l, X + 1, Y, P.R.hoja[1])
  const largo = abierta ? 6 : 4
  for (let i = 1; i <= largo; i++) {
    const xx = X + (i > 3 ? giro : 0)
    pon(P.l, xx, Y + i, R[i < 3 ? 4 : 3])
    if (i >= 2) pon(P.l, xx + 1, Y + i, R[i < 3 ? 3 : 2])
  }
  if (abierta) {
    const xx = X + giro
    const yy = Y + largo + 1
    pon(P.l, xx - 1, yy, R[3]); pon(P.l, xx, yy, R[5]); pon(P.l, xx + 1, yy, R[3]); pon(P.l, xx + 2, yy, R[2])
    pon(P.l, xx - 1, yy + 1, R[2]); pon(P.l, xx, yy + 1, R[1]); pon(P.l, xx + 1, yy + 1, R[1]); pon(P.l, xx + 2, yy + 1, R[1])
    pon(P.l, xx, yy + 2, P.R.centro[4])
  }
}

function cantuta(P, e) {
  const Rt = tinte(P, '#7b5b3b')
  const tallos = [
    null,
    [[0, -6, -16, 10]],
    [[0, -4, -22, 16], [1, 12, 44, 12]],
    [[-1, -8, -46, 22], [1, 6, 44, 22], [0, -2, -8, 26]],
    [[-1, -8, -50, 24], [1, 6, 48, 24], [0, -2, -10, 29], [-2, -22, -76, 17], [2, 20, 74, 17]],
  ][Math.min(e, 4)]
  const flores = []
  for (let i = tallos.length - 1; i >= 0; i--) {
    const [dx, a0, a1, len] = tallos[i]
    const pasos = Math.max(3, Math.round(len / 4))
    const nudos = ramaArco(P, CX + dx, SUELO, a0, a1, len + (e === 5 ? 2 : 0), pasos, { rampa: Rt, grosor: len > 18 ? 2 : 1 })
    nudos.forEach(([x, y, a], j) => {
      const lado = j % 2 ? 1 : -1
      const largo = 3.2 + Math.min(e, 3) * 0.5
      hoja(P, x, y, a + lado * 62, largo, 1.6, { nervio: false, capa: j % 2 })
      if (j >= pasos - 2) hoja(P, x, y, a - lado * 48, largo * 0.9, 1.5, { nervio: false })
      if (j >= pasos - 2 && j < pasos - 1) flores.push([x, y + 1, j])
    })
    const [x, y, a] = nudos[nudos.length - 1]
    hoja(P, x, y, a, 3.6, 1.6, { rampa: P.R.brote, nervio: false })
    flores.push([x, y + 1, 9])
  }
  if (e >= 4 && !P.marchita) {
    flores.slice(0, e === 5 ? 9 : 5).forEach(([x, y, j], i) => trompeta(P, x, y, e === 5, i * 1.7 + j))
  }
  return []
}

// --- Quina (Cinchona officinalis): arbol del escudo, hojas grandes de nervio rojo y paniculas rosadas
function quina(P, e) {
  const Rt = tinte(P, '#8b4a33')
  const Rn = tinte(P, '#b8433a')
  const patron = (p, tono, borde) => (!borde && p.d < 0.6 && p.t > 0.05 && p.t < 0.8 ? Rn[Math.min(4, tono)] : null)
  const hq = (x, y, a, len, ancho, capa = 0) => hoja(P, x, y, a, len, ancho, { capa, curva: 0.1, nervio: false, patron })
  if (e === 1) {
    curva(P, CX, SUELO, CX, SUELO - 4, CX + 0.5, SUELO - 8, { rampa: Rt })
    hq(CX + 0.5, SUELO - 8, -58, 7, 3.2)
    hq(CX + 0.5, SUELO - 8, 54, 7.5, 3.3)
    return []
  }
  if (e === 2) {
    curva(P, CX, SUELO, CX - 1, SUELO - 8, CX + 0.5, SUELO - 16, { rampa: Rt, grosor: 2 })
    hq(CX, SUELO - 8, -72, 8, 3.4, 1)
    hq(CX, SUELO - 9, 70, 8, 3.4, 1)
    hq(CX + 0.5, SUELO - 16, -34, 8, 3.5)
    hq(CX + 0.5, SUELO - 16, 32, 8.5, 3.6)
    return []
  }
  const alto = [0, 0, 0, 18, 21, 23][e]
  const cima = SUELO - alto
  const grupos = [[CX - 10, cima - 3], [CX + 11, cima - 4], [CX + 1, cima - 10]]
  if (e >= 4) grupos.push([CX - 5, cima - 12], [CX + 7, cima - 12])
  for (const [x, y] of grupos) for (const a of [-140, -60, 60, 140]) hq(x, y, a + (P.rng() - 0.5) * 16, 7, 3, 1)
  curva(P, CX, cima + 6, CX - 5, cima + 2, CX - 10, cima - 3, { rampa: Rt, grosor: 2 })
  curva(P, CX + 1, cima + 4, CX + 7, cima + 1, CX + 11, cima - 4, { rampa: Rt, grosor: 2 })
  curva(P, CX + 1, cima + 2, CX, cima - 4, CX + 1, cima - 10, { rampa: Rt, grosor: 2 })
  cilindro(P, CX, SUELO, CX + 1, cima + 3, 2.4, 1.6, { rampa: Rt, tope: SUELO, anillos: true })
  for (const [x, y] of grupos) for (const a of [-100, -30, 30, 100, 180]) hq(x, y, a + (P.rng() - 0.5) * 14, 7.5, 3.3)
  if (e >= 4 && !P.marchita) {
    const R = e === 5 ? P.R.flor : P.R.punta
    for (const [x, y] of grupos) panoja(P, x, y - 6, e === 5 ? 6 : 3, e === 5 ? 3 : 1.6, R, { ralo: e === 5 })
  }
  return []
}

// --- Puya de Raimondi (Puya raimondii): roseta gigante de hojas con espinas y la espiga de flores mas alta
function puya(P, e) {
  const s = [0, 0.45, 0.65, 0.85, 0.95, 1][e]
  const n = [0, 7, 11, 15, 17, 19][e]
  const espinas = { perfil: 'lanza', dientes: 1, curva: 0.04, nervio: false, marcado: true }
  if (e >= 3) {
    const Rs = tinte(P, '#9b7b4f')
    for (const lado of [-1, 1]) for (const a of [108, 124]) hoja(P, CX + lado * 2, SUELO - 1, lado * a, 13 * s, 1.8, { ...espinas, rampa: Rs, capa: 1 })
  }
  if (e >= 4) {
    const alta = e === 5
    cilindro(P, CX, SUELO - 6, CX, alta ? SUELO - 44 : SUELO - 27, alta ? 3.4 : 2.6, alta ? 1.9 : 2, {
      rampa: tinte(P, '#8f9a58'), costillas: true, espinas: P.marchita ? null : [239, 236, 206], tope: SUELO,
    })
    if (alta && !P.marchita) {
      const F = P.R.flor
      for (let y = SUELO - 42; y < SUELO - 10; y += 3) {
        const r = 1.9 + (3.4 - 1.9) * ((y - (SUELO - 44)) / 38)
        pm(P, CX - r - 0.5, y, F[(y % 2) ? 4 : 5])
        pm(P, CX + r + 0.5, y + 1, F[3])
      }
    }
  }
  const hojas = []
  for (let i = 0; i < n; i++) {
    const a = -96 + (192 * (i + 0.5)) / n + (P.rng() - 0.5) * 6
    hojas.push({ a, largo: (17 - (4 * Math.abs(a)) / 96) * s + P.rng() * 1.5, capa: i % 2 })
  }
  for (const capa of [1, 0]) {
    for (const f of hojas.filter((h) => h.capa === capa)) hoja(P, CX + f.a / 40, SUELO - 2 * s, f.a, f.largo, 2.3 * s + 0.4, { ...espinas, capa })
  }
  return []
}

// --- Orquidea wakanki (Masdevallia veitchiana): hojas erguidas y flores naranjas de tres colas
function florWakanki(P, x, y) {
  const [cx, cy] = mec(P, x, y)
  const X = Math.round(cx)
  const Y = Math.round(cy)
  const R = P.R.flor
  const M = tinte(P, '#7a2152')
  for (let dx = -1; dx <= 1; dx++) pon(P.l, X + dx, Y - 1, R[dx < 0 ? 5 : 4])
  for (let dx = -2; dx <= 2; dx++) pon(P.l, X + dx, Y, R[dx === -1 ? 5 : dx === 2 ? 2 : 4])
  for (let dx = -2; dx <= 2; dx++) pon(P.l, X + dx, Y + 1, R[dx < 0 ? 3 : 2])
  for (let dx = -1; dx <= 1; dx++) pon(P.l, X + dx, Y + 2, R[2])
  pon(P.l, X, Y, M[3]); pon(P.l, X + 1, Y + 1, M[2]); pon(P.l, X - 1, Y + 1, M[3]); pon(P.l, X, Y + 1, M[1])
  const colas = [[[0, -2], [0, -3], [0, -4]], [[-3, 2], [-4, 3], [-5, 4]], [[3, 2], [4, 3], [5, 4]]]
  for (const cola of colas) cola.forEach(([dx, dy], i) => pon(P.l, X + dx, Y + dy, i < 2 ? R[3 - i] : M[2]))
}

function wakanki(P, e) {
  const n = [0, 2, 3, 5, 6, 7][e]
  const s = [0, 0.5, 0.7, 0.9, 1, 1][e]
  for (let i = 0; i < n; i++) {
    const a = -26 + (52 * (i + 0.5)) / n + (P.rng() - 0.5) * 6
    const largo = (14 + 5 * Math.cos((a * Math.PI) / 90)) * s + P.rng()
    hoja(P, CX + a / 12, SUELO, a, largo, 2.1 * s + 0.5, { perfil: 'lanza', curva: 0.14, capa: i % 2, nervio: false })
  }
  if (e >= 4 && !P.marchita) {
    const tallos = e === 5 ? [[-1, -9, 28], [1, 10, 31], [0, 1, 34]] : [[-1, -7, 22], [1, 8, 24]]
    for (const [dx, ex, ey] of tallos) {
      curva(P, CX + dx, SUELO - 2, CX + dx * 3, SUELO - ey * 0.7, CX + ex, SUELO - ey)
      if (e === 5) florWakanki(P, CX + ex, SUELO - ey + 3)
      else disco(P, CX + ex, SUELO - ey + 1, 1.5, P.R.punta)
    }
  }
  return []
}

// --- Huarango (Prosopis limensis): arbol del desierto, tronco torcido, copa plana de hojitas y vainas
function huarango(P, e) {
  const Rt = tinte(P, '#6b4a33')
  const pin = { pinna: 2.6, ancho: 1.1, angulo: 62 }
  if (e === 1) {
    curva(P, CX, SUELO, CX - 1, SUELO - 4, CX, SUELO - 7, { rampa: Rt })
    fronda(P, CX, SUELO - 7, -40, -62, 7, pin)
    fronda(P, CX, SUELO - 7, 40, 62, 7, pin)
    return []
  }
  if (e === 2) {
    curva(P, CX, SUELO, CX + 3, SUELO - 8, CX - 1, SUELO - 14, { rampa: Rt, grosor: 2 })
    for (const [a0, a1, len] of [[-62, -92, 10], [56, 86, 10], [-16, -32, 10], [20, 36, 9]]) fronda(P, CX - 1, SUELO - 14, a0, a1, len, pin)
    return []
  }
  const cima = SUELO - [0, 0, 0, 15, 17, 19][e]
  const ancho = [0, 0, 0, 16, 19, 21][e]
  elipse(P, CX, cima - 5, ancho, 5.5, P.R.hoja, 1)
  cilindro(P, CX - 1, SUELO, CX + 3, SUELO - 8, 3.2, 2.4, { rampa: Rt, tope: SUELO })
  cilindro(P, CX + 3, SUELO - 8, CX - 1, cima, 2.4, 1.8, { rampa: Rt })
  curva(P, CX - 1, cima + 2, CX - 8, cima, CX - ancho + 4, cima - 3, { rampa: Rt, grosor: 2 })
  curva(P, CX, cima + 1, CX + 8, cima - 1, CX + ancho - 3, cima - 2, { rampa: Rt, grosor: 2 })
  const n = 26 + e * 5
  for (let i = 0; i < n; i++) {
    const x = CX + (P.rng() * 2 - 1) * (ancho - 1)
    const y = cima - 5 + (P.rng() * 2 - 1) * 4.5 - 1.5
    hoja(P, x, y, (x - CX) * 3 + (P.rng() - 0.5) * 50, 3.2, 1.2, { nervio: false, capa: P.rng() < 0.4 ? 1 : 0 })
  }
  if (e >= 4 && !P.marchita) {
    for (let i = 0; i < 7; i++) {
      const x = CX - ancho + 5 + (i * (2 * ancho - 10)) / 6
      const y = cima + 0.5 - Math.abs(x - CX) * 0.08
      if (e === 4) {
        for (let j = 0; j < 4; j++) pm(P, x, y + j, P.R.flor[j < 2 ? 4 : 3])
      } else {
        const lado = i % 2 ? 1 : -1
        curva(P, x, y, x + lado * 3, y + 3, x + lado * 2, y + 7, { rampa: P.R.fruto, grosor: 2 })
      }
    }
  }
  return []
}

// --- Ichu (Jarava ichu): mata de paja de la puna, hojas finas doradas y plumas de semillas
function ichu(P, e) {
  const n = [0, 7, 12, 18, 24, 30][e]
  const alto = [0, 9, 15, 21, 25, 28][e]
  const Rp = tinte(P, '#d4b56a')
  for (let i = 0; i < n; i++) {
    const f = (i + 0.5) / n
    const lado = (f - 0.5) * 2
    const h = alto * (0.65 + 0.35 * Math.cos(lado * 1.2)) + P.rng() * 3
    const x1 = CX + lado * (10 + h * 0.55) + (P.rng() - 0.5) * 3
    const y1 = SUELO - h + Math.abs(lado) * h * 0.35
    const R = i % 3 === 0 ? Rp : P.R.hoja
    curva(P, CX + lado * 3, SUELO, CX + lado * 4, SUELO - h * 0.85, x1, y1, { rampa: sube(R, i % 2 ? 1 : 2) })
  }
  if (e >= 4) {
    const m = e === 4 ? 3 : 6
    for (let i = 0; i < m; i++) {
      const lado = ((i + 0.5) / m - 0.5) * 2
      const x1 = CX + lado * 14
      const y1 = SUELO - alto - 5 + Math.abs(lado) * 6
      curva(P, CX + lado * 2, SUELO, CX + lado * 3, SUELO - alto, x1, y1, { rampa: sube(Rp, 1) })
      for (let j = 0; j < 7; j++) pm(P, x1 + (j % 2 ? 1 : -1) * (1 + j * 0.3) + lado * j * 0.6, y1 + j, Rp[j % 3 ? 5 : 4])
    }
  }
  return []
}

// --- Quenua (Polylepis): arbolito de altura con corteza roja que se pela en laminas
function quenua(P, e) {
  const Rt = tinte(P, '#b4552f')
  const Rl = tinte(P, '#e6a77c')
  const mata = (cx, cy, r, capa) => {
    const n = Math.round(r * 2.2)
    for (let i = 0; i < n; i++) {
      const a = (i * 360) / n + P.rng() * 25
      const rad = (a * Math.PI) / 180
      hoja(P, cx + Math.sin(rad) * r * 0.35, cy - Math.cos(rad) * r * 0.35, a > 180 ? a - 360 : a, r * 0.75, 1.9, { capa, nervio: false, curva: 0.2 })
    }
  }
  if (e === 1) {
    curva(P, CX, SUELO, CX + 1, SUELO - 4, CX, SUELO - 8, { rampa: Rt })
    mata(CX, SUELO - 9, 4, 0)
    return []
  }
  if (e === 2) {
    mata(CX + 1, SUELO - 15, 5.5, 1)
    curva(P, CX, SUELO, CX - 3, SUELO - 8, CX + 1, SUELO - 14, { rampa: Rt, grosor: 2 })
    mata(CX + 1, SUELO - 15, 5.5, 0)
    mata(CX - 3, SUELO - 8, 3.5, 0)
    return []
  }
  const cima = SUELO - [0, 0, 0, 17, 19, 21][e]
  const grupos = [[CX - 9, cima + 1, 5.5], [CX + 9, cima, 6], [CX + 1, cima - 6, 6.5]]
  if (e >= 4) grupos.push([CX - 3, cima - 2, 5], [CX + 5, cima + 4, 4.5])
  for (const [x, y, r] of grupos) elipse(P, x, y, r * 0.95, r * 0.75, P.R.hoja, 1)
  for (const [x, y, r] of grupos) mata(x, y, r, 1)
  cilindro(P, CX - 2, SUELO, CX - 6, SUELO - 12, 2.2, 1.6, { rampa: Rt, anillos: true, tope: SUELO })
  cilindro(P, CX + 1, SUELO, CX + 6, SUELO - 14, 2.1, 1.5, { rampa: Rt, anillos: true, tope: SUELO })
  cilindro(P, CX, SUELO, CX + 1, cima, 2.6, 1.7, { rampa: Rt, anillos: true, tope: SUELO })
  curva(P, CX - 6, SUELO - 12, CX - 8, cima + 4, CX - 9, cima + 1, { rampa: Rt, grosor: 2 })
  curva(P, CX + 6, SUELO - 14, CX + 8, cima + 3, CX + 9, cima, { rampa: Rt, grosor: 2 })
  // Laminas de corteza que se pelan
  for (const [x, y] of [[CX - 1, SUELO - 3], [CX + 1, SUELO - 8], [CX - 4, SUELO - 9], [CX + 4, SUELO - 10], [CX, SUELO - 13]]) {
    pm(P, x, y, Rl[4])
    pm(P, x + 1, y, Rl[3])
  }
  for (const [x, y, r] of grupos) mata(x, y, r, 0)
  if (e === 5 && !P.marchita) for (const [x, y] of grupos) hoja(P, x, y - 3, 8, 3, 1.6, { rampa: P.R.brote, nervio: false })
  return []
}

// --- Lucuma (Pouteria lucuma): arbol de hojas largas en roseta y frutos verdes de pulpa naranja
function frutoLucuma(P, x, y, partida) {
  disco(P, x, y, 3.4, P.R.fruto)
  const [cx, cy] = mec(P, x, y)
  const X = Math.round(cx)
  const Y = Math.round(cy)
  pon(P.l, X, Y - 4, P.R.tallo[1])
  if (!partida) return
  const N = tinte(P, '#f0a030')
  for (let yy = Y - 2; yy <= Y + 2; yy++) {
    for (let xx = X; xx <= X + 2; xx++) {
      if ((xx - cx) ** 2 + (yy - cy) ** 2 > 4.6) continue
      pon(P.l, xx, yy, N[xx === X ? 5 : yy < Y ? 4 : 3])
    }
  }
  const S = tinte(P, '#5a3a22')
  pon(P.l, X + 1, Y, S[2])
  pon(P.l, X + 1, Y - 1, S[3])
}

function lucuma(P, e) {
  const Rt = tinte(P, '#6e5a48')
  const roseta = (x, y, r, capa) => {
    for (const a of [-150, -105, -60, -20, 20, 60, 105, 150]) hoja(P, x, y, a + (P.rng() - 0.5) * 10, r, 2.4, { perfil: 'lanza', capa, curva: 0.12, nervio: false })
  }
  if (e === 1) {
    curva(P, CX, SUELO, CX, SUELO - 4, CX + 0.5, SUELO - 8, { rampa: Rt })
    hoja(P, CX + 0.5, SUELO - 8, -42, 6.5, 2, { perfil: 'lanza', nervio: false })
    hoja(P, CX + 0.5, SUELO - 8, 38, 7, 2.1, { perfil: 'lanza', nervio: false })
    return []
  }
  if (e === 2) {
    curva(P, CX, SUELO, CX - 1, SUELO - 7, CX + 0.5, SUELO - 14, { rampa: Rt, grosor: 2 })
    roseta(CX + 0.5, SUELO - 14, 7, 0)
    return []
  }
  const cima = SUELO - [0, 0, 0, 17, 19, 21][e]
  const puntas = [[CX - 10, cima - 3], [CX + 11, cima - 4], [CX + 1, cima - 10]]
  if (e >= 4) puntas.push([CX - 5, cima - 12], [CX + 7, cima - 11])
  for (const [x, y] of puntas) roseta(x, y, 8, 1)
  cilindro(P, CX, SUELO, CX + 1, cima + 3, 2.4, 1.6, { rampa: Rt, tope: SUELO })
  for (const [x, y] of puntas) curva(P, CX + 0.5, cima + 4, (CX + x) / 2, cima + 2, x, y, { rampa: Rt, grosor: 2 })
  for (const [x, y] of puntas) roseta(x, y, 7.5, 0)
  if (e >= 4 && !P.marchita) {
    puntas.slice(0, 4).forEach(([x, y], i) => {
      if (e === 4) disco(P, x + (i % 2 ? 2 : -2), y + 4, 1.8, P.R.verde)
      else frutoLucuma(P, x + (i % 2 ? 2 : -2), y + 7, i === 1)
    })
  }
  return []
}

// --- Aguaymanto (Physalis peruviana): hojas acorazonadas, campanitas amarillas y farolitos de papel
function campana(P, x, y) {
  const [cx, cy] = mec(P, x, y)
  const X = Math.round(cx)
  const Y = Math.round(cy)
  const R = P.R.flor
  const M = tinte(P, '#6b4a1e')
  pon(P.l, X, Y, P.R.hoja[2])
  pon(P.l, X - 1, Y + 1, R[4]); pon(P.l, X, Y + 1, R[5]); pon(P.l, X + 1, Y + 1, R[3])
  ;[R[3], R[4], M[2], R[3], R[2]].forEach((c, i) => pon(P.l, X - 2 + i, Y + 2, c))
  ;[R[3], M[1], R[2], M[1], R[1]].forEach((c, i) => pon(P.l, X - 2 + i, Y + 3, c))
}

function farolito(P, x, y, abierto) {
  const [cx, cy] = mec(P, x, y)
  const X = Math.round(cx)
  const Y = Math.round(cy)
  const H = tinte(P, '#d8bf7e')
  const B = tinte(P, '#f29a1f')
  pon(P.l, X, Y, P.R.tallo[2])
  ;[1, 3, 5, 5, 5, 3, 1].forEach((w, i) => {
    const yy = Y + 1 + i
    for (let dx = -(w >> 1); dx <= w >> 1; dx++) {
      const borde = Math.abs(dx) === w >> 1 && w > 1
      let c = borde ? H[dx < 0 ? 2 : 1] : H[dx % 2 === 0 ? (dx < 0 ? 4 : 3) : 2]
      if (i === 0) c = H[3]
      if (abierto && i >= 2 && i <= 5 && Math.abs(dx) <= 1) c = B[dx < 0 ? 5 : dx === 0 ? (i < 4 ? 4 : 3) : 2]
      pon(P.l, X + dx, yy, c)
    }
  })
}

function aguaymanto(P, e) {
  const cor = { perfil: 'corazon', curva: 0.08, nervio: false }
  const alto = [0, 8, 14, 19, 22, 24][e]
  const eje = bez(CX, SUELO, CX + 2, SUELO - alto * 0.5, CX - 0.5, SUELO - alto)
  const ramas = e <= 1 ? [] : e === 2 ? [[0.5, -60, 9]] : [[0.3, -62, 13], [0.42, 58, 13], [0.66, -40, 10], [0.75, 44, 10]]
  const puntos = []
  curva(P, CX, SUELO, CX + 2, SUELO - alto * 0.5, CX - 0.5, SUELO - alto, { grosor: e >= 3 ? 2 : 1 })
  ramas.forEach(([f, ang, len], i) => {
    const [x0, y0] = eje(f)
    const nudos = ramaArco(P, x0, y0, ang, ang * 1.2, len, 3)
    nudos.forEach(([x, y, a], j) => {
      hoja(P, x, y, a + (j % 2 ? 50 : -50), 5.5, 3.1, { ...cor, capa: (i + j) % 2 })
      puntos.push([x + Math.sign(ang) * 1, y + 2])
    })
  })
  const [tx, ty] = eje(1)
  hoja(P, tx, ty, -40, e === 1 ? 5 : 6, e === 1 ? 2.8 : 3.3, cor)
  hoja(P, tx, ty, 36, e === 1 ? 5 : 6, e === 1 ? 2.8 : 3.3, cor)
  if (e >= 2) {
    const [mx, my] = eje(0.55)
    hoja(P, mx, my, -80, 6, 3.2, cor)
    hoja(P, mx, my, 78, 6, 3.2, cor)
  }
  if (e >= 4 && !P.marchita) {
    puntos.slice(0, 7).forEach(([x, y], i) => {
      if (e === 4) campana(P, x, y)
      else farolito(P, x, y, i % 3 === 1)
    })
  }
  return []
}

// --- Quinua (Chenopodium quinoa): tallo recto, hojas de pata de ganso y panoja de colores
function quinua(P, e) {
  const alto = [0, 9, 16, 24, 30, 34][e]
  const Rt = tinte(P, '#86803a')
  const eje = bez(CX, SUELO, CX - 1, SUELO - alto * 0.5, CX, SUELO - alto)
  const n = [0, 2, 4, 6, 8, 9][e]
  const hojas = []
  for (let i = 0; i < n; i++) {
    const f = 0.12 + (0.78 * i) / Math.max(1, n)
    const [x, y] = eje(f)
    const lado = i % 2 ? 1 : -1
    const largo = (8 - 3.5 * f) * (e === 1 ? 0.7 : 1)
    hojas.push([x, y, lado * (52 + f * 18), largo, i % 2])
  }
  for (const [x, y, a, l, c] of hojas.filter((h) => h[4] === 1)) hoja(P, x, y, a, l, l * 0.55, { dientes: 2, curva: 0.18, capa: 1, nervio: l > 5 })
  curva(P, CX, SUELO, CX - 1, SUELO - alto * 0.5, CX, SUELO - alto, { rampa: Rt, grosor: e >= 3 ? 2 : 1 })
  for (const [x, y, a, l, c] of hojas.filter((h) => h[4] === 0)) hoja(P, x, y, a, l, l * 0.55, { dientes: 2, curva: 0.18, nervio: l > 5 })
  if (e >= 3) {
    const R = e === 5 ? P.R.flor : e === 4 ? tinte(P, '#b9b84a') : tinte(P, '#8fae4a')
    panoja(P, CX, SUELO - alto + 2, [0, 0, 0, 5, 10, 14][e], [0, 0, 0, 2.2, 3.6, 4.6][e], R)
    if (e === 5) {
      const [x1, y1] = eje(0.72)
      const [x2, y2] = eje(0.62)
      panoja(P, x1 - 4, y1 - 1, 7, 2.2, R)
      panoja(P, x2 + 4, y2 - 1, 6, 2, R)
    }
  } else {
    const [tx, ty] = eje(1)
    hoja(P, tx, ty, -20, 4, 2, { rampa: P.R.brote, nervio: false })
    hoja(P, tx, ty, 22, 4, 2, { rampa: P.R.brote, nervio: false })
  }
  return []
}

// --- Chancapiedra (Phyllanthus niruri): hierba de ramitas con hojitas en dos filas y frutitos debajo
function chancapiedra(P, e) {
  const alto = [0, 8, 13, 18, 21, 23][e]
  const Rt = tinte(P, '#9a6a4a')
  const eje = bez(CX, SUELO, CX + 1, SUELO - alto * 0.5, CX, SUELO - alto)
  curva(P, CX, SUELO, CX + 1, SUELO - alto * 0.5, CX, SUELO - alto, { rampa: Rt })
  const n = [0, 2, 4, 6, 7, 8][e]
  const bajo = []
  for (let i = n - 1; i >= 0; i--) {
    const f = 0.25 + (0.68 * i) / Math.max(1, n)
    const [x, y] = eje(f)
    const lado = i % 2 ? 1 : -1
    const pts = fronda(P, x, y, lado * 66, lado * 96, 8.5 - 3 * f, { pinna: 2.2, ancho: 1, angulo: 78, pasos: 5, raquis: Rt, capa: i % 2 })
    for (const [px, py] of pts.slice(1)) bajo.push([px, py + 1.5])
  }
  const [tx, ty] = eje(1)
  hoja(P, tx, ty, -18, 3, 1.3, { rampa: P.R.brote, nervio: false })
  hoja(P, tx, ty, 18, 3, 1.3, { rampa: P.R.brote, nervio: false })
  if (e >= 4 && !P.marchita) {
    bajo.forEach(([x, y], i) => {
      if (i % 2) return
      if (e === 4) pm(P, x, y, P.R.flor[5])
      else {
        pm(P, x, y, P.R.verde[4])
        pm(P, x + 1, y, P.R.verde[3])
        pm(P, x, y + 1, P.R.verde[2])
      }
    })
  }
  return []
}

// --- Matico (Piper aduncum): tallos con nudos, hojas rugosas y espigas curvas como ganchos
function matico(P, e) {
  const Rt = tinte(P, '#6f7a3e')
  const Rs = P.R.flor
  const patron = (p, tono, borde, x, y, L) =>
    !borde && p.s > 0.22 && p.s < 0.9 && Math.round(p.t * L * 1.2 + p.s * 2) % 3 === 0 ? P.R.hoja[Math.max(1, tono - 1)] : null
  const tallos = [null, [[0, -4, 9]], [[0, -6, 15]], [[-1, -14, 20], [1, 16, 18]], [[-1, -16, 23], [1, 18, 21], [0, -2, 26]]][Math.min(e, 4)]
  for (let i = tallos.length - 1; i >= 0; i--) {
    const [dx, ang, len] = tallos[i]
    const pasos = Math.max(2, Math.round(len / 6))
    const nudos = ramaArco(P, CX + dx, SUELO, ang * 0.4, ang, len + (e === 5 ? 2 : 0), pasos, { rampa: Rt, grosor: 2 })
    nudos.forEach(([x, y, a], j) => {
      disco(P, x, y, 1.2, Rt)
      const lado = j % 2 ? 1 : -1
      const largo = Math.min(e, 3) * 2.6 + 3.5
      hoja(P, x, y, a + lado * 64, largo, largo * 0.3, { perfil: 'lanza', curva: 0.24, nervio: largo > 8, patron, capa: j % 2 })
      if (e >= 4 && !P.marchita && j < nudos.length - 1) {
        const l = e === 5 ? 8 : 5
        curva(P, x, y, x - lado * l * 0.7, y - l * 0.15, x - lado * l * 0.55, y - l, { rampa: Rs, grosor: 2 })
      }
    })
    const [x, y, a] = nudos[nudos.length - 1]
    hoja(P, x, y, a, 5, 1.6, { perfil: 'lanza', rampa: P.R.brote, nervio: false })
  }
  return []
}

// --- Molle (Schinus molle): arbol lloron de hojas colgantes y racimos de pimienta rosada
function bayas(P, x, y) {
  const R = P.R.fruto
  for (const [dx, dy] of [[0, 0], [-2, 2], [1, 2], [-1, 4], [2, 4], [0, 6]]) {
    pm(P, x + dx, y + dy, R[4])
    pm(P, x + dx + 1, y + dy, R[2])
    pm(P, x + dx, y + dy + 1, R[3])
    pm(P, x + dx + 1, y + dy + 1, R[1])
  }
}

function molle(P, e) {
  const Rt = tinte(P, '#6d5340')
  const pin = { pinna: 2.4, ancho: 1, angulo: 58 }
  if (e === 1) {
    curva(P, CX, SUELO, CX, SUELO - 4, CX, SUELO - 8, { rampa: Rt })
    fronda(P, CX, SUELO - 8, -50, -84, 7, pin)
    fronda(P, CX, SUELO - 8, 50, 84, 7, pin)
    return []
  }
  if (e === 2) {
    curva(P, CX, SUELO, CX - 2, SUELO - 7, CX, SUELO - 14, { rampa: Rt, grosor: 2 })
    for (const [a0, a1, len] of [[-70, -150, 12], [70, 150, 12], [-30, -110, 10], [30, 110, 10]]) fronda(P, CX, SUELO - 14, a0, a1, len, pin)
    return []
  }
  const cima = SUELO - [0, 0, 0, 19, 21, 23][e]
  cilindro(P, CX - 1, SUELO, CX + 2, cima + 3, 2.6, 1.7, { rampa: Rt, tope: SUELO })
  curva(P, CX + 2, cima + 4, CX - 6, cima - 4, CX - 12, cima - 3, { rampa: Rt, grosor: 2 })
  curva(P, CX + 2, cima + 4, CX + 9, cima - 4, CX + 13, cima - 2, { rampa: Rt, grosor: 2 })
  curva(P, CX + 2, cima + 4, CX + 1, cima - 4, CX, cima - 9, { rampa: Rt, grosor: 2 })
  const anclas = [[CX - 12, cima - 3, -1, 16], [CX + 13, cima - 2, 1, 16], [CX, cima - 9, -1, 13], [CX, cima - 9, 1, 13], [CX - 6, cima - 3, -1, 14], [CX + 7, cima - 3, 1, 13]]
  if (e >= 4) anclas.push([CX - 3, cima - 7, -1, 11], [CX + 4, cima - 7, 1, 11])
  anclas.forEach(([x, y, lado, len], i) => fronda(P, x, y, lado * 55, lado * 172, len + (e === 5 ? 1 : 0), { ...pin, capa: i % 2 }))
  if (e >= 4 && !P.marchita) {
    anclas.slice(0, 6).forEach(([x, y, lado, len]) => {
      const bx = x + lado * 4
      const by = y + len * 0.45
      if (e === 4) panoja(P, bx, by, 4, 1.4, P.R.flor, { hacia: 1, ralo: true })
      else bayas(P, bx, by)
    })
  }
  return []
}

// --- Lengua de suegra (Dracaena trifasciata): hojas espada con bandas claras y borde amarillo
function lenguaSuegra(P, e) {
  const Rb = tinte(P, '#d8c24a')
  const Rc = tinte(P, '#7aa060')
  const patron = (p, tono, borde, x, y, L) => {
    if (borde || p.s > 0.8) return Rb[Math.max(2, tono)]
    const banda = Math.floor((p.t * L) / 2.2 + Math.sin(p.s * 4 + p.t * 9) * 0.8)
    return banda % 3 === 0 ? Rc[tono] : null
  }
  const HOJAS = [
    null,
    [[-1, 9, -8, 0], [1, 7, 12, 0]],
    [[-3, 13, -14, 1], [3, 12, 16, 1], [0, 16, 2, 0]],
    [[-6, 17, -16, 1], [5, 16, 18, 1], [-2, 24, -5, 0], [2, 22, 7, 0], [0, 13, -1, 0]],
    [[-7, 19, -18, 1], [6, 18, 19, 1], [-3, 27, -6, 0], [3, 25, 8, 0], [0, 15, -1, 0], [-5, 12, -24, 0]],
    [[-7, 20, -18, 1], [6, 19, 19, 1], [-3, 30, -6, 0], [3, 27, 8, 0], [0, 17, -1, 0], [-5, 13, -24, 0], [1, 22, 3, 1]],
  ][e]
  const orden = [...HOJAS].sort((a, b) => b[3] - a[3])
  for (const [dx, len, ang, capa] of orden) {
    hoja(P, CX + dx, SUELO, ang, len, len > 15 ? 3.4 : 2.6, { perfil: 'gorda', curva: 0.04, nervio: false, patron, capa })
  }
  if (e === 5) {
    hoja(P, CX + 11, SUELO, 12, 8, 2.2, { perfil: 'gorda', curva: 0.04, nervio: false, patron })
    hoja(P, CX + 12, SUELO, 26, 6, 2, { perfil: 'gorda', curva: 0.04, nervio: false, patron })
  }
  return []
}

// --- Sabila (Aloe vera): roseta de hojas carnosas con manchas claras, dientes y vara de flores
function sabila(P, e) {
  const Rm = tinte(P, '#dfe9cf')
  const Rd = tinte(P, '#eef0c8')
  const patron = (p, tono, borde, x, y, L) => {
    if (borde) return tono >= 2 && Math.floor(p.t * L) % 4 === 0 && p.t > 0.15 && p.t < 0.85 ? Rd[3] : null
    if (p.t > 0.12 && p.t < 0.8 && p.s < 0.75 && (((x * 7 + y * 11) % 17) + 17) % 17 === 0) return Rm[tono >= 4 ? 4 : 3]
    return null
  }
  const s = [0, 0.45, 0.65, 0.85, 0.95, 1][e]
  if (e >= 4) {
    const tope = e === 5 ? SUELO - 41 : SUELO - 30
    const Rv = tinte(P, '#8fa07a')
    curva(P, CX + 1, SUELO - 6, CX + 3, (SUELO + tope) / 2, CX + 2, tope, { rampa: Rv, grosor: 2 })
    if (!P.marchita) {
      if (e === 4) disco(P, CX + 2, tope - 1, 1.8, P.R.punta)
      else {
        for (let j = 0; j < 6; j++) {
          const lado = j % 2 ? 1 : -1
          const y = tope + j * 1.7
          pm(P, CX + 2 + lado * 2, y, P.R.flor[4])
          pm(P, CX + 2 + lado * 2, y + 1, P.R.flor[3])
          pm(P, CX + 2 + lado * 2, y + 2, P.R.flor[2])
          pm(P, CX + 2 + lado, y, Rv[3])
        }
      }
    }
  }
  const angulos = [-64, 60, -44, 42, -25, 23, -9, 8, 0].slice(0, [0, 3, 5, 7, 8, 9][e])
  const hojas = angulos.map((a) => ({ a, capa: Math.abs(a) > 45 ? 1 : 0 }))
  for (const capa of [1, 0]) {
    for (const h of hojas.filter((x) => x.capa === capa)) {
      const largo = (20 - Math.abs(h.a) / 9) * s + 3
      hoja(P, CX + h.a / 22, SUELO - 1, h.a, largo, 3 * s + 0.8, { perfil: 'lanza', curva: 0.12, nervio: false, marcado: true, patron, capa })
    }
  }
  return []
}

// --- Helecho espada (Nephrolepis exaltata): frondas largas que se arquean y caen sobre la maceta
function helechoEspada(P, e) {
  const n = [0, 3, 6, 9, 12, 14][e]
  const len = [0, 9, 14, 19, 23, 26][e]
  const frondas = []
  for (let i = 0; i < n; i++) {
    const f = (i + 0.5) / n
    const a0 = -78 + 156 * f + (P.rng() - 0.5) * 8
    const lado = a0 < 0 ? -1 : 1
    frondas.push({ a0, a1: a0 + lado * (40 + Math.abs(a0) * 0.9), largo: len * (0.85 + 0.25 * Math.cos((a0 * Math.PI) / 180)) + P.rng() * 2, capa: i % 2 })
  }
  for (const capa of [1, 0]) {
    for (const f of frondas.filter((x) => x.capa === capa)) {
      fronda(P, CX + f.a0 / 26, SUELO - 1, f.a0, f.a1, f.largo, { pinna: e < 3 ? 2.7 : 3.6, ancho: 1.3, angulo: 72, capa })
    }
  }
  if (e >= 5 && !P.marchita) {
    curva(P, CX + 1, SUELO, CX + 3, SUELO - 5, CX + 2, SUELO - 11, { rampa: P.R.brote })
    const [x, y] = mec(P, CX + 2, SUELO - 11)
    for (const [dx, dy] of [[1, -1], [2, -2], [1, -3], [0, -2]]) pon(P.l, Math.round(x + dx), Math.round(y + dy), P.R.brote[4])
  }
  return []
}

// amp = balanceo del conjunto; aleteo = giro de cada hoja; hoja/flor/fruto = colores propios de la especie
const ESPECIES = {
  cantuta: { dibujo: cantuta, amp: 1.2, aleteo: 4, hoja: '#5b8f4a', flor: '#d81b60', maceta: { color: '#c7683f' } },
  quina: { dibujo: quina, amp: 0.8, aleteo: 4, hoja: '#3d7d3f', flor: '#f4a6c6', maceta: { color: '#4c6c9c', banda: true } },
  puya: { dibujo: puya, amp: 0.25, aleteo: 1, hoja: '#74958c', flor: '#efe8c2', maceta: { color: '#8f8a80', banda: true, acento: '#6b675f' } },
  wakanki: { dibujo: wakanki, amp: 0.7, aleteo: 3, hoja: '#3f7d47', flor: '#f2661c', maceta: { color: '#e9e5dc' } },
  huarango: { dibujo: huarango, amp: 0.7, aleteo: 5, hoja: '#7a9e40', flor: '#f2d23a', fruto: '#cfa54a', maceta: { color: '#d7a23f' } },
  ichu: { dibujo: ichu, amp: 2.2, aleteo: 0, hoja: '#a3a04a', maceta: { color: '#a67d58' } },
  quenua: { dibujo: quenua, amp: 0.7, aleteo: 4, hoja: '#3d6e3b', maceta: { color: '#5d6672' } },
  lucuma: { dibujo: lucuma, amp: 0.8, aleteo: 4, hoja: '#2f6e3c', fruto: '#d2c85a', maceta: { color: '#c7683f', banda: true } },
  aguaymanto: { dibujo: aguaymanto, amp: 1.3, aleteo: 5, hoja: '#5f9c4c', flor: '#f3cf3a', fruto: '#f29a1f', maceta: { color: '#e4d6b8', banda: true, acento: '#c7683f' } },
  quinua: { dibujo: quinua, amp: 1.4, aleteo: 4, hoja: '#6b9b3f', flor: '#c8365a', maceta: { color: '#c7683f' } },
  chancapiedra: { dibujo: chancapiedra, amp: 1.2, aleteo: 5, hoja: '#6fae55', flor: '#eef3d8', maceta: { color: '#a67d58' } },
  matico: { dibujo: matico, amp: 1.1, aleteo: 4, hoja: '#4d8240', flor: '#e8dfa6', maceta: { color: '#4c6c9c' } },
  molle: { dibujo: molle, amp: 1, aleteo: 6, hoja: '#709f48', flor: '#f1e9c4', fruto: '#e0506b', maceta: { color: '#d7a23f', banda: true } },
  lengua_suegra: { dibujo: lenguaSuegra, amp: 0.15, aleteo: 0.6, hoja: '#2f5f3b', maceta: { color: '#e9e5dc', banda: true, acento: '#2f5f3b' } },
  sabila: { dibujo: sabila, amp: 0.2, aleteo: 1.2, hoja: '#7ea58c', flor: '#f2b83a', maceta: { color: '#8fa3ad' } },
  helecho_espada: { dibujo: helechoEspada, amp: 1.2, aleteo: 6, hoja: '#4f9b40', maceta: { color: '#a67d58' } },
}

export const ESPECIES_PIXEL = Object.keys(ESPECIES)

// ---------------------------------------------------------------------------------------
// Fotogramas
// ---------------------------------------------------------------------------------------

export const ETAPA_MARCHITA = 6

// Estados que cambian el dibujo sin cambiar la etapa: la planta se seca (marchita) o ya no tiene vida (muerta)
export const MARCHITA = 'marchita'
export const MUERTA = 'muerta'

function rampas(ap, estado) {
  const verde = ap.colorHoja
  const seco = estado === MUERTA ? mezclar(verde, '#6e6258', 0.95) : mezclar(verde, '#b0803a', 0.74)
  const marchita = Boolean(estado)
  return {
    hoja: rampa(marchita ? seco : verde, { hoja: estado !== MUERTA }),
    amarilla: rampa(estado === MUERTA ? seco : mezclar(verde, '#c2a83e', 0.55), { hoja: estado !== MUERTA }),
    brote: rampa(marchita ? seco : mezclar(verde, '#cfe86e', 0.45), { hoja: estado !== MUERTA }),
    tallo: rampa(estado === MUERTA ? '#5b5149' : mezclar(verde, '#5d6b24', 0.4), { hoja: estado !== MUERTA }),
    talloSeco: rampa(estado === MUERTA ? '#5b5149' : '#7a5a34'),
    punta: rampa(mezclar(verde, ap.colorFlor || '#e2637f', 0.5)),
    flor: rampa(ap.colorFlor || ap.colorFruto || '#f08ab0'),
    centro: rampa('#f2c230'),
    fruto: rampa(ap.colorFruto || ap.colorFlor || '#d9473b'),
    // Fruto sin madurar: verde lima claro, para que se distinga de las hojas
    verde: rampa(mezclar('#dbe96a', ap.colorFruto || '#d9473b', 0.12)),
    tronco: rampa(estado === MUERTA ? '#5e554d' : marchita ? '#7d6650' : '#8a5a3c'),
    tutor: rampa('#a47a52'),
    semilla: rampa('#c79a5e'),
  }
}

// Maceta con que se dibuja la planta: SIN_MACETA (la dibuja otro, como el invernadero), la comprada en la
// tienda (AZUL, ROSA... con su color, ver macetas.js) o, si no hay codigo, la propia de cada forma
export const SIN_MACETA = 'NINGUNA'

function estiloMaceta(forma, codigo) {
  if (!codigo) return forma.maceta
  return { ...forma.maceta, color: paletaDeMaceta(codigo).cuerpo }
}

function dibujar(ap, etapa, k, codigoMaceta, estado) {
  const especie = ap.especie ? ESPECIES[ap.especie] : null
  const forma = especie || FORMAS[ap.forma]
  // La especie trae sus propios colores (la IA solo aproxima los de la forma generica)
  const colores = especie ? { ...ap, colorHoja: especie.hoja, colorFlor: especie.flor || null, colorFruto: especie.fruto || null } : ap
  const ciclo = cicloDe(ap)
  // ETAPA_MARCHITA (6) es el formato antiguo: marchita con el tamano de la adulta
  if (etapa === ETAPA_MARCHITA) {
    etapa = 3
    estado = estado || MARCHITA
  }
  const marchita = Boolean(estado)
  const l = lienzo()
  if (codigoMaceta !== SIN_MACETA) maceta(l, estiloMaceta(forma, codigoMaceta))
  const P = {
    l, k, marchita, estado: estado || null,
    rng: azar(especie ? ap.especie.length * 7919 + 13 + etapa * 104729 : ap.forma.length * 7919 + etapa * 104729),
    amp: forma.amp, aleteo: forma.aleteo, caida: estado === MUERTA ? 5.5 : 3.5,
    R: rampas(colores, estado),
  }
  if (etapa === 0) {
    P.amp = 0.8
    P.aleteo = 9
    semilla(P)
  } else {
    const e = etapa
    const puntos = forma.dibujo(P, e, ciclo)
    // Las especies dibujan sus propias flores y frutos
    if (!especie && !marchita && e >= 4 && ciclo !== 'follaje') {
      for (const [x, y] of puntos) {
        if (ciclo === 'fruto') fruto(P, x, y, e === 5)
        else if (e === 5) flor(P, x, y)
        else boton(P, x, y)
      }
    }
  }
  contornear(l)
  sombra(l)
  return l.d
}

const cache = new Map()

// La maceta de esa planta, sin nada plantado (para la secuencia de digitalizar)
export function macetaVacia(apariencia, codigoMaceta = null) {
  const { forma, especie } = aparienciaDe(apariencia)
  const clave = `maceta|${forma}|${especie || ''}|${codigoMaceta || ''}`
  if (!cache.has(clave)) {
    const l = lienzo()
    maceta(l, estiloMaceta(especie ? ESPECIES[especie] : FORMAS[forma], codigoMaceta))
    contornear(l)
    sombra(l)
    cache.set(clave, l.d)
  }
  return cache.get(clave)
}

// Pixeles RGBA (64x64) del fotograma `k` de la planta en esa etapa (0..6), con la maceta indicada
export function fotograma(apariencia, etapa, k = 0, codigoMaceta = null, estado = null) {
  const ap = aparienciaDe(apariencia)
  const e = Math.max(0, Math.min(ETAPA_MARCHITA, etapa | 0))
  const clave = `${ap.forma}|${ap.especie || ''}|${ap.colorHoja}|${ap.colorFlor}|${ap.colorFruto}|${cicloDe(ap)}|${e}|${codigoMaceta || ''}|${estado || ''}`
  if (!cache.has(clave)) cache.set(clave, [])
  const cuadros = cache.get(clave)
  const i = ((k % FOTOGRAMAS) + FOTOGRAMAS) % FOTOGRAMAS
  if (!cuadros[i]) cuadros[i] = dibujar(ap, e, i, codigoMaceta, estado)
  return cuadros[i]
}
