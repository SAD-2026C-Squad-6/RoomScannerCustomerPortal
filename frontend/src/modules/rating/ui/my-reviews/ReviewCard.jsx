import { formatDateRange } from '../../../../shared/format/formatDate'
import { Button } from '../../../../shared/ui'

// Presentation only: one of the customer's reviews (wireframe §08): hotel, stay dates, Overall stars and comment.
// `review.stay` is null when the booking is not known: the card then has no hotel name and no dates.
export function ReviewCard({ review, onEdit, onDelete }) {
  const { overall, comment, stay } = review
  const title = stay?.providerName ?? 'Your review'

  return (
    <article className="flex flex-col gap-2 rounded-lg border border-slate-300 bg-white p-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex flex-col gap-1">
          <h2 className="m-0 text-lg font-bold">{title}</h2>
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm">
            {stay && <span className="text-gray-600">{formatDateRange(stay.checkIn, stay.checkOut)}</span>}
            <span role="img" aria-label={`${overall} out of 5 stars`} className="text-amber-600">
              {'★'.repeat(overall) + '☆'.repeat(5 - overall)}
            </span>
          </div>
        </div>
        <div className="flex gap-2">
          <Button variant="secondary" size="sm" onClick={onEdit} aria-label={`Edit: ${title}`}>Edit</Button>
          <Button variant="secondary" size="sm" onClick={onDelete} aria-label={`Delete: ${title}`}>Delete</Button>
        </div>
      </div>
      {comment && <p className="m-0 break-words whitespace-pre-line">{comment}</p>}
    </article>
  )
}
