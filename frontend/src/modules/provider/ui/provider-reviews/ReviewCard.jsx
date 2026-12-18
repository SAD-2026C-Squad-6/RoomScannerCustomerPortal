// Presentation only: one review. Stars, date and text. Used on the page and in the "All reviews" window.

// "2027-04-15T02:00:00Z" → "Apr 15, 2027"
const formatDay = (dateTime) =>
  new Date(dateTime).toLocaleDateString('en-US', { day: 'numeric', month: 'short', year: 'numeric' })

export function ReviewCard({ review }) {
  const { overallStars, comment, createdAt } = review

  return (
    <li className="rounded-md border border-slate-200 p-4">
      <div className="flex items-center justify-between gap-3 text-sm">
        <span role="img" aria-label={`${overallStars} out of 5 stars`} className="text-amber-600">
          {'★'.repeat(overallStars) + '☆'.repeat(5 - overallStars)}
        </span>
        <span className="text-gray-600">{formatDay(createdAt)}</span>
      </div>
      {comment && <p className="m-0 mt-2 text-sm">{comment}</p>}
    </li>
  )
}
