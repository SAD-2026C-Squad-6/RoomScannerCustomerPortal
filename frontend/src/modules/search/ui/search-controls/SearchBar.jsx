import { Button } from '../../../../shared/ui'
import { CitySelect } from './CitySelect'

// Presentation only: city dropdown + keyword box + "Search" button (wireframe, top row).
// Submitting (button or Enter) calls onSubmit; the parent decides what a search does.

export function SearchBar({ cities, citiesLoading, cityId, keyword, onCityChange, onKeywordChange, onSubmit, isSearching }) {
  const handleSubmit = (event) => {
    event.preventDefault()
    onSubmit()
  }

  return (
    <form role="search" onSubmit={handleSubmit} className="flex flex-col gap-3 sm:flex-row sm:items-end">
      <CitySelect cities={cities} value={cityId} onChange={onCityChange} disabled={citiesLoading} className="sm:w-72" />
      <label className="flex flex-1 flex-col gap-1 text-sm font-semibold">
        Hotel name or keyword
        <input
          className="rounded-md border border-slate-300 p-2 text-base font-normal"
          type="search"
          value={keyword}
          onChange={(event) => onKeywordChange(event.target.value)}
          placeholder="Enter hotel name or keyword"
        />
      </label>
      <Button type="submit" disabled={isSearching}>
        Search
      </Button>
    </form>
  )
}
