import { useProfileSummary } from '../hooks/useProfileSummary'

// Shows nothing: it keeps the header's email and avatar loaded while a customer is signed in.
export function ProfileSummary() {
  useProfileSummary()
  return null
}
