import { cityLabel } from '../../utils/cityLabels'

// Presentation only: a labelled dropdown of cities ("Ho Chi Minh City, Vietnam").
// Gets the list and the chosen id as props; knows nothing about where they come from.

export function CitySelect({ cities, value, onChange, disabled = false, className = '' }) {
  return (
    <label className={`flex flex-col gap-1 text-sm font-semibold ${className}`}>
      City
      <select
        className="rounded-md border border-slate-300 bg-white p-2 text-base font-normal"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        disabled={disabled}
      >
        {/* While the list loads (or if it fails), keep the chosen value visible so the select is never blank. */}
        {!cities.some((city) => city.cityId === value) && <option value={value}>{value}</option>}
        {cities.map((city) => (
          <option key={city.cityId} value={city.cityId}>
            {cityLabel(city)}
          </option>
        ))}
      </select>
    </label>
  )
}
