import { Button } from '../../../../shared/ui'

// Presentation only: the non-happy states of the results area (wireframe: loading more, empty state)
// plus an error box. Each one is a tiny component so a page can mix and match them.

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

export function ResultsError({ message, onRetry }) {
  return (
    <div role="alert" className="mt-4 flex flex-col items-start gap-3 rounded-lg border border-danger p-4 text-danger">
      <span>{message || 'Something went wrong while searching.'}</span>
      {onRetry && (
        <Button variant="secondary" size="sm" onClick={onRetry}>
          Try again
        </Button>
      )}
    </div>
  )
}

export function LoadMore({ onClick, isLoading }) {
  return (
    <div className="mt-4 text-center">
      <Button variant="secondary" onClick={onClick} disabled={isLoading}>
        {isLoading ? 'Loading more providers…' : 'Load more providers'}
      </Button>
    </div>
  )
}
