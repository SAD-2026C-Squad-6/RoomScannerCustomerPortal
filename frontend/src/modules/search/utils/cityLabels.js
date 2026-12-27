import { COUNTRY_NAMES, SUPPORTED_COUNTRY_CODES } from '../constants/searchOptions'

// "Ho Chi Minh City, Vietnam": the text shown in the city dropdown and on provider cards.
export function cityLabel(city) {
  if (!city) return ''
  const country = COUNTRY_NAMES[city.countryCode]
  return country ? `${city.name}, ${country}` : city.name
}

// Keep only the countries we operate in, Vietnam first and then Australia, A–Z inside each country.
export function toSupportedCities(cities = []) {
  return cities
    .filter((city) => SUPPORTED_COUNTRY_CODES.includes(city.countryCode))
    .sort(
      (a, b) =>
        SUPPORTED_COUNTRY_CODES.indexOf(a.countryCode) - SUPPORTED_COUNTRY_CODES.indexOf(b.countryCode) ||
        a.name.localeCompare(b.name),
    )
}
