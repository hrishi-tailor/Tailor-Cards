import assert from 'node:assert/strict'
import { test } from 'node:test'
import { conditionLabel, displayName, formatCad, inCategory, matchesSearch, productImages, soldListings } from '../src/catalog.ts'
import type { Product } from '../src/types.ts'

const product = (fields: Partial<Product>) =>
  ({ id: 1, name: 'Mewtwo', price: 60, stock: 1, status: 'AVAILABLE', ...fields }) as Product

test('each listing lands in exactly one shop category', () => {
  const cases: [Partial<Product>, string][] = [
    [{ condition: 'NM' }, 'singles'],
    [{ condition: 'NM', grading: 'RAW' }, 'singles'],
    [{ condition: 'NM', grading: 'PSA 9' }, 'slabs'],
    [{ name: 'Elite Trainer Box' }, 'sealed'],
  ]
  for (const [fields, expected] of cases) {
    const found = (['singles', 'slabs', 'sealed'] as const).filter((slug) => inCategory(product(fields), slug))
    assert.deepEqual(found, [expected], JSON.stringify(fields))
  }
})

test('the main picture comes first, then front and back photos, with no repeats or blanks', () => {
  assert.deepEqual(
    productImages(product({ imageUrl: '/images/12-front.jpg', photoUrls: ['/images/12-front.jpg', ' ', '/images/12-back.jpg'] })),
    ['/images/12-front.jpg', '/images/12-back.jpg'],
  )
  assert.deepEqual(productImages(product({ imageUrl: undefined })), [])
})

test('customers see the grade or a plain-words condition', () => {
  assert.equal(conditionLabel(product({ condition: 'NM' })), 'Near mint')
  assert.equal(conditionLabel(product({ condition: 'LIGHTLY_PLAYED' })), 'Lightly played')
  assert.equal(conditionLabel(product({ condition: 'NM', grading: 'PSA 9' })), 'PSA 9')
})

test('search looks at name, set and number', () => {
  const card = product({ set: 'Black Bolt', cardNumber: '106/086' })
  assert.ok(['mewtwo', ' BLACK bolt', '106', ''].every((q) => matchesSearch(card, q)))
  assert.ok(!matchesSearch(card, 'pikachu'))
})

test('sold listings are shown best first, and prices are in Canadian dollars', () => {
  const sold = soldListings([product({ id: 1, status: 'SOLD', price: 5 }), product({ id: 2 }), product({ id: 3, status: 'SOLD', price: 9 })])
  assert.deepEqual(sold.map((p) => p.id), [3, 1])
  assert.match(formatCad(1234.5), /1,234\.50 CAD$/)
  assert.equal(formatCad(null), '—')
  assert.equal(displayName(product({ name: '[DEMO] Mew' })), 'Mew')
})
