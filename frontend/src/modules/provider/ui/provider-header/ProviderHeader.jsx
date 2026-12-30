import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { initialsOf } from '../../../../shared/format/initials'
import { ArchFrame, HotelArt, RatingLabel } from '../../../../shared/ui'

// Presentation only: the top of the page, without a box. The logo in an arch, "Hotel · Sydney, Australia" in small gold
// letters, the name, and the rating with a link down to the reviews. A link back to Search sits above.
// `searchQuery` is the search the customer came from.
// `ratings` is null while the ratings load or when they could not be loaded: the rating is then left out.

// "(128 reviews)"
const reviewCount = (total) => `(${total} ${total === 1 ? 'review' : 'reviews'})`

export function ProviderHeader({ name = 'Accommodation provider', logoUrl, subtitle, ratings, searchQuery }) {
  const { search, state } = useLocation()

  return (
    <header className="flex flex-col gap-5 border-b border-slate-200 pb-8">
      <Link to={`${ROUTES.search}?${searchQuery}`} className="text-sm font-semibold text-primary">← Back to Search</Link>
      <div className="flex flex-wrap items-center gap-6">
        {logoUrl && <HotelPicture key={logoUrl} name={name} logoUrl={logoUrl} />}
        <div className="flex min-w-0 flex-col gap-2">
          {subtitle && <p className="m-0 text-xs font-semibold tracking-[0.22em] text-primary uppercase">{subtitle}</p>}
          <h1 className="m-0">{name}</h1>
          {ratings && (
            <div className="flex items-center gap-2 text-sm">
              <RatingLabel rating={ratings.overall.average} />
              {ratings.totalReviews > 0 && (
                // A plain <a> would drop the router state, which holds the provider's name and logo.
                <Link
                  to={{ search, hash: '#reviews' }}
                  state={state}
                  className="font-semibold text-gray-600 underline-offset-4 hover:underline"
                >
                  {reviewCount(ratings.totalReviews)}
                </Link>
              )}
            </div>
          )}
        </div>
      </div>
    </header>
  )
}

// The hotel's picture, or the drawn hotel with its initials when the picture can't be loaded, as on the search page.
// Empty `alt`: the name is next to it.
function HotelPicture({ name, logoUrl }) {
  const [hasFailed, setHasFailed] = useState(false)
  return (
    <ArchFrame className="h-32 w-48 shrink-0">
      {hasFailed ? <HotelArt initials={initialsOf(name)} /> : <img src={logoUrl} alt="" onError={() => setHasFailed(true)} className="object-cover" />}
    </ArchFrame>
  )
}
