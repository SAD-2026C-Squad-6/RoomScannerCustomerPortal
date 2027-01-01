import { Button } from '../../../../shared/ui'
import { CitySelect } from './CitySelect'

// Presentation only: city dropdown + keyword box + stay dates + "Search" button (wireframe, top row).
// The dates are not on the wireframe: the contract needs them, and "rooms left" depends on them.
// Submitting (button or Enter) calls onSubmit; the parent decides what a search does.

const FIELD = 'flex flex-col gap-1 text-sm font-semibold'
const INPUT = 'rounded-md border border-slate-300 bg-white p-2 text-base font-normal'

export function SearchBar({
  cities,
  citiesStatus,
  cityId,
  keyword,
  checkIn,
  checkOut,
  minCheckIn,
  datesError,
  onCityChange,
  onKeywordChange,
  onCheckInChange,
  onCheckOutChange,
  onSubmit,
  isSearching,
}) {
  const handleSubmit = (event) => {
    event.preventDefault()
    onSubmit()
  }

  return (
    <form role="search" onSubmit={handleSubmit} className="flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-end">
      <CitySelect cities={cities} status={citiesStatus} value={cityId} onChange={onCityChange} className="sm:w-72" />
      <label className={`${FIELD} sm:min-w-60 sm:flex-1`}>
        Hotel name or keyword
        <input
          className={INPUT}
          type="search"
          value={keyword}
          onChange={(event) => onKeywordChange(event.target.value)}
          placeholder="Enter hotel name or keyword"
        />
      </label>
      <label className={FIELD}>
        Check-in
        <input
          className={INPUT}
          type="date"
          min={minCheckIn}
          value={checkIn}
          onChange={(event) => onCheckInChange(event.target.value)}
        />
      </label>
      <label className={FIELD}>
        Check-out
        <input
          className={INPUT}
          type="date"
          min={checkIn || minCheckIn}
          value={checkOut}
          onChange={(event) => onCheckOutChange(event.target.value)}
        />
      </label>
      <Button type="submit" disabled={isSearching || Boolean(datesError)}>
        Search
      </Button>
      {citiesStatus === 'error' && (
        <p role="alert" className="m-0 w-full text-sm text-danger">
          The cities can&apos;t be loaded. Reload the page.
        </p>
      )}
      {datesError && (
        <p role="alert" className="m-0 w-full text-sm text-danger">
          {datesError}
        </p>
      )}
    </form>
  )
}
