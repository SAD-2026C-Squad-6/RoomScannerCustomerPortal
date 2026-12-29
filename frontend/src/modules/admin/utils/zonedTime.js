// The admin types an event's times as they are in the event's city; the API wants UTC (contract 5b: ISO-8601 UTC).
// These two turn one into the other with the browser's Intl, so the browser's own time zone plays no part.

const PARTS = { hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit' }

// How far the city's clock is ahead of UTC at this moment, in ms (summer time included).
function offsetAt(instant, timeZone) {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat('en-US', { timeZone, ...PARTS }).formatToParts(new Date(instant)).map((p) => [p.type, p.value]),
  )
  const asUtc = Date.UTC(parts.year, parts.month - 1, parts.day, parts.hour, parts.minute, parts.second)
  return asUtc - Math.floor(instant / 1000) * 1000
}

// '2027-04-12T00:00' in Asia/Ho_Chi_Minh → '2027-04-11T17:00:00Z'. Empty in, null out.
export function cityTimeToUtc(local, timeZone) {
  if (!local) return null
  const wall = Date.parse(`${local}:00Z`) // the typed numbers, read as if they were UTC
  if (Number.isNaN(wall)) return null
  let instant = wall - offsetAt(wall, timeZone)
  const second = offsetAt(instant, timeZone) // near a clock change the first guess can be an hour off
  if (second !== wall - instant) instant = wall - second
  return new Date(instant).toISOString().replace('.000Z', 'Z')
}

// '2027-04-11T17:00:00Z' in Asia/Ho_Chi_Minh → '2027-04-12T00:00', the value of an <input type="datetime-local">.
export function utcToCityTime(iso, timeZone) {
  if (!iso) return ''
  const p = Object.fromEntries(
    new Intl.DateTimeFormat('en-US', { timeZone, ...PARTS }).formatToParts(new Date(iso)).map((x) => [x.type, x.value]),
  )
  return `${p.year}-${p.month}-${p.day}T${p.hour}:${p.minute}`
}
