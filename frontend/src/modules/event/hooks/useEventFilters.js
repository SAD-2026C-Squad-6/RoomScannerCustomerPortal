import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { toIsoDate } from '../../../shared/format/formatDate'

// Hook layer (FE-L03): the filters of the event list. They live in the page's link (/events?cityId=AU-SYD&from=2027-05-01
// or /events?view=favorites), so they are still there when the customer opens an event and goes back.

const isDay = (text) => /^\d{4}-\d{2}-\d{2}$/.test(text) && !Number.isNaN(Date.parse(`${text}T00:00`))

export function useEventFilters() {
  const [params, setParams] = useSearchParams()
  const [today] = useState(() => toIsoDate(new Date()))
  const from = params.get('from') ?? ''

  // `replace`: the browser's Back leaves the page, not one filter at a time. An empty filter leaves the link.
  const setFilter = (name, value) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        if (value) next.set(name, value)
        else next.delete(name)
        return next
      },
      { replace: true },
    )

  return {
    view: params.get('view') === 'favorites' ? 'favorites' : 'all',
    cityId: params.get('cityId') ?? '',
    from, // what the date field shows, also while the year is still being typed ("0002-05-01")
    fromDate: isDay(from) && from >= today ? from : '', // what the list uses: only a real day that is not in the past
    today,
    setFilter,
  }
}
