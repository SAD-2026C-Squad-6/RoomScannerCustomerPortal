import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { toProvider } from '../../../shared/config/routes'
import { useCities } from '../hooks/useCities'
import { useProviderSearch } from '../hooks/useProviderSearch'
import { useSearchCriteria } from '../hooks/useSearchCriteria'
import { cityLabel } from '../utils/cityLabels'
import { providerSubtitle } from '../utils/providerSummary'
import { Button, ErrorBox } from '../../../shared/ui'
import { FilterSidebar } from './search-controls/FilterSidebar'
import { SearchBar } from './search-controls/SearchBar'
import { LoadMore, ResultsEmpty, ResultsLoading } from './provider-results/ResultsStates'
import { ProviderGrid } from './provider-results/ProviderGrid'

// The Search module's one "smart" component: it connects the hooks to the presentation components
// and does nothing else. Layout = search bar on top, filters on the left, provider cards on the right.
// Every piece below can be changed or replaced on its own; this file only passes props between them.

export function SearchResults() {
  const navigate = useNavigate()
  const { cities, status: citiesStatus } = useCities()
  const search = useSearchCriteria()
  const results = useProviderSearch(search.criteria)
  const [filtersOpen, setFiltersOpen] = useState(false) // small screens only; always visible from lg up

  const isLoading = results.status === 'loading'
  const citiesById = Object.fromEntries(cities.map((city) => [city.cityId, city]))

  // Card subtitle: the searched city. The city always narrows the results and the response carries no city of its own.
  const locationLabel = cityLabel(citiesById[search.criteria.cityId])

  const handleApplyFilters = () => {
    search.applyFilters()
    setFiltersOpen(false)
  }

  // The provider page needs the same search (in the link) to list the matching rooms. The room API does not
  // return the provider's name or logo, so they travel in the router's state; both survive a reload.
  // searchQuery is in the state too, for "Back to Search": the provider page can take filters out of its own link.
  const openProvider = (provider) =>
    navigate(`${toProvider(provider.providerId)}?${search.searchQuery}`, {
      state: {
        name: provider.name,
        logoUrl: provider.logoUrl,
        subtitle: providerSubtitle(provider, locationLabel),
        searchQuery: search.searchQuery,
      },
    })

  return (
    <section aria-label="Search" className="flex flex-col gap-6">
      <h1 className="m-0">Find a room</h1>

      <SearchBar
        cities={cities}
        citiesLoading={citiesStatus === 'loading'}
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
        onSubmit={search.submitSearch}
        isSearching={isLoading}
      />

      <div className="flex flex-col gap-6 lg:flex-row lg:items-start">
        <div className="lg:w-60 lg:shrink-0">
          <Button
            variant="secondary"
            size="sm"
            className="lg:hidden"
            aria-expanded={filtersOpen}
            onClick={() => setFiltersOpen((open) => !open)}
          >
            {filtersOpen ? 'Hide filters' : 'Filters'}
          </Button>
          <FilterSidebar
            className={`${filtersOpen ? 'mt-4 flex' : 'hidden'} rounded-lg border border-slate-200 bg-gray-50 p-4 lg:mt-0 lg:flex`}
            filters={search.filtersDraft}
            onToggle={search.toggleFilter}
            onApply={handleApplyFilters}
            onClear={search.clearFilters}
            isApplying={isLoading}
          />
        </div>

        <div className="min-w-0 flex-1">
          {results.status === 'success' && (
            <p aria-live="polite" className="mt-0 mb-4 font-semibold">
              {`${results.providers.length}${results.hasMore ? '+' : ''} accommodation providers found`}
            </p>
          )}

          {isLoading && <ResultsLoading />}
          {results.status === 'error' && <ErrorBox message={results.errorMessage} onRetry={results.reload} />}
          {results.status === 'success' && results.providers.length === 0 && <ResultsEmpty />}
          {results.status === 'success' && results.providers.length > 0 && (
            <>
              <ProviderGrid
                providers={results.providers}
                locationLabel={locationLabel}
                onViewRooms={openProvider}
              />
              {/* A failed next page keeps the list; "Try again" asks for the same page. */}
              {results.errorMessage && (
                <div className="mt-4"><ErrorBox message={results.errorMessage} onRetry={results.loadMore} /></div>
              )}
              {results.hasMore && !results.errorMessage && <LoadMore onLoadMore={results.loadMore} isLoading={results.isLoadingMore} />}
            </>
          )}
        </div>
      </div>
    </section>
  )
}
