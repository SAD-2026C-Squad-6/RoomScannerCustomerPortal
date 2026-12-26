import { useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { useCities } from '../hooks/useCities'
import { useSearchCriteria } from '../hooks/useSearchCriteria'
import { toSearchParams } from '../services/searchService'
import { SearchBar } from './search-controls/SearchBar'

// The search box of the home page (#144): the same SearchBar, cities and criteria as the search page,
// not a second version. "Search" opens /search with the city, keyword and dates; it does not call
// submitSearch(), which would write the search into the home page's own link. With a dates error the
// SearchBar keeps the button off and says why, so the customer stays on the page.
export function HomeSearch() {
  const navigate = useNavigate()
  const { cities, status } = useCities()
  const search = useSearchCriteria()

  const openSearch = () => {
    if (search.datesError) return
    const query = new URLSearchParams(toSearchParams({ ...search.criteria, ...search.searchDraft })).toString()
    navigate(`${ROUTES.search}?${query}`)
  }

  return (
    <SearchBar
      cities={cities}
      citiesLoading={status === 'loading'}
      cityId={search.searchDraft.cityId}
      keyword={search.searchDraft.keyword}
      checkIn={search.searchDraft.checkIn}
      checkOut={search.searchDraft.checkOut}
      minCheckIn={search.minCheckIn}
      datesError={search.datesError}
      onCityChange={search.setCityId}
      onKeywordChange={search.setKeyword}
      onCheckInChange={search.setCheckIn}
      onCheckOutChange={search.setCheckOut}
      onSubmit={openSearch}
      isSearching={false}
    />
  )
}
