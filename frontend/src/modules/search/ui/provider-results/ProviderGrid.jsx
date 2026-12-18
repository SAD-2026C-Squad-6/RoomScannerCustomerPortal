import { ProviderCard } from './ProviderCard'

// Presentation only: lays the cards out in a responsive grid (1 / 2 / 3 columns).
// `locationLabel` is the "City, Country" part of every card: all results are in the searched city.

export function ProviderGrid({ providers, locationLabel, onViewRooms }) {
  return (
    <ul className="m-0 grid list-none grid-cols-1 gap-4 p-0 sm:grid-cols-2 xl:grid-cols-3">
      {providers.map((provider) => (
        <li key={provider.providerId} className="flex">
          <ProviderCard provider={provider} locationLabel={locationLabel} onViewRooms={onViewRooms} />
        </li>
      ))}
    </ul>
  )
}
