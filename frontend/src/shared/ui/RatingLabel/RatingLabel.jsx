import { StarIcon } from '../RatingStars/RatingStars'

// Common UI (FE-M01): an average rating with a gold star, "★ 4.6 / 5", or "No ratings yet" when it is null.
export function RatingLabel({ rating }) {
  if (rating == null) {
    return <span className="inline-block rounded-full border border-slate-200 bg-gray-100 px-2.5 py-0.5 text-xs font-semibold tracking-wide text-gray-700">No ratings yet</span>
  }
  return (
    <span className="inline-flex items-center gap-1.5 rounded-full border border-gold/50 bg-gray-50 px-2.5 py-0.5 text-xs font-semibold tracking-wide text-gray-900">
      <StarIcon size={13} />
      {`${rating.toFixed(1)} / 5`}
    </span>
  )
}
