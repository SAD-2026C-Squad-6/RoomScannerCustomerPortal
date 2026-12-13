import { useState } from 'react'
import { nightsBetween, toIsoDate } from '../../../shared/format/formatDate'

// Hook layer (FE-L03): the booking form's values and input rules. No API call, nothing shared:
// the values live here and are gone on reload (report §4.2). Rules from the contract (CP-BOOK-S02):
//   check-out after check-in · rooms ≥ 1 · adults ≥ 1 · children ≥ 0 · rooms ≤ adults + children.

const addDays = (date, days) => {
  const copy = new Date(date)
  copy.setDate(copy.getDate() + days)
  return copy
}

// The wireframe opens with a 3-night stay already filled in.
export function defaultStay(today = new Date()) {
  return { checkIn: toIsoDate(addDays(today, 1)), checkOut: toIsoDate(addDays(today, 4)), rooms: 1, adults: 2, children: 0 }
}

const LIMITS = { rooms: { min: 1 }, adults: { min: 1 }, children: { min: 0 } }

export function useBookingForm({ maxRooms = Infinity, today = new Date() } = {}) {
  const [values, setValues] = useState(() => defaultStay(today))
  const todayIso = toIsoDate(today)

  const setDate = (field, value) => setValues((current) => ({ ...current, [field]: value }))
  // Moves a counter by +1 / -1 and never goes below its minimum.
  const step = (field, delta) =>
    setValues((current) => ({ ...current, [field]: Math.max(LIMITS[field].min, current[field] + delta) }))

  const nights = nightsBetween(values.checkIn, values.checkOut)
  const errors = {}
  if (!values.checkIn || !values.checkOut) errors.dates = 'Choose your check-in and check-out dates.'
  else if (values.checkIn < todayIso) errors.dates = 'Check-in cannot be in the past.'
  else if (nights === 0) errors.dates = 'Check-out must be after check-in.'
  if (values.rooms > values.adults + values.children) errors.rooms = 'Rooms must not exceed adults + children.'
  if (values.rooms > maxRooms) errors.rooms = `Only ${maxRooms} ${maxRooms === 1 ? 'room is' : 'rooms are'} left.`

  return {
    values,
    nights,
    errors,
    isValid: Object.keys(errors).length === 0,
    minCheckIn: todayIso,
    setCheckIn: (value) => setDate('checkIn', value),
    setCheckOut: (value) => setDate('checkOut', value),
    step,
  }
}