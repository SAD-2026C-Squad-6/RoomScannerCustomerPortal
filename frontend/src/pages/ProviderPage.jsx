import { useParams } from 'react-router-dom'
import { ProviderDetails } from '../modules/provider'

export function ProviderPage() {
  const { providerId } = useParams()
  return <ProviderDetails providerId={providerId} />
}
