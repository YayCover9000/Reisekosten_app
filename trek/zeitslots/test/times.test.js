const test = require('node:test')
const assert = require('node:assert/strict')
const { busyBlocks, freeTimes, sumPrices } = require('../server/times')

const flights = [
  { type: 'flight', start: '2027-02-01T09:55', end: '2027-02-01T13:05' },
  { type: 'flight', start: '2027-02-07T18:00', end: '2027-02-08T07:55' },
]
const free = (date, entries = [], bookings = flights, position = {}) => freeTimes(busyBlocks(date, entries, bookings, position))

test('free times match the rules of wochenuebersicht.py', () => {
  assert.deepEqual(free('2027-02-01', [], flights, { isFirst: true }), [[905, 1320]])
  assert.deepEqual(free('2027-02-07', [{ start: 825, end: null, text: 'Los vom Hotel' }]), [[540, 825]])
  assert.deepEqual(free('2027-02-08', [], flights, { isLast: true }), [])
  assert.deepEqual(free('2027-02-04', [{ start: 840, end: null, text: 'A' }, { start: 1200, end: null, text: 'B' }]), [[540, 840], [960, 1200]])
})

test('own slots and entries with an end block exactly their time', () => {
  assert.deepEqual(free('2027-02-04', [{ start: 600, end: 690, text: 'Slot' }]), [[540, 600], [690, 1320]])
})

test('other bookings block their time, hotels do not', () => {
  const bookings = [
    { type: 'hotel', start: '2027-02-04T15:00', end: '2027-02-06T11:00' },
    { type: 'restaurant', start: '2027-02-04T19:00', end: null },
    { type: 'train', start: '2027-02-04T10:00', end: '2027-02-04T11:30' },
  ]
  assert.deepEqual(free('2027-02-04', [], bookings), [[540, 600], [690, 1140], [1260, 1320]])
})

test('missing prices are counted, not guessed', () => {
  const slots = [{ price: 10.1, currency: 'USD' }, { price: 20.2, currency: 'USD' }, { price: 0, currency: null }, { price: null }]
  assert.deepEqual(sumPrices(slots), { sums: { USD: 30.3 }, missing: 1 })
})
