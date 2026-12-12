import { useParams } from 'react-router-dom'
import { ProviderRooms } from '../modules/provider'
import { RatingStats } from '../modules/rating'
import './TwoColumnPage.css'

// Provider page: the Provider module's rooms and the Rating module's statistics.
export function ProviderPage() {
  const { providerId } = useParams()
  return (
    <div className="two-column-page">
      <ProviderRooms providerId={providerId} />
      <RatingStats providerId={providerId} />
    </div>
  )
}
