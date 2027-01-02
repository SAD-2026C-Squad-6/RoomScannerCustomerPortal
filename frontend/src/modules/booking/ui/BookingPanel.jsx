import { useRef } from 'react'
import { useNavigate, useLocation } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { useSession } from '../../../shared/state/authStore'
import { Button, FormField } from '../../../shared/ui'
import { formatCountdown, formatTime, useCountdown } from '../hooks/useCountdown'
import { useBookingForm } from '../hooks/useBookingForm'
import { useBookingQuote } from '../hooks/useBookingQuote'
import { PriceSummary } from './booking-request/PriceSummary'
import { Stepper } from './booking-request/Stepper'

// Booking request panel (wireframe: the box next to the room details).
// dates · rooms / adults / children · guest name · price · "Request booking" → price held + "Continue to payment".
//
// The page gives it what only the Room module knows, as props: the ids from the URL and, when it has them,
// `pricePerNight` (Money), the searched city and dates, and `maxRooms` (rooms left on those dates). This module never imports the Room module.

const FIELD = 'flex flex-1 flex-col gap-1 text-xs font-semibold'
const DATE_INPUT = 'rounded-md border border-slate-300 p-2 text-sm font-normal'
const NAME_LIMIT = 100 // contract 7g

export function BookingPanel({ providerId, roomId, pricePerNight = null, maxRooms = Infinity, cityId, checkIn, checkOut }) {
  const navigate = useNavigate()
  const location = useLocation()
  const { isSignedIn } = useSession()
  const roomLink = location.pathname + location.search // this page, with the search in the link
  const form = useBookingForm({ maxRooms, checkIn, checkOut })
  const quote = useBookingQuote({ providerId, roomId, cityId, roomLink, values: form.values })
  const guestNameInput = useRef(null)
  const secondsLeft = useCountdown(quote.order?.expiresAt)
  const hasHold = quote.order && secondsLeft > 0
  const holdExpired = quote.order && secondsLeft === 0
  // What a screen reader hears: once when the hold starts and once when it ends, not every second.
  // Empty while a new price is asked for: a new hold until the same minute would be the same text, and stay silent.
  let holdStatus = ''
  if (hasHold && !quote.isRequesting) holdStatus = `Price held until ${formatTime(quote.order.expiresAt)}`
  if (holdExpired) holdStatus = 'The price hold has expired. Request your booking again.'

  const handleRequest = () => {
    // A booking needs an account: send guests to sign in and bring them back here afterwards, with the hotel's name.
    if (!isSignedIn) {
      navigate(ROUTES.login, { state: { from: roomLink, fromState: location.state } })
      return
    }
    if (!form.checkGuestName()) {
      guestNameInput.current.focus()
      return
    }
    quote.requestQuote()
  }

  return (
    <aside aria-label="Booking panel" className="flex flex-col gap-4 rounded-lg border border-slate-300 bg-white p-4">
      <h2 className="m-0">Booking request</h2>

      <div className="flex gap-3">
        <label className={FIELD}>
          Check-in date
          <input type="date" className={DATE_INPUT} min={form.minCheckIn} value={form.values.checkIn} onChange={(e) => form.setCheckIn(e.target.value)} />
        </label>
        <label className={FIELD}>
          Check-out date
          <input type="date" className={DATE_INPUT} min={form.values.checkIn || form.minCheckIn} value={form.values.checkOut} onChange={(e) => form.setCheckOut(e.target.value)} />
        </label>
      </div>
      {form.errors.dates && <p className="m-0 text-sm text-danger">{form.errors.dates}</p>}

      <div className="flex flex-col gap-2">
        <Stepper label="Rooms" value={form.values.rooms} min={1} max={form.roomsLeft} onChange={(d) => form.step('rooms', d)} />
        <Stepper label="Adults" value={form.values.adults} min={1} onChange={(d) => form.step('adults', d)} />
        <Stepper label="Children" value={form.values.children} min={0} onChange={(d) => form.step('children', d)} />
        <p className={`m-0 text-xs ${form.errors.rooms ? 'font-semibold text-danger' : 'text-gray-500'}`}>
          {form.errors.rooms ?? 'Rooms must not exceed adults + children.'}
        </p>
      </div>

      <FormField label="Guest name" hint="The person who checks in." error={form.guestNameError}>
        {(field) => (
          <input {...field} ref={guestNameInput} type="text" autoComplete="name" maxLength={NAME_LIMIT} value={form.values.guestName} onChange={(e) => form.setGuestName(e.target.value)} />
        )}
      </FormField>

      <PriceSummary order={quote.order} pricePerNight={pricePerNight} nights={form.nights} rooms={form.values.rooms} />

      <Button onClick={handleRequest} disabled={!form.isValid || quote.isRequesting}>
        {quote.isRequesting ? 'Requesting…' : 'Request booking'}
      </Button>

      {hasHold && (
        <div className="flex flex-col gap-3 rounded-md border border-slate-300 p-3">
          <p role="timer" className="m-0 text-sm font-semibold">
            Price held for {formatCountdown(secondsLeft)}
          </p>
          <Button onClick={() => navigate(ROUTES.payment)}>Continue to payment</Button>
        </div>
      )}
      {/* Always on the page, also when empty: only a change inside a known status is read out. Visible after the hold. */}
      <p role="status" className={holdExpired ? 'm-0 rounded-md border border-slate-300 p-3 text-sm' : 'sr-only'}>
        {holdStatus}
      </p>

      {quote.errorMessage && (
        <p role="alert" className="m-0 rounded-md border-2 border-danger bg-red-50 p-3 text-sm font-semibold text-danger">
          {quote.errorMessage}
        </p>
      )}
    </aside>
  )
}