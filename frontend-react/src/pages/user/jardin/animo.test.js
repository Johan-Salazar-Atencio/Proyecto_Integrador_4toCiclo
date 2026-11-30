import { test } from 'node:test'
import assert from 'node:assert/strict'
import { consejo } from './animo.js'
import { pistaDe, sinCupo } from './acciones.js'

const planta = (extra) => ({ name: 'Rosa', healthPercent: 80, humidityPercent: 80, lightPercent: 80, ...extra })

test('el consejo pide lo que mas falta y felicita si todo va bien', () => {
  assert.match(consejo(planta({ humidityPercent: 20 })), /riégala/)
  assert.match(consejo(planta({ lightPercent: 10 })), /luz/)
  assert.match(consejo(planta()), /excelente/)
})

test('una planta muerta no recibe consejos de riego: hay que revivirla', () => {
  const texto = consejo(planta({ fase: 'MUERTA', humidityPercent: 0, healthPercent: 0 }))
  assert.match(texto, /revívela/)
  assert.doesNotMatch(texto, /riégala/)
})

test('en recuperacion solo el abono la salva', () => {
  const texto = consejo(planta({ enRecuperacion: true, humidityPercent: 5 }))
  assert.match(texto, /abono/)
  assert.doesNotMatch(texto, /riégala/)
})

test('la pista del abono no promete +10% cuando esta en recuperacion', () => {
  assert.equal(pistaDe('ABONAR', planta()), '+10%')
  assert.equal(pistaDe('ABONAR', planta({ enRecuperacion: true })), 'Recupera')
  assert.equal(pistaDe('REGAR', planta({ enRecuperacion: true })), '+20%')
})

test('abonar muestra cuantas veces quedan hoy y se bloquea sin cupo', () => {
  assert.equal(pistaDe('ABONAR', planta({ abonosRestantes: 2 })), '+10% · quedan 2')
  assert.equal(pistaDe('ABONAR', planta({ abonosRestantes: 1, enRecuperacion: true })), 'Recupera · quedan 1')
  assert.equal(pistaDe('ABONAR', planta({ abonosRestantes: 0 })), 'Mañana más')
  assert.equal(sinCupo('ABONAR', planta({ abonosRestantes: 0 })), true)
  assert.equal(sinCupo('ABONAR', planta({ abonosRestantes: 1 })), false)
  assert.equal(sinCupo('REGAR', planta({ abonosRestantes: 0 })), false)
  // Un servidor viejo que no manda el cupo no bloquea nada
  assert.equal(sinCupo('ABONAR', planta()), false)
})
