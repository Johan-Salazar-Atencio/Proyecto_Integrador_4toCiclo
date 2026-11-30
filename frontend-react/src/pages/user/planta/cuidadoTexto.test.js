import { test } from 'node:test'
import assert from 'node:assert/strict'
import { datoRapido, pasosDe } from './cuidadoTexto.js'
import { FOTOGRAMAS_ICONO, LADO_ICONO, pixelesCuidado } from './cuidadoSprites.js'

test('parte el consejo en pasos por frase', () => {
  assert.deepEqual(
    pasosDe('Mantén el sustrato húmedo pero sin encharcar. Evita mojar las hojas y frutos directamente para prevenir hongos.'),
    ['Mantén el sustrato húmedo pero sin encharcar', 'Evita mojar las hojas y frutos directamente para prevenir hongos'],
  )
  assert.deepEqual(pasosDe('Una sola frase sin punto'), ['Una sola frase sin punto'])
  assert.deepEqual(pasosDe(''), [])
  // "6.0" no parte la frase
  assert.equal(pasosDe('pH de 6.0 a 6.8 ideal.').length, 1)
})

test('saca el dato rapido de los consejos de la ficha', () => {
  assert.equal(datoRapido('Requiere al menos 6 a 8 horas diarias de luz solar directa.'), '6 a 8 horas')
  assert.equal(datoRapido('Prefiere temperaturas entre 20 °C y 30 °C. Es muy sensible.'), '20 °C y 30 °C')
  assert.match(datoRapido('Con un pH ligeramente ácido a neutro (6.0 a 6.8).'), /^pH.*6\.0 a 6\.8$/)
  assert.equal(datoRapido('Regar cuando los primeros 2 cm del sustrato estén secos.'), '2 cm')
  assert.equal(datoRapido('Aplica fertilizante rico en fósforo y potasio.'), null)
})

test('cada icono de cuidado tiene pixeles dentro de 16x16 y se anima', () => {
  for (const tipo of ['RIEGO', 'LUZ', 'TEMPERATURA', 'SUSTRATO', 'ABONO', 'OTRO']) {
    const cuadros = Array.from({ length: FOTOGRAMAS_ICONO }, (_, k) => JSON.stringify(pixelesCuidado(tipo, k)))
    for (const c of cuadros) {
      const px = JSON.parse(c)
      assert.ok(px.length > 0, tipo)
      assert.ok(px.every(([x, y, color]) => x >= 0 && x < LADO_ICONO && y >= 0 && y < LADO_ICONO && /^#[0-9a-f]{6}$/i.test(color)), tipo)
    }
    assert.ok(new Set(cuadros).size > 1, `${tipo} cambia entre fotogramas`)
  }
})
