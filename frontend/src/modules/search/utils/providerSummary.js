import { PROVIDER_TYPE_OPTIONS } from '../constants/searchOptions'

// Small pure helpers that read a provider from GET /search. No React, easy to unit test.

// 'MOTEL_HOSTEL' → "Motel/Hostel". Team 11 may add codes later, so an unknown one is shown as it is.
export const providerTypeLabel = (type) => PROVIDER_TYPE_OPTIONS.find((option) => option.value === type)?.label ?? type

// "Hotel · Ho Chi Minh City, Vietnam": the line under the provider's name.
export const providerSubtitle = (provider, locationLabel) =>
  [providerTypeLabel(provider.type), locationLabel].filter(Boolean).join(' · ')

// The "From … / night" price: the cheapest room summary. Summaries of one provider share a currency
// (the property's local currency), so comparing amounts is safe.
export function lowestPricePerNight(provider) {
  const prices = (provider.roomSummaries ?? []).map((room) => room.pricePerNight).filter(Boolean)
  if (prices.length === 0) return null
  return prices.reduce((lowest, price) => (price.amount < lowest.amount ? price : lowest))
}

export function initialsOf(name = '') {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((word) => word[0].toUpperCase())
    .join('')
}
