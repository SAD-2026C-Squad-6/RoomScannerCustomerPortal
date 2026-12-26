import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { ROUTES, toEvent } from '../../../shared/config/routes'
import { eventStayDates, formatEventDates } from '../../../shared/format/formatDate'
import { useAllCities } from '../../../shared/hooks/useAllCities'
import { Label } from '../../../shared/ui'
import { FavoriteButton } from './event-parts/FavoriteButton'
import { UpgradePrompt } from './event-parts/UpgradePrompt'

// One event (wireframe §09, second frame). The backend has no call for one event, so the list sends it along with the
// link: { event, listQuery }. The browser keeps that on a reload. A link opened from somewhere else has no event:
// back to the list. `listQuery` holds the filters of the list, for the way back.
// onPremiumRequired(): the backend said 403 PREMIUM_REQUIRED; the page then reloads the membership.

export function EventDetails({ eventId, onPremiumRequired }) {
  const navigate = useNavigate()
  const { state } = useLocation()
  const { cityOf } = useAllCities()
  const [problem, setProblem] = useState(null) // null | 'gone' | 'premiumRequired'
  const isOpen = useRef(false)

  useEffect(() => {
    isOpen.current = true
    return () => {
      isOpen.current = false
    }
  }, [])

  const event = state?.event
  if (event?.eventId !== eventId) return <Navigate to={ROUTES.events} replace />

  // Kept with the link, so a reload shows the new favourite too. Not when the customer has already left the page:
  // it would bring them back.
  const saveFavorite = (_, isFavorite) => {
    if (isOpen.current) navigate(toEvent(eventId), { replace: true, state: { ...state, event: { ...event, isFavorite } } })
  }

  const askToUpgrade = () => {
    setProblem('premiumRequired')
    onPremiumRequired?.()
  }

  const isCancelled = event.status === 'CANCELLED'
  const cityName = cityOf(event.cityId)?.name
  // The city and the days of the event. Without days (it is over), Search uses its own.
  const searchQuery = new URLSearchParams({ cityId: event.cityId, ...eventStayDates(event) })

  return (
    <section aria-label="Event details" className="mx-auto flex max-w-3xl flex-col gap-4">
      <Link to={`${ROUTES.events}${state.listQuery ?? ''}`} className="text-sm font-semibold text-primary">
        ← Back to Regional events
      </Link>

      {problem === 'premiumRequired' ? (
        <UpgradePrompt />
      ) : (
        <article className="flex flex-col gap-4 rounded-lg border border-slate-300 bg-white p-5">
          <div className="flex flex-wrap items-center justify-between gap-2 text-gray-600">
            <p className="m-0">{formatEventDates(event.startsAt, event.endsAt, event.timeZone)}</p>
            <div className="flex items-center gap-2">
              {isCancelled && <Label tone="danger">Cancelled</Label>}
              {cityName && <p className="m-0">{cityName}</p>}
            </div>
          </div>

          <div className="flex flex-col gap-3 border-b border-slate-300 pb-4 sm:flex-row sm:items-start sm:justify-between">
            <h1 className="m-0">{event.name}</h1>
            {problem === 'gone' ? (
              <p role="alert" className="m-0 text-danger">This event is no longer available.</p>
            ) : (
              <FavoriteButton
                event={event}
                onChange={saveFavorite}
                onGone={() => setProblem('gone')}
                onPremiumRequired={askToUpgrade}
              />
            )}
          </div>

          <div>
            <h2 className="m-0 text-base">Location</h2>
            <p className="m-0">{event.location}</p>
          </div>
          {event.description && (
            <div>
              <h2 className="m-0 text-base">Description</h2>
              <p className="m-0 whitespace-pre-line">{event.description}</p>
            </div>
          )}

          {!isCancelled && problem !== 'gone' && (
            <Link
              to={`${ROUTES.search}?${searchQuery}`}
              className="self-start rounded-md border border-primary px-5 py-2.5 font-semibold text-primary"
            >
              Search stays in {cityName ?? 'this city'}
            </Link>
          )}
        </article>
      )}
    </section>
  )
}
