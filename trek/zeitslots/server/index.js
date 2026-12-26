const { randomUUID } = require('node:crypto')
const { minutes, busyBlocks, freeTimes, sumPrices } = require('./times')
const { findPages, readPage } = require('./wikivoyage')

class BadInput extends Error {}

function reply(status, body) {
  return { status, headers: { 'content-type': 'application/json' }, body }
}

/** Every route goes through here: TREK checks that the user belongs to the trip before own data is touched. */
function tripRoute(method, path, handle) {
  return {
    method,
    path,
    auth: true,
    async handler(req, ctx) {
      const input = method === 'GET' ? req.query : req.body
      const tripId = Number(input && input.tripId)
      if (!Number.isInteger(tripId) || tripId < 1) return reply(400, { error: 'Reise fehlt' })
      try {
        if (!(await ctx.trips.getById(tripId))) return reply(404, { error: 'Reise nicht gefunden' })
      } catch {
        return reply(404, { error: 'Reise nicht gefunden' })
      }
      try {
        return reply(200, await handle(ctx, tripId, input))
      } catch (error) {
        // TREK drops the body of error responses, so the page would only see "status code 400".
        if (error instanceof BadInput) return reply(200, { error: error.message })
        throw error
      }
    },
  }
}

function text(value, max, label) {
  if (value === undefined || value === null || value === '') return null
  if (typeof value !== 'string' || value.length > max) throw new BadInput(`${label} ist ungültig`)
  return value.trim() || null
}

