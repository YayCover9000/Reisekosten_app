// Free times of a day. Same rules as ../../wochenuebersicht.py, plus own slots and real end times.
const DAY_START = 9 * 60
const DAY_END = 22 * 60
const ENTRY_MINUTES = 120 // assumed length of a timed entry without an end
const MIN_FREE = 60
// Minutes blocked before departure and after arrival. Other bookings only block their own time.
const TRAVEL = { flight: [240, 120], train: [0, 0], bus: [0, 0], ferry: [0, 0], cruise: [0, 0] }
const NOT_BUSY = ['hotel', 'car'] // these span days without filling them
const LEAVING = /^Los(fahren|gehen)?\b/

function minutes(clock) {
  const match = /^([01]\d|2[0-3]):([0-5]\d)/.exec(clock || '')
  return match ? Number(match[1]) * 60 + Number(match[2]) : null
}

function travelBlock(date, booking, leaving, isFirst, isLast) {
  const [startDate, startClock] = booking.start.split('T')
  const [endDate, endClock] = booking.end.split('T')
  if (date < startDate || date > endDate) return null
  const [before, after] = TRAVEL[booking.type]
  let from = DAY_START
  if (date === startDate && !(isFirst && startDate === endDate)) {
    const departure = minutes(startClock)
    const notes = leaving.filter((time) => time <= departure)
    from = notes.length ? Math.min(...notes) : departure - before
  }
  // Arriving on the last day means being home again.
  const home = isLast && !isFirst
  const to = date === endDate && !home ? minutes(endClock) + after : DAY_END
  return [from, to]
}

/** entries: [{start, end, text}] in minutes; bookings: [{type, start, end}] as ISO strings. */
function busyBlocks(date, entries, bookings, { isFirst = false, isLast = false } = {}) {
  const leaving = entries.filter((e) => e.start !== null && LEAVING.test(e.text)).map((e) => e.start)
  const blocks = []
  for (const booking of bookings) {
    if (TRAVEL[booking.type] && booking.end) {
      const block = travelBlock(date, booking, leaving, isFirst, isLast)
      if (block) blocks.push(block)
    } else if (!NOT_BUSY.includes(booking.type) && booking.start.startsWith(date)) {
      const start = minutes(booking.start.split('T')[1])
      const end = booking.end && booking.end.startsWith(date) ? minutes(booking.end.split('T')[1]) : null
      blocks.push([start, end > start ? end : start + ENTRY_MINUTES])
    }
  }
  for (const { start, end, text } of entries) {
    if (start === null || LEAVING.test(text)) continue
    blocks.push([start, end > start ? end : start + ENTRY_MINUTES])
  }
  return blocks
}

function freeTimes(blocks) {
  const free = []
  let cursor = DAY_START
  for (const [start, end] of [...blocks].sort((a, b) => a[0] - b[0]).concat([[DAY_END, DAY_END]])) {
    const until = Math.min(start, DAY_END)
    if (until - cursor >= MIN_FREE) free.push([cursor, until])
    cursor = Math.max(cursor, end)
  }
  return free
}

/** Sum per currency; slots without a price are counted, never guessed. */
function sumPrices(slots) {
  const sums = {}
  let missing = 0
  for (const slot of slots) {
    if (slot.price === null) missing += 1
    else if (slot.price > 0) sums[slot.currency] = Math.round(((sums[slot.currency] || 0) + slot.price) * 100) / 100
  }
  return { sums, missing }
}

module.exports = { minutes, busyBlocks, freeTimes, sumPrices }
