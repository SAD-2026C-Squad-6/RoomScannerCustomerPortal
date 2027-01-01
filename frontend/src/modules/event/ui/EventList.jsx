import { useEffect, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { useAllCities } from '../../../shared/hooks/useAllCities'
import { byHand } from '../../../shared/http/session'
import { Button, ErrorBox, PageHeader } from '../../../shared/ui'
import { useEventFilters } from '../hooks/useEventFilters'
import { useEvents } from '../hooks/useEvents'
import { EventCard } from './event-list/EventCard'
import { EventFilters } from './event-list/EventFilters'
import { UpgradePrompt } from './event-parts/UpgradePrompt'

// The regional events page (wireframe §09): the filters and the cards, or the upgrade message without Premium.
// This component calls the hooks and puts the parts together.
// onPremiumRequired(): the backend said 403 PREMIUM_REQUIRED; the page then reloads the membership.

const EMPTY = {
  all: 'No upcoming events match your filters.',
  favorites: 'You have no Favourite events yet.',
}

export function EventList({ onPremiumRequired }) {
  const { view, cityId, from, fromDate, today, setFilter } = useEventFilters()
  const { search: listQuery } = useLocation() // "?cityId=AU-SYD": the details page needs it for the way back
  const { cities, cityOf } = useAllCities()
  const list = useEvents({ view, cityId, fromDate })
  const [isEventGone, setIsEventGone] = useState(false) // a favourite was refused: the event was cancelled meanwhile

  useEffect(() => {
    if (list.status === 'premiumRequired') onPremiumRequired?.()
  }, [list.status, onPremiumRequired])

  const changeFilter = (name, value) => {
    setIsEventGone(false)
    setFilter(name, value)
  }
  const favoriteActions = {
    onChange: (eventId, isFavorite) => {
      setIsEventGone(false)
      list.updateFavoriteInList(eventId, isFavorite)
    },
    onGone: () => {
      setIsEventGone(true)
      list.reload()
    },
    onPremiumRequired: list.reload, // the list then gets the same answer and shows the upgrade message
  }

  return (
    <section aria-label="Regional events" className="flex flex-col gap-5">
      <PageHeader
        eyebrow="Premium"
        title="Regional events"
        // Only a loaded list tells us that the customer has Premium.
        description={list.status === 'success' ? 'Upcoming regional events included with your Premium membership.' : 'Regional events are available with Premium.'}
      />

      {list.status === 'premiumRequired' ? (
        <UpgradePrompt />
      ) : (
        <>
          <EventFilters view={view} cityId={cityId} from={from} today={today} cities={cities} onChange={changeFilter} />
          {isEventGone && (
            <p role="alert" className="m-0 rounded-xl bg-amber-100 p-3 text-amber-800">This event is no longer available.</p>
          )}
          {list.status === 'loading' && <p role="status" className="m-0 text-gray-600">Loading events…</p>}
          {list.status === 'error' && <ErrorBox message={list.errorMessage} onRetry={list.reload} />}
          {list.status === 'success' && (
            <>
              {list.events.length === 0 && !list.hasMore && (
                <p className="m-0 rounded-2xl border border-dashed border-slate-300 p-6 text-center text-gray-600">{EMPTY[view]}</p>
              )}
              <ul className="m-0 grid list-none grid-cols-1 gap-4 p-0 sm:grid-cols-2 xl:grid-cols-3">
                {list.events.map((event) => (
                  <li key={event.eventId} className="flex">
                    <EventCard
                      event={event}
                      cityName={cityOf(event.cityId)?.name}
                      listQuery={listQuery}
                      favoriteActions={favoriteActions}
                    />
                  </li>
                ))}
              </ul>
              {list.errorMessage && <p role="alert" className="m-0 text-center text-danger">{list.errorMessage}</p>}
              {list.hasMore && (
                <Button variant="secondary" className="self-center" onClick={byHand(list.loadMore)} disabled={list.isLoadingMore}>
                  {list.isLoadingMore ? 'Loading more events…' : 'Load more'}
                </Button>
              )}
            </>
          )}
        </>
      )}
    </section>
  )
}
