import { Button, Label } from '../../../../shared/ui'
import { formatMoney } from '../../../../shared/format/formatMoney'
import { lowestPricePerNight, providerTypeLabel } from '../../utils/providerSummary'
import { ProviderLogo } from './ProviderLogo'

// Presentation only: one provider from GET /search (wireframe card).
//   name · "Hotel · Ho Chi Minh City, Vietnam" · "From A$120 / night" · rating label · "View rooms"
// `locationLabel` is passed in by the parent. Navigation is a callback, the card never touches the router.

export function ProviderCard({ provider, locationLabel, onViewRooms }) {
  const price = lowestPricePerNight(provider)
  const subtitle = [providerTypeLabel(provider.type), locationLabel].filter(Boolean).join(' · ')

  return (
    <article className="flex w-full flex-col gap-2 rounded-lg border border-slate-300 bg-white p-4">
      <ProviderLogo name={provider.name} logoUrl={provider.logoUrl} className="h-32 w-full rounded-md" />
      <h3 className="m-0 mt-1 text-lg font-bold">{provider.name}</h3>
      <p className="m-0 text-sm text-gray-600">{subtitle}</p>
      <p className="m-0 text-sm font-semibold">{price ? `From ${formatMoney(price)} / night` : 'Price unavailable'}</p>
      <div>
        {provider.overallRating == null ? (
          <Label>No ratings yet</Label>
        ) : (
          <Label>{`Rating: ${provider.overallRating.toFixed(1)} / 5`}</Label>
        )}
      </div>
      <Button
        variant="secondary"
        className="mt-auto w-full"
        onClick={() => onViewRooms(provider.providerId)}
        aria-label={`View rooms at ${provider.name}`}
      >
        View rooms
      </Button>
    </article>
  )
}
