import { HeadlessTableUI } from '../../../../headless'
import { ProviderCard } from './ProviderCard'

// Presentation only: the search results, laid out by the headless table as a responsive grid (1 / 2 / 3 columns).
// `locationLabel` is the "City, Country" part of every card: all results are in the searched city.

// The template: how ONE provider looks in the grid. The table calls it once per provider.
//   item = the provider · actions = { onViewRooms } · context = { locationLabel }, the same for every card
function ProviderRow({ item, actions, context }) {
  return <ProviderCard provider={item} locationLabel={context.locationLabel} onViewRooms={actions.onViewRooms} />
}

export function ProviderGrid({ providers, locationLabel, onViewRooms }) {
  return (
    <HeadlessTableUI
      label="Accommodation providers"
      data={providers}
      getKey={(provider) => provider.providerId}
      RowTemplate={ProviderRow}
      rowContext={{ locationLabel }}
      rowActions={{ onViewRooms }}
      layout="grid"
    />
  )
}
