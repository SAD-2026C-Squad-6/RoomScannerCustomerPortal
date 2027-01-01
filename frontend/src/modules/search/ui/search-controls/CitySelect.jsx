import { cityLabel } from '../../utils/cityLabels'

// Presentation only: a labelled dropdown of cities ("Ho Chi Minh City, Vietnam").
// Gets the list, its status and the chosen id as props; knows nothing about where they come from.

// Shown instead of the list, so the customer never reads a code such as VN-HCM.
const WITHOUT_LIST = { loading: 'Loading cities…', error: 'City list unavailable' }

export function CitySelect({ cities, status, value, onChange, className = '' }) {
  return (
    <label className={`flex flex-col gap-1 text-sm font-semibold ${className}`}>
      City
      <select
        className="rounded-md border border-slate-300 bg-white p-2 text-base font-normal"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        disabled={status === 'loading'}
      >
        {/* The chosen city stays selected without the list, so a search still works. */}
        {!cities.some((city) => city.cityId === value) && <option value={value}>{WITHOUT_LIST[status] ?? value}</option>}
        {cities.map((city) => (
          <option key={city.cityId} value={city.cityId}>
            {cityLabel(city)}
          </option>
        ))}
      </select>
    </label>
  )
}