function link(value, label) {
  const url = text(value, 1000, label)
  if (url && !/^https?:\/\//.test(url)) throw new BadInput(`${label} ist kein Weblink`)
  return url
}

function readSlot(input) {
  const start = minutes(input.start)
  const end = minutes(input.end)
  const title = text(input.title, 200, 'Titel')
  if (!title) throw new BadInput('Titel fehlt')
  if (start === null || end === null) throw new BadInput('Beginn und Ende fehlen')
  if (end <= start) throw new BadInput('Das Ende muss nach dem Beginn liegen')
  const price = input.price === null || input.price === undefined ? null : input.price
  if (price !== null && !(typeof price === 'number' && price >= 0 && price < 1e7)) throw new BadInput('Preis ist ungültig')
  const currency = text(input.currency, 3, 'Währung')
  if (price > 0 && !/^[A-Z]{3}$/.test(currency || '')) throw new BadInput('Währung fehlt, zum Beispiel USD oder EUR')
  return {
    start_min: start,
    end_min: end,
    title,
    price,
    currency: price > 0 ? currency : null,
    price_text: text(input.priceText, 1000, 'Preisangabe'),
    hours: text(input.hours, 1000, 'Öffnungszeit'),
    url: link(input.url, 'Website'),
    source: link(input.source, 'Quelle'),
    source_edited: text(input.edited, 10, 'Stand der Quelle'),
    queried_at: text(input.queriedAt, 30, 'Abfragedatum'),
  }
}

async function week(ctx, tripId) {
  const [days, reservations, slots] = await Promise.all([
    ctx.trips.getDays(tripId),
    ctx.trips.getReservations(tripId),
    ctx.db.query('SELECT * FROM slots WHERE trip_id = ? ORDER BY date, start_min', tripId),
  ])
  const bookings = reservations
    .filter((r) => r.status !== 'cancelled' && minutes((r.reservation_time || '').split('T')[1]) !== null)
    .map((r) => ({
      type: r.type,
      title: r.title,
      start: r.reservation_time,
      end: minutes((r.reservation_end_time || '').split('T')[1]) === null ? null : r.reservation_end_time,
    }))
  const dated = days.filter((day) => day.date).sort((a, b) => a.date.localeCompare(b.date))
  const result = dated.map((day, index) => {
    const planned = [
      ...(day.notes_items || []).map((note) => ({ start: minutes(note.time), end: null, text: note.text })),
      ...(day.assignments || []).map((assignment) => {
        const place = assignment.place || {}
        return {
          start: minutes(assignment.assignment_time || place.place_time),
          end: minutes(assignment.assignment_end_time || place.end_time),
          text: place.name || '',
        }
      }),
    ]
    const own = slots.filter((slot) => slot.date === day.date)
    const busy = planned.concat(own.map((slot) => ({ start: slot.start_min, end: slot.end_min, text: '' })))
    return {
      date: day.date,
      planned: planned.concat(
        bookings
          .filter((b) => b.start.startsWith(day.date) || (b.end && b.end.startsWith(day.date)))
          .map((b) => {
            const starts = b.start.startsWith(day.date)
            const ends = b.end && b.end.startsWith(day.date)
            return {
              start: minutes((starts ? b.start : b.end).split('T')[1]),
              end: starts && ends ? minutes(b.end.split('T')[1]) : null,
              text: starts ? b.title : `${b.title} (Ankunft)`,
            }
          }),
      ),
      slots: own,
      free: freeTimes(busyBlocks(day.date, busy, bookings, { isFirst: index === 0, isLast: index === dated.length - 1 })),
    }
  })
  const dates = new Set(dated.map((day) => day.date))
  return {
    days: result,
    outside: slots.filter((slot) => !dates.has(slot.date)), // left behind when the trip dates moved
    ...sumPrices(slots.filter((slot) => dates.has(slot.date))),
  }
}

async function saveSlot(ctx, tripId, input) {
  const slot = readSlot(input)
  const days = await ctx.trips.getDays(tripId)
  if (!days.some((day) => day.date && day.date === input.date)) throw new BadInput('Der Tag gehört nicht zur Reise')
  const row = { date: input.date, ...slot }
  const names = Object.keys(row)
  if (input.id) {
    await ctx.db.exec(
      `UPDATE slots SET ${names.map((name) => `${name} = ?`).join(', ')} WHERE id = ? AND trip_id = ?`,
      ...Object.values(row), String(input.id), tripId,
    )
  } else {
    await ctx.db.exec(
      `INSERT INTO slots (id, trip_id, ${names.join(', ')}) VALUES (?, ?, ${names.map(() => '?').join(', ')})`,
      randomUUID(), tripId, ...Object.values(row),
    )
  }
  return { ok: true }
}

const outside = (promise) => promise.catch((error) => {
  throw new BadInput(error.name === 'TimeoutError' ? 'Wikivoyage antwortet nicht' : error.message)
})

// Plain object: definePlugin() of trek-plugin-sdk only returns its argument.
module.exports = {
  async onLoad(ctx) {
    await ctx.db.migrate('001_slots', `CREATE TABLE slots (
      id TEXT PRIMARY KEY, trip_id INTEGER NOT NULL, date TEXT NOT NULL,
      start_min INTEGER NOT NULL, end_min INTEGER NOT NULL, title TEXT NOT NULL,
      price REAL, currency TEXT, price_text TEXT, hours TEXT, url TEXT,
      source TEXT, source_edited TEXT, queried_at TEXT)`)
    await ctx.db.migrate('002_rejected', `CREATE TABLE rejected (
      trip_id INTEGER NOT NULL, page TEXT NOT NULL, name TEXT NOT NULL, PRIMARY KEY (trip_id, page, name))`)
  },
  routes: [
    tripRoute('GET', '/week', week),
    tripRoute('POST', '/slots', saveSlot),
    tripRoute('POST', '/slots/delete', async (ctx, tripId, input) => {
      await ctx.db.exec('DELETE FROM slots WHERE id = ? AND trip_id = ?', String(input.id), tripId)
      return { ok: true }
    }),
    tripRoute('GET', '/pages', async (ctx, tripId, input) => {
      const search = text(input.q, 100, 'Suchwort')
      if (!search) throw new BadInput('Suchwort fehlt')
      return { pages: await outside(findPages(search)) }
    }),
    tripRoute('GET', '/listings', async (ctx, tripId, input) => {
      const title = text(input.page, 200, 'Seite')
      if (!title) throw new BadInput('Seite fehlt')
      const result = await outside(readPage(title))
      const rejected = await ctx.db.query('SELECT name FROM rejected WHERE trip_id = ? AND page = ?', tripId, result.page)
      const names = new Set(rejected.map((row) => row.name))
      return { ...result, listings: result.listings.filter((l) => !names.has(l.name)), rejected: names.size }
    }),
    tripRoute('POST', '/reject', async (ctx, tripId, input) => {
      const page = text(input.page, 200, 'Seite')
      const name = text(input.name, 500, 'Name')
      if (!page || !name) throw new BadInput('Vorschlag fehlt')
      await ctx.db.exec('INSERT INTO rejected (trip_id, page, name) VALUES (?, ?, ?) ON CONFLICT DO NOTHING', tripId, page, name)
      return { ok: true }
    }),
    tripRoute('POST', '/reject/undo', async (ctx, tripId, input) => {
      await ctx.db.exec('DELETE FROM rejected WHERE trip_id = ? AND page = ?', tripId, text(input.page, 200, 'Seite'))
      return { ok: true }
    }),
  ],
}
