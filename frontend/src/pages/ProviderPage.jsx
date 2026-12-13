import { useParams } from 'react-router-dom'
import { ProviderRooms } from '../modules/provider'
import { RatingStats } from '../modules/rating'

// Main content on the left, a side panel on the right; stacked below the md breakpoint.
const TWO_COLUMNS = 'grid items-start gap-6 md:grid-cols-[minmax(0,2fr)_minmax(16rem,1fr)]'

// Provider page: the Provider module's rooms and the Rating module's statistics.
export function ProviderPage() {
  const { providerId } = useParams()
  return (
    <div className={TWO_COLUMNS}>
      <ProviderRooms providerId={providerId} />
      <RatingStats providerId={providerId} />
    </div>
  )
}
