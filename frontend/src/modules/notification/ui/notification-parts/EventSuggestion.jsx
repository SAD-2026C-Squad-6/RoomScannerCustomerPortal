import { useState } from 'react'
import { Link } from 'react-router-dom'
import { providerTypeLabel } from '../../../../shared/config/providerTypes'
import { ROUTES } from '../../../../shared/config/routes'
import { formatEventStart } from '../../../../shared/format/formatDate'
import { formatMoney } from '../../../../shared/format/formatMoney'
import { RatingLabel } from '../../../../shared/ui'

// Presentation only: the event part of a notice, in the inbox and in a toast (wireframe §05, §09): date and place, up
// to two hotels and a link to Search.
// `city` is the event's city from GET /cities, or null when it is not known: then the time shows in UTC. While the
// cities load there is no date, so it never changes from one to the other.
// The link is built from the event's cityId. The notice also has a `searchLink`, but we never follow a link we receive.
// The hotels are next to each other only when this box is wide enough: a toast is narrow, also on a big screen.
// onFollow() (optional): the customer followed the link.
export function EventSuggestion({ event, suggestions = [], city, isCityLoading, onFollow }) {
  const date = isCityLoading ? null : formatEventStart(event.startsAt, city?.timeZone)
  const searchQuery = new URLSearchParams({ cityId: event.cityId })

  return (
    <div className="@container flex flex-col gap-3 rounded-xl border border-slate-200 bg-white p-4">
      <p className="m-0 text-sm text-gray-600">{[date, event.location].filter(Boolean).join(' · ')}</p>
      {suggestions.length > 0 && (
        <ul aria-label="Suggested places to stay" className="m-0 grid list-none grid-cols-1 gap-3 p-0 @md:grid-cols-2">
          {suggestions.map((hotel) => (
            <li key={hotel.providerId} className="flex items-center gap-3 rounded-lg border border-slate-200 bg-gray-50 p-3">
              <HotelLogo logoUrl={hotel.logoUrl} />
              <div className="flex min-w-0 flex-col items-start gap-1">
                <p className="m-0 font-semibold">{hotel.name}</p>
                <p className="m-0 text-sm text-gray-600">
                  {`${providerTypeLabel(hotel.type)} · ${formatMoney(hotel.pricePerNight)} / night`}
                </p>
                <RatingLabel rating={hotel.overallRating} />
              </div>
            </li>
          ))}
        </ul>
      )}
      <Link to={`${ROUTES.search}?${searchQuery}`} onClick={onFollow} className="self-start text-sm font-semibold text-primary">
        Search stays in {city?.name ?? 'this city'}
      </Link>
    </div>
  )
}

// Empty `alt`: the hotel's name is next to it. Nothing shows when there is no logo or it can't load.
function HotelLogo({ logoUrl }) {
  const [hasFailed, setHasFailed] = useState(false)
  if (!logoUrl || hasFailed) return null
  return <img src={logoUrl} alt="" onError={() => setHasFailed(true)} className="size-10 shrink-0 rounded object-cover" />
}
