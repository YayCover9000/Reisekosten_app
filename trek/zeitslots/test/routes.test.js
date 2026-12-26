// Runs the routes against a real SQLite database; only TREK itself and Wikivoyage are replaced.
const test = require('node:test')
const assert = require('node:assert/strict')
const { DatabaseSync } = require('node:sqlite')
const plugin = require('../server/index')

async function setup() {
  const db = new DatabaseSync(':memory:')
  const ctx = {
    db: {
      migrate: async (id, sql) => db.exec(sql),
      query: async (sql, ...args) => db.prepare(sql).all(...args),
      exec: async (sql, ...args) => db.prepare(sql).run(...args),
    },
    trips: {
      getById: async (id) => {
        if (id > 2) throw new Error('RESOURCE_FORBIDDEN')
        return { id }
      },
      getDays: async () => [{ date: '2030-05-02', notes_items: [], assignments: [] }],
      getReservations: async () => [],
    },
  }
  await plugin.onLoad(ctx)
  const call = (method, path, input) => plugin.routes
    .find((route) => route.method === method && route.path === path)
    .handler({ query: input, body: input }, ctx)
  return { call }
}

const slot = { tripId: 1, date: '2030-05-02', start: '10:00', end: '11:30', title: 'Turm', price: 25, currency: 'USD' }

test('a slot is created, changed and deleted, and the free times follow', async () => {
  const { call } = await setup()
  assert.equal((await call('POST', '/slots', slot)).status, 200)
  let { body } = await call('GET', '/week', { tripId: '1' })
  assert.deepEqual(body.days[0].free, [[540, 600], [690, 1320]])
  assert.deepEqual(body.sums, { USD: 25 })
  const { id } = body.days[0].slots[0]

  await call('POST', '/slots', { ...slot, id, price: null })
  ;({ body } = await call('GET', '/week', { tripId: '1' }))
  assert.equal(body.days[0].slots.length, 1)
  assert.deepEqual([body.sums, body.missing], [{}, 1])

  await call('POST', '/slots/delete', { tripId: 2, id }) // another trip must not reach it
  assert.equal((await call('GET', '/week', { tripId: '1' })).body.days[0].slots.length, 1)
  await call('POST', '/slots/delete', { tripId: 1, id })
  assert.equal((await call('GET', '/week', { tripId: '1' })).body.days[0].slots.length, 0)
})

test('foreign trips and bad input are refused on every route', async () => {
  const { call } = await setup()
  for (const { method, path, auth } of plugin.routes) {
    assert.equal(auth, true, path)
    assert.equal((await call(method, path, { ...slot, tripId: 3 })).status, 404, path)
  }
  const bad = [{ end: '10:00' }, { title: ' ' }, { date: '2030-06-01' }, { price: -1 }, { currency: '' }, { source: 'javascript:alert(1)' }]
  for (const change of bad) assert.ok((await call('POST', '/slots', { ...slot, ...change })).body.error, JSON.stringify(change))
  assert.equal((await call('GET', '/week', { tripId: '1' })).body.days.flatMap((d) => d.slots).length, 0)
})

test('rejected suggestions stay away until they are brought back', async (t) => {
  t.mock.method(globalThis, 'fetch', async () => Response.json({
    parse: { title: 'Testort', revid: 7, wikitext: '{{see | name=A | price=€5}} {{do | name=B}}' },
  }))
  const { call } = await setup()
  const names = async () => (await call('GET', '/listings', { tripId: '1', page: 'Testort' })).body.listings.map((l) => l.name)
  const { body } = await call('GET', '/listings', { tripId: '1', page: 'Testort' })
  assert.match(body.source, /^https:\/\/en\.wikivoyage\.org\/.*oldid=7$/)
  assert.ok(body.queriedAt)
  await call('POST', '/reject', { tripId: 1, page: 'Testort', name: 'A' })
  assert.deepEqual(await names(), ['B'])
  await call('POST', '/reject/undo', { tripId: 1, page: 'Testort' })
  assert.deepEqual(await names(), ['A', 'B'])
})

test('a Wikivoyage error reaches the user as text', async (t) => {
  t.mock.method(globalThis, 'fetch', async () => Response.json({ error: { info: 'too busy' } }))
  const { call } = await setup()
  const { status, body } = await call('GET', '/pages', { tripId: '1', q: 'x' })
  assert.equal(status, 200) // TREK drops the body of error responses
  assert.match(body.error, /too busy/)
})
