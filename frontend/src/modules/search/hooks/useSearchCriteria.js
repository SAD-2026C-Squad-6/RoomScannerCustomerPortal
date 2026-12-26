import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { defaultStayDates, stayDatesError, toIsoDate } from '../../../shared/format/formatDate'
import { fromSearchParams, toSearchParams } from '../services/searchService'
import { DEFAULT_CITY_ID, EMPTY_FILTERS, MAX_NIGHTS } from '../constants/searchOptions'

// Hook layer (FE-L03): what the customer is typing and ticking, and what was actually submitted.
//
// Two separate drafts, two separate buttons (wireframe):
//   • city + keyword + dates → "Search" button        → submitSearch()
//   • the checkboxes         → "Apply filters" button → applyFilters()
// Nothing is sent while the customer is still typing or ticking: only `criteria` (the submitted
// copy) changes when a button is pressed, and useProviderSearch reacts to that.
// Each button submits its own draft and keeps the other part as last submitted.
//
// The submitted search is also in the page's link (/search?cityId=…), so going back to this page keeps it,
// and an event notification can open the page with its city selected.

// The search and the filters in the link. No city, or dates that are missing or in the past: the defaults.
function readLink(query, today) {
  const { providerTypes, roomTypes, amenities, cityId, keyword, checkIn, checkOut } = fromSearchParams(query)
  const dates = { checkIn, checkOut }
  const datesAreFine = !stayDatesError(dates, { today, maxNights: MAX_NIGHTS })
  return {
    search: { cityId: cityId ?? DEFAULT_CITY_ID, keyword, ...(datesAreFine ? dates : defaultStayDates()) },
    filters: { providerTypes, roomTypes, amenities },
  }
}

export function useSearchCriteria() {
  const [params, setParams] = useSearchParams()
  const link = params.toString()
  const [today] = useState(() => toIsoDate(new Date()))
  const [opened] = useState(() => readLink(link, today)) // what the page opens with
  const [searchDraft, setSearchDraft] = useState(opened.search)
  const [filtersDraft, setFiltersDraft] = useState(opened.filters)
  const [criteria, setCriteria] = useState({ ...opened.search, ...opened.filters })
  const knownLink = useRef(link) // the last link we read or wrote

  // A link we did not write was opened while the page is already on screen (a notification, or "Search" in the
  // menu): start again from that link.
  useEffect(() => {
    if (link === knownLink.current) return
    knownLink.current = link
    const { search, filters } = readLink(link, today)
    setSearchDraft(search)
    setFiltersDraft(filters)
    setCriteria({ ...search, ...filters })
  }, [link, today])

  // Runs a search and writes it in the link. `replace`: the browser's Back leaves the page, not one search at a time.
  const submit = (next) => {
    const query = new URLSearchParams(toSearchParams(next)).toString()
    knownLink.current = query
    setCriteria(next)
    setParams(query, { replace: true })
  }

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
    if (!datesError) submit({ ...criteria, ...searchDraft })
  }
  const applyFilters = () => submit({ ...criteria, ...filtersDraft })

  return {
    searchDraft,
    filtersDraft,
    criteria,
    // The submitted search as a query string, for the link to the provider page and back.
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
