import { Link } from 'react-router-dom'
import { useHomeCities } from '../hooks/useHomeCities'
import { cityLabel, cityLink } from '../utils/homeLinks'

// Presentation only: a gold ribbon of the cities we cover, sliding slowly. Each city opens its search.
// The list is drawn twice so the slide loops without a gap; the copy is hidden from screen readers.
export function CityRibbon() {
  const { cities } = useHomeCities()
  if (cities.length === 0) return null

  const row = (copy) => (
    <ul className="rs-ribbon-row" aria-hidden={copy || undefined}>
      {cities.map((city) => (
        <li key={city.cityId}>
          <Link to={cityLink(city.cityId)} tabIndex={copy ? -1 : undefined}>{cityLabel(city)}</Link>
          <span className="rs-ribbon-gem" aria-hidden="true" />
        </li>
      ))}
    </ul>
  )

  return (
    <nav aria-label="Cities" className="rs-bleed rs-ribbon">
      <div className="rs-ribbon-track">
        {row(false)}
        {row(true)}
      </div>
    </nav>
  )
}
