import { defaultStayDates } from '../../../shared/format/formatDate'
import { ROUTES } from '../../../shared/config/routes'

// Small pure helpers for the home page. No React.

export const COUNTRY_NAMES = { VN: 'Vietnam', AU: 'Australia' }
export const FEATURED_CITY_ID = 'VN-HCM' // the same city the search page opens on
export const FEATURED_COUNT = 3

// The search page reads the city and the stay from its link.
export const searchQuery = ({ cityId, checkIn, checkOut }) => new URLSearchParams({ cityId, checkIn, checkOut }).toString()
export const searchLink = (stay) => `${ROUTES.search}?${searchQuery(stay)}`
export const cityLink = (cityId) => searchLink({ cityId, ...defaultStayDates() })

// "Ho Chi Minh City, Vietnam"
export const cityLabel = (city) => (city ? [city.name, COUNTRY_NAMES[city.countryCode]].filter(Boolean).join(', ') : '')

// 'MOTEL_HOSTEL' → "Motel/Hostel"
export const typeLabel = (type = '') =>
  type
    .split('_')
    .filter(Boolean)
    .map((word) => word[0] + word.slice(1).toLowerCase())
    .join('/')

// The best rated first; providers with no rating go last.
export const topRated = (providers, count = FEATURED_COUNT) =>
  [...providers].sort((a, b) => (b.overallRating ?? -1) - (a.overallRating ?? -1)).slice(0, count)

// The cheapest room of a provider; the rooms of one provider share a currency.
export function lowestPrice(provider) {
  const prices = (provider.roomSummaries ?? []).map((room) => room.pricePerNight).filter(Boolean)
  return prices.length ? prices.reduce((low, price) => (price.amount < low.amount ? price : low)) : null
}

export const initialsOf = (name = '') =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((word) => word[0].toUpperCase())
    .join('')
