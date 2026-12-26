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

// "Dec 4, 2026" for a date without a time, e.g. the day Premium ends.
export const formatDay = (isoDate) => format(isoDate, { month: 'short', day: 'numeric', year: 'numeric' })

// 'YYYY-MM-DD' of a moment, on the calendar of the given time zone. en-CA writes dates in this order.
const dayInZone = (instant, timeZone) =>
  new Intl.DateTimeFormat('en-CA', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit' }).format(instant)

// An event's dates in its city: "Dec 4 – Dec 6, 2026", or "Sep 15, 2027" for one day.
// An event that ends at exactly 00:00 ends on the day before, so the last moment counts, not the end itself.
export function formatEventDates(startsAt, endsAt, timeZone) {
  const firstDay = dayInZone(new Date(startsAt), timeZone)
  const lastDay = dayInZone(new Date(Date.parse(endsAt) - 1), timeZone)
  return firstDay === lastDay ? formatDay(firstDay) : formatDateRange(firstDay, lastDay)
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

const addDays = (date, days) => {
  const copy = new Date(date)
  copy.setDate(copy.getDate() + days)
  return copy
}

// The stay that search and the booking panel open with: from tomorrow, 3 nights (as in the wireframe).
export function defaultStayDates(today = new Date()) {
  return { checkIn: toIsoDate(addDays(today, 1)), checkOut: toIsoDate(addDays(today, 4)) }
}

const daysAfter = (isoDate, days) => new Date(toUtc(isoDate) + days * 86_400_000).toISOString().slice(0, 10)

// The stay for an event: from its first day (or today, when it has started) to the day after its last day, in the
// event's city. A search takes at most 30 nights. null when the event is over.
export function eventStayDates({ startsAt, endsAt, timeZone }, today = toIsoDate(new Date())) {
  const firstDay = dayInZone(new Date(startsAt), timeZone)
  const lastDay = dayInZone(new Date(Date.parse(endsAt) - 1), timeZone)
  if (lastDay < today) return null
  const checkIn = firstDay > today ? firstDay : today
  const checkOut = daysAfter(lastDay, 1)
  const latest = daysAfter(checkIn, 30)
  return { checkIn, checkOut: checkOut < latest ? checkOut : latest }
}

// What is wrong with a stay's dates, as a message for the customer; null when they are fine.
// Search passes maxNights (30 in the contract); the booking panel has no such limit.
export function stayDatesError({ checkIn, checkOut }, { today, maxNights = Infinity }) {
  if (!checkIn || !checkOut) return 'Choose your check-in and check-out dates.'
  if (checkIn < today) return 'Check-in cannot be in the past.'
  const nights = nightsBetween(checkIn, checkOut)
  if (nights === 0) return 'Check-out must be after check-in.'
  if (nights > maxNights) return `A stay can be at most ${maxNights} nights.`
  return null
}
