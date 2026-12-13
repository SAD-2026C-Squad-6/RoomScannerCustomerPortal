// Stay dates are 'YYYY-MM-DD' in the property's own calendar (API contract). They are read as plain
// calendar dates, never as a moment in the browser's time zone, so "2026-12-04" is Dec 4 everywhere.

const toUtc = (isoDate) => {
  const [year, month, day] = isoDate.split('-').map(Number)
  return Date.UTC(year, month - 1, day)
}

const format = (isoDate, options) =>
  new Intl.DateTimeFormat('en-US', { timeZone: 'UTC', ...options }).format(toUtc(isoDate))

// "Dec 4 – Dec 7, 2026" (or "Dec 30, 2026 – Jan 2, 2027" when the stay crosses a year).
export function formatDateRange(checkIn, checkOut) {
  const sameYear = checkIn.slice(0, 4) === checkOut.slice(0, 4)
  const start = format(checkIn, sameYear ? { month: 'short', day: 'numeric' } : { month: 'short', day: 'numeric', year: 'numeric' })
  const end = format(checkOut, { month: 'short', day: 'numeric', year: 'numeric' })
  return `${start} – ${end}`
}

// Number of nights of a stay; 0 when a date is missing or check-out is not after check-in.
export function nightsBetween(checkIn, checkOut) {
  if (!checkIn || !checkOut) return 0
  const nights = Math.round((toUtc(checkOut) - toUtc(checkIn)) / 86_400_000)
  return nights > 0 ? nights : 0
}

// 'YYYY-MM-DD' of a Date, in the browser's local calendar (used for "today" and date input defaults).
export function toIsoDate(date) {
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}
