import { Button, RatingLabel } from '../../../../shared/ui'
import { formatMoney } from '../../../../shared/format/formatMoney'
import { lowestPricePerNight, providerSubtitle } from '../../utils/providerSummary'
import { ProviderLogo } from './ProviderLogo'

// Presentation only: one provider from GET /search (wireframe card).
//   name · "Hotel · Ho Chi Minh City, Vietnam" · "From $78 / night" · rating label · "View rooms"
// `locationLabel` is passed in by the parent. Navigation is a callback, the card never touches the router.

export function ProviderCard({ provider, locationLabel, onViewRooms }) {
  const price = lowestPricePerNight(provider)

  return (
    <article className="flex w-full flex-col gap-2 rounded-lg border border-slate-300 bg-white p-4">
      <ProviderLogo name={provider.name} logoUrl={provider.logoUrl} className="h-40 w-full" />
      <h3 className="m-0 mt-2 text-[1.6rem] leading-tight font-bold">{provider.name}</h3>
      <p className="m-0 text-sm text-gray-600">{providerSubtitle(provider, locationLabel)}</p>
      <p className="m-0 text-sm font-semibold">{price ? `From ${formatMoney(price)} / night` : 'Price unavailable'}</p>
      <div>
        <RatingLabel rating={provider.overallRating} />
      </div>
      <Button
        variant="secondary"
        className="mt-auto w-full"
        onClick={() => onViewRooms(provider)}
        aria-label={`View rooms at ${provider.name}`}
      >
        View rooms
      </Button>
    </article>
  )
}
