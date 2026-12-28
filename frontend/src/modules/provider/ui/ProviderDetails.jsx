import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { toRoom } from '../../../shared/config/routes'
import { useSession } from '../../../shared/state/authStore'
import { useProviderRatings } from '../hooks/useProviderRatings'
import { useProviderRooms } from '../hooks/useProviderRooms'
import { RoomList } from './available-rooms/RoomList'
import { ProviderHeader } from './provider-header/ProviderHeader'
import { ReviewList } from './provider-reviews/ReviewList'
import { RatingGrid } from './rating-grid/RatingGrid'

// The provider page: the header across the top, then two columns. Rooms and reviews on the left, the rating statistics
// in a side panel on the right, like the booking panel on the room page. On a phone, one column: rooms, ratings, reviews.
// This component calls the hooks and puts the parts together; each part is in its own folder.

// Desktop: the ratings take the right column across both rows, so they sit next to the rooms and the reviews.
const COLUMNS = 'grid items-start gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(18rem,1fr)]'
const LEFT = 'min-w-0 lg:col-start-1'
const RIGHT = 'lg:sticky lg:top-24 lg:col-start-2 lg:row-span-2 lg:row-start-1'

const ROOM_FILTERS = ['keyword', 'roomTypes', 'amenities'] // the parts of a search that leave rooms out

export function ProviderDetails({ providerId }) {
  const navigate = useNavigate()
  // Sent by the search page: { name, logoUrl, subtitle, searchQuery }. Empty when the link was opened from somewhere else.
  const { state: provider } = useLocation()
  // The search in the link: ?cityId=…&checkIn=…&checkOut=…&amenities=…
  const [search, setSearch] = useSearchParams()
  const hasSearch = ['cityId', 'checkIn', 'checkOut'].every((field) => search.has(field))

  const { isSignedIn } = useSession()
  const ratings = useProviderRatings(providerId, isSignedIn)
  const rooms = useProviderRooms(providerId, hasSearch ? search.toString() : null)

  // Takes the filters out of the link, which makes useProviderRooms load again.
  const showAllRooms = () => {
    const everyRoom = new URLSearchParams(search)
    ROOM_FILTERS.forEach((field) => everyRoom.delete(field))
    setSearch(everyRoom, { replace: true, state: provider, preventScrollReset: true }) // stay at the room list
  }

  // The room page needs the same search to find the room.
  const viewDetails = (roomId) => navigate(`${toRoom(providerId, roomId)}?${search}`, { state: provider })

  return (
    <section aria-label="Provider" className="flex flex-col gap-8">
      <ProviderHeader
        name={provider?.name}
        logoUrl={provider?.logoUrl}
        subtitle={provider?.subtitle}
        ratings={ratings.ratings}
        searchQuery={provider?.searchQuery ?? search.toString()}
      />

      <div className={COLUMNS}>
        <div className={LEFT}>
          <RoomList
            rooms={rooms.rooms}
            status={rooms.status}
            errorMessage={rooms.errorMessage}
            hasSearch={hasSearch}
            checkIn={search.get('checkIn')}
            checkOut={search.get('checkOut')}
            isFiltered={ROOM_FILTERS.some((field) => search.has(field))}
            onShowAll={showAllRooms}
            onViewDetails={viewDetails}
            onRetry={rooms.reload}
          />
        </div>
        <div className={RIGHT}>
          <RatingGrid ratings={ratings.ratings} status={ratings.status} errorMessage={ratings.errorMessage} onRetry={ratings.reload} />
        </div>
        {/* The reviews come with the ratings: while those load or fail, or for a guest, the rating panel says so. */}
        {ratings.status === 'success' && (
          <div className={LEFT}>
            <ReviewList
              reviews={ratings.ratings.comments}
              totalReviews={ratings.ratings.totalReviews}
              hasMore={ratings.ratings.commentsCursor !== null}
              isLoadingMore={ratings.isLoadingMore}
              moreErrorMessage={ratings.moreErrorMessage}
              reviewsChanged={ratings.reviewsChanged}
              onLoadMore={ratings.loadMoreReviews}
              onCloseAll={ratings.clearReviewsChanged}
            />
          </div>
        )}
      </div>
    </section>
  )
}
