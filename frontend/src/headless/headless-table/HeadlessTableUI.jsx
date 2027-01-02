import { Button } from '../../shared/ui'
import { useHeadlessTable } from './useHeadlessTable'

// Headless table (FE-U01): one list behaviour, any look. The business module decides how one row looks by passing
// a RowTemplate; this file only decides how the rows are laid out, and how "Load more" works.
//   RowTemplate  a component that receives { item, actions, context } and renders ONE item
//   rowActions   the module's functions, handed to every row unchanged (e.g. { onEdit, onDelete })
//   rowContext   data shared by every row (e.g. the searched city)
//   layout       'grid' (cards side by side) | 'list' (one row under the other)
//   emptyText    shown instead of the list when there is no item (text, or a small block); nothing when left out
//   label        the list's accessible name
//   loadMore     optional: { hasMore, isLoading, onLoadMore, loadingText, errorMessage } from the module's hook.
//                The table draws the button and the error; the module's hook still loads the next page.

const LAYOUTS = {
  grid: 'm-0 grid list-none grid-cols-1 gap-4 p-0 sm:grid-cols-2 xl:grid-cols-3',
  list: 'm-0 flex list-none flex-col gap-3 p-0',
}

// The "Load more" button and its error line. It holds no state: it only draws what the module's hook gives,
// and calls the module's onLoadMore when clicked.
function LoadMore({ hasMore, isLoading, onLoadMore, loadingText = 'Loading more…', errorMessage }) {
  return (
    <>
      {errorMessage && (
        <p role="alert" className="m-0 text-center text-danger">
          {errorMessage}
        </p>
      )}
      {hasMore && (
        <Button variant="secondary" className="self-center" onClick={onLoadMore} disabled={isLoading}>
          {isLoading ? loadingText : 'Load more'}
        </Button>
      )}
    </>
  )
}

export function HeadlessTableUI({
  data,
  getKey,
  RowTemplate,
  rowActions,
  rowContext = {},
  layout = 'grid',
  emptyText = null,
  label,
  loadMore,
}) {
  const { rows, isEmpty } = useHeadlessTable({ data, getKey, rowActions })

  // Empty only when no page is left: with more pages, the button still shows under an empty list.
  if (isEmpty && !loadMore?.hasMore) {
    return (
      <>
        {emptyText && (
          <div className="m-0 rounded-2xl border border-dashed border-slate-300 p-6 text-center text-gray-600">
            {emptyText}
          </div>
        )}
        {loadMore && <LoadMore {...loadMore} />}
      </>
    )
  }

  return (
    <>
      {/* An unknown layout name falls back to the grid. */}
      <ul aria-label={label} className={LAYOUTS[layout] ?? LAYOUTS.grid}>
        {rows.map(({ key, item, actions }) => (
          // The template fills the whole cell, so a narrow card doesn't shrink.
          <li key={key} className="flex *:min-w-0 *:flex-1">
            <RowTemplate item={item} actions={actions} context={rowContext} />
          </li>
        ))}
      </ul>
      {loadMore && <LoadMore {...loadMore} />}
    </>
  )
}
