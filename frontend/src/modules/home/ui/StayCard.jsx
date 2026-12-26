import { Link } from 'react-router-dom'
import { toProvider } from '../../../shared/config/routes'
import { formatMoney } from '../../../shared/format/formatMoney'
import { ArchFrame, HotelArt, RatingLabel } from '../../../shared/ui'
import { useTilt } from '../hooks/useTilt'
import { initialsOf, lowestPrice, searchQuery, typeLabel } from '../utils/homeLinks'

// Presentation only: one featured stay. The card leans towards the mouse and a soft light follows it.
// The link carries the search (city and dates, so the provider page can list rooms) and what the provider page
// shows in its header, like a card on the search page does.
export function StayCard({ provider, cityName, stay, index }) {
  const ref = useTilt(7)
  const price = lowestPrice(provider)
  const subtitle = [typeLabel(provider.type), cityName].filter(Boolean).join(' · ')
  const state = { name: provider.name, logoUrl: provider.logoUrl, subtitle, searchQuery: searchQuery(stay) }

  return (
    <article ref={ref} className="rs-stay-card" style={{ '--rs-delay': `${index * 120}ms` }}>
      <div className="rs-stay-card-inner">
        <ArchFrame className="h-56 w-full">
          {provider.logoUrl ? <img src={provider.logoUrl} alt="" className="object-cover" /> : <HotelArt initials={initialsOf(provider.name)} />}
        </ArchFrame>
        <div className="flex flex-1 flex-col gap-2 pt-5">
          <p className="m-0 text-xs font-semibold tracking-[0.16em] text-gray-600 uppercase">{subtitle}</p>
          <h3 className="m-0 text-2xl">{provider.name}</h3>
          <div className="flex flex-wrap items-center justify-between gap-2">
            <RatingLabel rating={provider.overallRating} />
            {price && (
              <span className="text-sm text-gray-600">
                {'From '}
                <strong className="font-heading text-xl text-gray-900">{formatMoney(price)}</strong>
                {' / night'}
              </span>
            )}
          </div>
          <Link to={`${toProvider(provider.providerId)}?${state.searchQuery}`} state={state} className="rs-stay-link mt-3">
            View rooms
            <span aria-hidden="true">→</span>
          </Link>
        </div>
      </div>
      <span className="rs-stay-glare" aria-hidden="true" />
    </article>
  )
}
