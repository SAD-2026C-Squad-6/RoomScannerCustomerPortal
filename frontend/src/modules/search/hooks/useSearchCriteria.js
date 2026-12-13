import { useState } from 'react'
import { DEFAULT_CITY_ID, EMPTY_FILTERS } from '../constants/searchOptions'

// Hook layer (FE-L03): what the customer is typing and ticking, and what was actually submitted.
//
// Two separate drafts, two separate buttons (wireframe):
//   • city + keyword  → "Search" button        → submitSearch()
//   • the checkboxes  → "Apply filters" button → applyFilters()
// Nothing is sent while the customer is still typing or ticking: only `criteria` (the submitted
// copy) changes when a button is pressed, and useProviderSearch reacts to that.
// Each button submits its own draft and keeps the other part as last submitted.

const NO_SEARCH = { cityId: DEFAULT_CITY_ID, term: '' }

export function useSearchCriteria(initial = {}) {
  const [searchDraft, setSearchDraft] = useState({ ...NO_SEARCH, ...initial.search })
  const [filtersDraft, setFiltersDraft] = useState({ ...EMPTY_FILTERS, ...initial.filters })
  const [criteria, setCriteria] = useState({ ...searchDraft, ...filtersDraft })

  const setCityId = (cityId) => setSearchDraft((draft) => ({ ...draft, cityId }))
  const setTerm = (term) => setSearchDraft((draft) => ({ ...draft, term }))

  // groupKey: 'roomTypes' | 'services' (see FILTER_GROUPS)
  const toggleFilter = (groupKey, value) =>
    setFiltersDraft((draft) => {
      const current = draft[groupKey] ?? []
      const next = current.includes(value) ? current.filter((item) => item !== value) : [...current, value]
      return { ...draft, [groupKey]: next }
    })

  const clearFilters = () => setFiltersDraft(EMPTY_FILTERS)

  const submitSearch = () => setCriteria((current) => ({ ...current, ...searchDraft }))
  const applyFilters = () => setCriteria((current) => ({ ...current, ...filtersDraft }))

  return {
    searchDraft,
    filtersDraft,
    criteria,
    setCityId,
    setTerm,
    toggleFilter,
    clearFilters,
    submitSearch,
    applyFilters,
  }
}
