import { MembershipCard } from '../modules/membership'
import { ProfileForm } from '../modules/profile'
import './TwoColumnPage.css'

// Profile page (wireframe §04): the Profile module's form and the Membership module's card.
export function ProfilePage() {
  return (
    <div className="two-column-page">
      <ProfileForm />
      <MembershipCard />
    </div>
  )
}
