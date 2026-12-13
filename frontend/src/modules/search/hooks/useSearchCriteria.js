import { useState } from 'react'
import { defaultStayDates, stayDatesError, toIsoDate } from '../../../shared/format/formatDate'
import { toSearchParams } from '../services/searchService'
import { DEFAULT_CITY_ID, EMPTY_FILTERS, MAX_NIGHTS } from '../constants/searchOptions'

// Hook layer (FE-L03): what the customer is typing and ticking, and what was actually submitted.
//
// Two separate drafts, two separate buttons (wireframe):
//   • city + keyword + dates → "Search" button        → submitSearch()
//   • the checkboxes         → "Apply filters" button → applyFilters()
// Nothing is sent while the customer is still typing or ticking: only `criteria` (the submitted
// copy) changes when a button is pressed, and useProviderSearch reacts to that.
// Each button submits its own draft and keeps the other part as last submitted.

const defaultSearch = () => ({ cityId: DEFAULT_CITY_ID, keyword: '', ...defaultStayDates() })

export function useSearchCriteria(initial = {}) {
  const [today] = useState(() => toIsoDate(new Date()))
  const [searchDraft, setSearchDraft] = useState(() => ({ ...defaultSearch(), ...initial.search }))
  const [filtersDraft, setFiltersDraft] = useState({ ...EMPTY_FILTERS, ...initial.filters })
  const [criteria, setCriteria] = useState({ ...searchDraft, ...filtersDraft })

  const setCityId = (cityId) => setSearchDraft((draft) => ({ ...draft, cityId }))
  const setKeyword = (keyword) => setSearchDraft((draft) => ({ ...draft, keyword }))
  const setCheckIn = (checkIn) => setSearchDraft((draft) => ({ ...draft, checkIn }))
  const setCheckOut = (checkOut) => setSearchDraft((draft) => ({ ...draft, checkOut }))
  const datesError = stayDatesError(searchDraft, { today, maxNights: MAX_NIGHTS })

  // groupKey: 'providerTypes' | 'roomTypes' | 'amenities' (see FILTER_GROUPS)
  const toggleFilter = (groupKey, value) =>
    setFiltersDraft((draft) => {
      const current = draft[groupKey] ?? []
      const next = current.includes(value) ? current.filter((item) => item !== value) : [...current, value]
      return { ...draft, [groupKey]: next }
    })

  const clearFilters = () => setFiltersDraft(EMPTY_FILTERS)

  const submitSearch = () => {
    if (!datesError) setCriteria((current) => ({ ...current, ...searchDraft }))
  }
  const applyFilters = () => setCriteria((current) => ({ ...current, ...filtersDraft }))

  return {
    searchDraft,
    filtersDraft,
    criteria,
    // The submitted search as a query string, for the link to the provider page.
    searchQuery: new URLSearchParams(toSearchParams(criteria)).toString(),
    setCityId,
    setKeyword,
    setCheckIn,
    setCheckOut,
    datesError,
    minCheckIn: today,
    toggleFilter,
    clearFilters,
    submitSearch,
    applyFilters,
  }
}
