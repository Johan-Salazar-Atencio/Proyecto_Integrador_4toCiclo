// Iconos de cuidado en pixel art (16x16), dibujados por codigo y animados por fotogramas: gotas que caen (riego),
// sol con rayos que giran (luz), termometro que sube (clima), brote que crece (sustrato), hojas que se mecen (abono).
// Sin DOM: devuelve los pixeles [x, y, color] del fotograma `k`, asi se puede probar con `node --test`.
export const LADO_ICONO = 16
export const FOTOGRAMAS_ICONO = 8

const GOTA = ['...X...', '..XXX..', '.XXXXX.', 'XXXXXXX', 'XXXXXXX', 'XXXXXXX', '.XXXXX.', '..XXX..']
const HOJA = ['..XX', '.XXX', 'XXXX', 'XXX.', 'XX..']

// Pinta una mascara con relleno y contorno (lo que toca un pixel vacio por fuera es contorno)
function mascara(px, filas, ox, oy, relleno, borde) {
  const dentro = (x, y) => filas[y]?.[x] === 'X'
  filas.forEach((fila, y) => [...fila].forEach((c, x) => {
    if (c !== 'X') return
    const orilla = !dentro(x - 1, y) || !dentro(x + 1, y) || !dentro(x, y - 1) || !dentro(x, y + 1)
    px.push([ox + x, oy + y, orilla && borde ? borde : relleno])
  }))
}

function riego(k) {
  const px = []
  const bote = k % 4 < 2 ? 0 : 1
  mascara(px, GOTA, 4, 1 + bote, '#4aa3e8', '#1e4f8a')
  px.push([6, 4 + bote, '#bfe6ff'], [6, 5 + bote, '#bfe6ff'], [7, 4 + bote, '#e6f6ff'])
  // Dos gotitas que caen desfasadas y salpican abajo
  for (const [x, fase] of [[3, 0], [12, 4]]) {
    const t = (k + fase) % FOTOGRAMAS_ICONO
    if (t < 5) {
      px.push([x, 10 + t, '#4aa3e8'], [x, 9 + t, '#bfe6ff'])
    } else {
      px.push([x - 1, 15, '#7cc4f2'], [x + 1, 15, '#7cc4f2'], [x, 14, '#bfe6ff'])
    }
  }
  return px
}

function luz(k) {
  const px = []
  for (let y = 0; y < LADO_ICONO; y++) {
    for (let x = 0; x < LADO_ICONO; x++) {
      const d = Math.hypot(x - 7.5, y - 7.5)
      if (d <= 3.6) px.push([x, y, d > 2.8 ? '#f59e0b' : x + y < 13 ? '#fff1a8' : '#ffcc33'])
    }
  }
  // 8 rayos; en fotogramas alternos se alargan los rectos o los diagonales (parece que giran)
  const largo = k % 2 === 0
  const rectos = [[0, -1], [1, 0], [0, 1], [-1, 0]]
  const diagonales = [[1, -1], [1, 1], [-1, 1], [-1, -1]]
  for (const [dx, dy] of rectos) for (let i = 5; i <= (largo ? 7 : 6); i++) px.push([Math.round(7.5 + dx * i), Math.round(7.5 + dy * i), '#ffd866'])
  for (const [dx, dy] of diagonales) for (let i = 4; i <= (largo ? 4 : 5); i++) px.push([Math.round(7.5 + dx * i), Math.round(7.5 + dy * i), '#ffb020'])
  return px
}

function temperatura(k) {
  const px = []
  const nivel = 10 - Math.min(6, k) // el mercurio sube y vuelve a empezar
  for (let y = 1; y <= 11; y++) {
    px.push([6, y, '#64748b'], [9, y, '#64748b'])
    px.push([7, y, y >= nivel ? '#ef4444' : '#e2e8f0'], [8, y, y >= nivel ? '#f87171' : '#f1f5f9'])
  }
  px.push([7, 0, '#64748b'], [8, 0, '#64748b'])
  for (let y = 10; y < LADO_ICONO; y++) {
    for (let x = 4; x <= 11; x++) {
      const d = Math.hypot(x - 7.5, y - 12.5)
      if (d <= 3.1) px.push([x, y, d > 2.3 ? '#64748b' : x < 7 && y < 12 ? '#fca5a5' : '#ef4444'])
    }
  }
  for (const y of [3, 6, 9]) px.push([10, y, '#94a3b8'])
  return px
}

function sustrato(k) {
  const px = []
  for (let y = 12; y < LADO_ICONO; y++) {
    for (let x = 1; x < 15; x++) px.push([x, y, (x * 7 + y * 3) % 5 === 0 ? '#c79a5e' : y === 12 ? '#6b4428' : '#8a5a3c'])
  }
  const alto = 1 + Math.min(6, k) // el brote crece fotograma a fotograma
  for (let i = 0; i < alto; i++) px.push([8, 11 - i, '#4c8a2e'])
  const cima = 12 - alto
  if (alto >= 3) px.push([7, cima + 1, '#6cc04a'], [6, cima, '#6cc04a'], [5, cima, '#8fd16a'])
  if (alto >= 5) px.push([9, cima + 2, '#6cc04a'], [10, cima + 1, '#6cc04a'], [11, cima + 1, '#8fd16a'])
  if (alto >= 7) px.push([8, cima, '#a9e07c'])
  return px
}

function abono(k) {
  const px = []
  const vaiven = [0, 1, 1, 0, 0, -1, -1, 0][k % FOTOGRAMAS_ICONO]
  mascara(px, HOJA, 3 + vaiven, 4, '#4caf50', '#256b2a')
  mascara(px, HOJA.map((f) => [...f].reverse().join('')), 9 - vaiven, 6, '#7cb518', '#3f6212')
  for (let y = 9; y < 15; y++) px.push([8, y, '#5b3a2a'])
  // Destellos de nutrientes que aparecen y se apagan
  const brillos = [[2, 2], [13, 3], [12, 12], [3, 13]]
  const [bx, by] = brillos[k % brillos.length]
  px.push([bx, by, '#fff3b0'], [bx - 1, by, '#d9f59a'], [bx + 1, by, '#d9f59a'], [bx, by - 1, '#d9f59a'], [bx, by + 1, '#d9f59a'])
  return px
}

function otro(k) {
  const px = []
  const r = 2 + (k % 4 < 2 ? 1 : 2)
  for (let i = -r; i <= r; i++) px.push([8 + i, 8, '#a3e635'], [8, 8 + i, '#a3e635'])
  px.push([8, 8, '#ffffff'])
  return px
}

const DIBUJOS = { RIEGO: riego, LUZ: luz, TEMPERATURA: temperatura, SUSTRATO: sustrato, ABONO: abono, PODA: abono }

/** Pixeles [x, y, color] del fotograma `k` del icono de ese tipo de cuidado (dentro de 16x16). */
export function pixelesCuidado(tipo, k = 0) {
  const dibujo = DIBUJOS[tipo?.toUpperCase()] || otro
  const f = ((k % FOTOGRAMAS_ICONO) + FOTOGRAMAS_ICONO) % FOTOGRAMAS_ICONO
  return dibujo(f).filter(([x, y]) => x >= 0 && x < LADO_ICONO && y >= 0 && y < LADO_ICONO)
}
