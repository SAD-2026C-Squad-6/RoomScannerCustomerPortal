import { Link } from 'react-router-dom'
import { useHomeCities } from '../hooks/useHomeCities'
import { cityLabel, cityLink } from '../utils/homeLinks'

// Presentation only: a gold ribbon of the cities we cover, sliding slowly. Each city opens its search.
// The slide moves the track by one row, so a row must be at least as wide as the window or a gap shows. With only a
// few cities, a row repeats them until it has MIN_PER_ROW names (one name is about 220px: 12 cover a 2560px screen).
// The second row is the copy that makes the loop seamless. Only the first set of names is read out and reachable
// with Tab; the repeats are hidden from screen readers.

const MIN_PER_ROW = 12

export function CityRibbon() {
  const { cities } = useHomeCities()
  if (cities.length === 0) return null

  const repeats = Math.ceil(MIN_PER_ROW / cities.length)
  const names = Array.from({ length: repeats }, (_, round) => cities.map((city) => ({ city, round }))).flat()

  const row = (copy) => (
    <ul className="rs-ribbon-row" aria-hidden={copy || undefined}>
      {names.map(({ city, round }) => {
        const isRepeat = copy || round > 0
        return (
          <li key={`${round}-${city.cityId}`} aria-hidden={!copy && isRepeat ? true : undefined}>
            <Link to={cityLink(city.cityId)} tabIndex={isRepeat ? -1 : undefined}>{cityLabel(city)}</Link>
            <span className="rs-ribbon-gem" aria-hidden="true" />
          </li>
        )
      })}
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
