import { useState } from 'react'
import { defaultStayDates, nightsBetween, stayDatesError, toIsoDate } from '../../../shared/format/formatDate'

// Hook layer (FE-L03): the booking form's values and input rules. No API call, nothing shared:
// the values live here and are gone on reload (report §4.2). Rules from the contract (CP-BOOK-S02):
//   check-out after check-in · rooms ≥ 1 · adults ≥ 1 · children ≥ 0 · rooms ≤ adults + children · the guest has a name.

// Without dates from Search, the form opens with the 3-night stay of the wireframe.
export function defaultStay(today = new Date()) {
  return { ...defaultStayDates(today), rooms: 1, adults: 2, children: 0 }
}

const A_LETTER = /\p{L}/u // in any language, like the backend

const LIMITS = { rooms: { min: 1 }, adults: { min: 1 }, children: { min: 0 } }

// checkIn, checkOut: the dates chosen in Search. maxRooms: the rooms left on those dates.
export function useBookingForm({ checkIn, checkOut, maxRooms = Infinity, today = new Date() } = {}) {
  const [opened] = useState(() => (checkIn && checkOut ? { ...defaultStay(today), checkIn, checkOut } : defaultStay(today)))
  const [values, setValues] = useState({ ...opened, guestName: '' })
  const [isNameChecked, setIsNameChecked] = useState(false) // the form opens without a name: no error before the first request
  const todayIso = toIsoDate(today)

  const setField = (field, value) => setValues((current) => ({ ...current, [field]: value }))
  // Moves a counter by +1 / -1 and never goes below its minimum.
  const step = (field, delta) =>
    setValues((current) => ({ ...current, [field]: Math.max(LIMITS[field].min, current[field] + delta) }))

  // For other dates we don't know how many rooms are left: the Provider Portal checks that when the quote is requested.
  const datesChanged = values.checkIn !== opened.checkIn || values.checkOut !== opened.checkOut
  const roomsLeft = datesChanged ? Infinity : maxRooms

  const nights = nightsBetween(values.checkIn, values.checkOut)
  const errors = {}
  const datesError = stayDatesError(values, { today: todayIso })
  if (datesError) errors.dates = datesError
  if (values.rooms > values.adults + values.children) errors.rooms = 'Rooms must not exceed adults + children.'
  if (values.rooms > roomsLeft) errors.rooms = `Only ${roomsLeft} ${roomsLeft === 1 ? 'room is' : 'rooms are'} left.`

  const hasGuestName = A_LETTER.test(values.guestName)
  const guestNameError = isNameChecked && !hasGuestName ? 'Enter the name of the guest who checks in.' : null
  // True when the request can be sent; if not, the error shows from now on.
  const checkGuestName = () => {
    setIsNameChecked(true)
    return hasGuestName
  }

  return {
    values,
    nights,
    roomsLeft,
    errors,
    guestNameError, // not in `errors`: it doesn't block the button, the click shows it
    isValid: Object.keys(errors).length === 0,
    minCheckIn: todayIso,
    setCheckIn: (value) => setField('checkIn', value),
    setCheckOut: (value) => setField('checkOut', value),
    setGuestName: (value) => setField('guestName', value),
    checkGuestName,
    step,
  }
}
