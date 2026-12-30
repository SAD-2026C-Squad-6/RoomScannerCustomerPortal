import { Button } from '../../../../shared/ui'

// Presentation only: All / Favourites, and the city and date. Each change is reported at once with onChange(name, value).
// Favourites has no city or date filter in the contract, so the two fields are hidden there.

const FIELD = 'flex flex-col gap-1 text-sm font-semibold'
const INPUT = 'rounded-md border border-slate-300 bg-white p-2 text-base font-normal'

export function EventFilters({ view, cityId, from, today, cities, onChange }) {
  const isFavorites = view === 'favorites'

  return (
    <div className="flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-end">
      <div role="group" aria-label="Show" className="flex gap-2 sm:mr-auto">
        <Button variant={isFavorites ? 'secondary' : 'primary'} aria-pressed={!isFavorites} onClick={() => onChange('view', '')}>
          All
        </Button>
        <Button variant={isFavorites ? 'primary' : 'secondary'} aria-pressed={isFavorites} onClick={() => onChange('view', 'favorites')}>
          Favourites
        </Button>
      </div>

      {!isFavorites && (
        <>
          <label className={`${FIELD} sm:w-60`}>
            City
            <select className={INPUT} value={cityId} onChange={(event) => onChange('cityId', event.target.value)}>
              <option value="">All cities</option>
              {/* A city from the link stays visible while the names load, or when they can't be loaded. */}
              {cityId && !cities.some((city) => city.cityId === cityId) && <option value={cityId}>{cityId}</option>}
              {cities.map((city) => (
                <option key={city.cityId} value={city.cityId}>{city.name}</option>
              ))}
            </select>
          </label>
          <label className={FIELD}>
            From
            <input
              className={INPUT}
              type="date"
              min={today}
              value={from}
              onChange={(event) => onChange('from', event.target.value)}
            />
          </label>
        </>
      )}
    </div>
  )
}
