import { useState } from 'react'
import { Button } from '../../../shared/ui'
import { useCities } from '../hooks/useCities'
import { useProviderSearch } from '../hooks/useProviderSearch'
import { useSearchCriteria } from '../hooks/useSearchCriteria'
import { FilterSidebar } from './FilterSidebar'
import { SearchBar } from './SearchBar'

// The Search module's one "smart" component: it connects the hooks to the presentation components
// and does nothing else. Layout = search bar on top, filters on the left, provider cards on the right.
// Every piece below can be changed or replaced on its own; this file only passes props between them.

export function SearchResults() {
  const { cities, status: citiesStatus } = useCities()
  const search = useSearchCriteria()
  const results = useProviderSearch(search.criteria)
  const [filtersOpen, setFiltersOpen] = useState(false) // small screens only; always visible from lg up

  const isLoading = results.status === 'loading'

  const handleApplyFilters = () => {
    search.applyFilters()
    setFiltersOpen(false)
  }

  return (
    <section aria-label="Search" className="flex flex-col gap-6">
      <h1 className="m-0">Find a room</h1>

      <SearchBar
        cities={cities}
        citiesLoading={citiesStatus === 'loading'}
        cityId={search.searchDraft.cityId}
        term={search.searchDraft.term}
        onCityChange={search.setCityId}
        onTermChange={search.setTerm}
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
      </div>
    </section>
  )
}
