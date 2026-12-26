import { RatingStars } from '../../../../shared/ui'

// Presentation only: one review, as a quote. Gold stars and the date, then the words. Used on the page and in the
// "All reviews" window; the list draws the lines between reviews.

// "2027-04-15T02:00:00Z" → "Apr 15, 2027"
const formatDay = (dateTime) =>
  new Date(dateTime).toLocaleDateString('en-US', { day: 'numeric', month: 'short', year: 'numeric' })

export function ReviewCard({ review }) {
  const { overallStars, comment, createdAt } = review

  return (
    <li className="py-5 first:pt-0 last:pb-0">
      <div className="flex items-center justify-between gap-3 text-sm">
        <span role="img" aria-label={`${overallStars} out of 5 stars`} className="inline-flex">
          <RatingStars value={overallStars} size={16} />
        </span>
        <span className="text-gray-600">{formatDay(createdAt)}</span>
      </div>
      {comment && (
        <blockquote className="m-0 mt-3 border-l-2 border-gold/60 pl-4 font-heading text-lg leading-snug text-gray-900 italic">
          {`“${comment}”`}
        </blockquote>
      )}
    </li>
  )
}
