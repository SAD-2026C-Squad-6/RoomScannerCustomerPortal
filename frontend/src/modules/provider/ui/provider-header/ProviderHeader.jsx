import { Link } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { ArchFrame, RatingLabel } from '../../../../shared/ui'

// Presentation only: the provider's logo, name, "Hotel · Sydney, Australia" and rating, with a link back to Search.
// `searchQuery` is the search the customer came from.
// `ratings` is null while the ratings load or when they could not be loaded: the rating is then left out.

// "(128 reviews)"
const reviewCount = (total) => `(${total} ${total === 1 ? 'review' : 'reviews'})`

export function ProviderHeader({ name = 'Accommodation provider', logoUrl, subtitle, ratings, searchQuery }) {
  return (
    <header className="flex flex-col gap-3">
      <Link to={`${ROUTES.search}?${searchQuery}`} className="text-sm font-semibold text-primary">← Back to Search</Link>
      <div className="flex items-center gap-4 rounded-lg border border-slate-300 bg-white p-5">
        {logoUrl && (
          <ArchFrame className="h-24 w-36 shrink-0">
            <img src={logoUrl} alt="" className="object-cover" />
          </ArchFrame>
        )}
        <div>
          <h1 className="m-0">{name}</h1>
          {subtitle && <p className="m-0 mt-1 text-gray-600">{subtitle}</p>}
          {ratings && (
            <div className="mt-2 flex items-center gap-2 text-sm text-gray-600">
              <RatingLabel rating={ratings.overall.average} />
              {ratings.totalReviews > 0 && <span>{reviewCount(ratings.totalReviews)}</span>}
            </div>
          )}
        </div>
      </div>
    </header>
  )
}
