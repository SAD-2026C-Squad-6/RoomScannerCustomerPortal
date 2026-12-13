import { useLocation } from 'react-router-dom'
import { useProviderRatings } from '../hooks/useProviderRatings'
import { ProviderHeader } from './provider-header/ProviderHeader'
import { RatingGrid } from './rating-grid/RatingGrid'

// The provider page (wireframe): header, rating statistics, available rooms and reviews, one under the other.
// This component calls the hooks and puts the parts together; each part is in its own folder.

export function ProviderDetails({ providerId }) {
  // Sent by the search page: { name, logoUrl, subtitle }. Empty when the link was opened from somewhere else.
  const { state: provider } = useLocation()
  const { ratings, status, errorMessage, reload } = useProviderRatings(providerId)

  return (
    <section aria-label="Provider" className="flex max-w-4xl flex-col gap-5">
      <ProviderHeader name={provider?.name} logoUrl={provider?.logoUrl} subtitle={provider?.subtitle} ratings={ratings} />
      <RatingGrid ratings={ratings} status={status} errorMessage={errorMessage} onRetry={reload} />
    </section>
  )
}
