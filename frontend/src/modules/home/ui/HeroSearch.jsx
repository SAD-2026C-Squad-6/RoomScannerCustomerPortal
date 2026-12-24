import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { defaultStayDates, stayDatesError, toIsoDate } from '../../../shared/format/formatDate'
import { buttonClass } from '../../../shared/ui'
import { FEATURED_CITY_ID, cityLabel, searchLink } from '../utils/homeLinks'

// Presentation + one navigation: city and stay dates, then "Search" opens the search page with them.
// The search page itself runs the search, so this form never calls the backend.

const FIELD = 'flex min-w-0 flex-col gap-1.5 text-xs font-semibold tracking-[0.14em] uppercase text-[var(--rs-band-muted)]'
const INPUT = 'rs-hero-input h-12 w-full min-w-0 rounded-lg px-3.5 text-base font-medium tracking-normal normal-case'

export function HeroSearch({ cities, citiesLoading }) {
  const navigate = useNavigate()
  const [today] = useState(() => toIsoDate(new Date()))
  const [stay, setStay] = useState(() => ({ cityId: FEATURED_CITY_ID, ...defaultStayDates() }))
  const [tried, setTried] = useState(false)
  const error = stayDatesError(stay, { today, maxNights: 30 })
  const set = (field) => (event) => setStay((current) => ({ ...current, [field]: event.target.value }))

  const submit = (event) => {
    event.preventDefault()
    setTried(true)
    if (!error) navigate(searchLink(stay))
  }

  return (
    <form role="search" aria-label="Find a stay" noValidate onSubmit={submit} className="rs-hero-search">
      {/* Destination on its own row, so a long city name and the dates are never cut off. */}
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-[1fr_1fr_auto] sm:items-end">
        <label className={`${FIELD} col-span-2 sm:col-span-3`}>
          Destination
          <select className={INPUT} value={stay.cityId} onChange={set('cityId')} disabled={citiesLoading}>
            {cities.length === 0 && <option value={FEATURED_CITY_ID}>Ho Chi Minh City, Vietnam</option>}
            {cities.map((city) => (
              <option key={city.cityId} value={city.cityId}>{cityLabel(city)}</option>
            ))}
          </select>
        </label>
        <label className={FIELD}>
          Check-in
          <input className={INPUT} type="date" min={today} value={stay.checkIn} onChange={set('checkIn')} />
        </label>
        <label className={FIELD}>
          Check-out
          <input className={INPUT} type="date" min={stay.checkIn || today} value={stay.checkOut} onChange={set('checkOut')} />
        </label>
        <button type="submit" className={`${buttonClass('primary')} rs-hero-submit col-span-2 h-12 sm:col-span-1`}>
          <svg width="16" height="16" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true">
            <circle cx="7" cy="7" r="5" />
            <path d="M11 11l3.5 3.5" strokeLinecap="round" />
          </svg>
          Search
        </button>
      </div>
      {tried && error && <p role="alert" className="m-0 mt-3 rs-hero-error text-sm">{error}</p>}
    </form>
  )
}
