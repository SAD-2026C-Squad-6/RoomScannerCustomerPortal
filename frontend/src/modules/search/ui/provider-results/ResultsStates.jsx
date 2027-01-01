import { useEffect, useRef } from 'react'
import { byHand } from '../../../../shared/http/session'
import { Button } from '../../../../shared/ui'

// Presentation only: the non-happy states of the results area (wireframe: loading more, empty state).
// The error box is the shared ErrorBox. Each one is a tiny component so a page can mix and match them.

export function ResultsLoading() {
  return (
    <p role="status" className="rounded-lg border border-dashed border-slate-300 p-6 text-center text-gray-600">
      Loading providers…
    </p>
  )
}

export function ResultsEmpty() {
  return (
    <div className="rounded-lg border border-dashed border-slate-300 p-6 text-center text-gray-600">
      No stays match your search. Try another city or fewer filters.
    </div>
  )
}

// Lazy loading: asks for the next page when the end of the list is nearly on screen (300px before).
// The button does the same for keyboard users.
export function LoadMore({ onLoadMore, isLoading }) {
  const endOfList = useRef(null)

  useEffect(() => {
    const observer = new IntersectionObserver(([entry]) => entry.isIntersecting && onLoadMore(), { rootMargin: '300px' })
    observer.observe(endOfList.current)
    return () => observer.disconnect()
  }, [onLoadMore])

  return (
    <div ref={endOfList} className="mt-4 text-center">
      <Button variant="secondary" onClick={byHand(onLoadMore)} disabled={isLoading}>
        {isLoading ? 'Loading more providers…' : 'Load more providers'}
      </Button>
    </div>
  )
}
