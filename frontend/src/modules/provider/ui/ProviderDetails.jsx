import { useLocation } from 'react-router-dom'
import { ProviderHeader } from './provider-header/ProviderHeader'

// The provider page (wireframe): header, rating statistics, available rooms and reviews, one under the other.
// This component only puts the parts together; each part is in its own folder.

export function ProviderDetails() {
  // Sent by the search page: { name, logoUrl, subtitle }. Empty when the link was opened from somewhere else.
  const { state: provider } = useLocation()

  return (
    <section aria-label="Provider" className="flex max-w-4xl flex-col gap-5">
      <ProviderHeader name={provider?.name} logoUrl={provider?.logoUrl} subtitle={provider?.subtitle} />
    </section>
  )
}
