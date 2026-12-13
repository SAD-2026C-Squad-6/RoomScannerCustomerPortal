import { Link } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { Label } from '../../../../shared/ui'

// Presentation only: the provider's logo, name, "Hotel · Sydney, Australia" and rating, with a link back to Search.
// `searchQuery` is the search the customer came from.
// `ratings` is null while the ratings load or when they could not be loaded: the rating is then left out.

// "Rating: 4.6 / 5 (128 reviews)"
function ratingText({ overall, totalReviews }) {
  if (totalReviews === 0) return 'No ratings yet'
  return `Rating: ${overall.average.toFixed(1)} / 5 (${totalReviews} ${totalReviews === 1 ? 'review' : 'reviews'})`
}

export function ProviderHeader({ name = 'Accommodation provider', logoUrl, subtitle, ratings, searchQuery }) {
  return (
    <header className="flex flex-col gap-3">
      <Link to={`${ROUTES.search}?${searchQuery}`} className="text-sm font-semibold text-primary">← Back to Search</Link>
      <div className="flex items-center gap-4 rounded-lg border border-slate-300 bg-white p-5">
        {logoUrl && <img src={logoUrl} alt="" className="h-20 w-32 shrink-0 rounded-md object-cover" />}
        <div>
          <h1 className="m-0">{name}</h1>
          {subtitle && <p className="m-0 mt-1 text-gray-600">{subtitle}</p>}
          {ratings && <div className="mt-2"><Label>{ratingText(ratings)}</Label></div>}
        </div>
      </div>
    </header>
  )
}
