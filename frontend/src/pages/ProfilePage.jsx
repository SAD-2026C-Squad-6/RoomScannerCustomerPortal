import { MembershipCard } from '../modules/membership'
import { ProfileForm } from '../modules/profile'

// Main content on the left, a side panel on the right; stacked below the md breakpoint.
const TWO_COLUMNS = 'grid items-start gap-6 md:grid-cols-[minmax(0,2fr)_minmax(16rem,1fr)]'

// Profile page (wireframe §04): the Profile module's form and the Membership module's card.
export function ProfilePage() {
  return (
    <div className={TWO_COLUMNS}>
      <ProfileForm />
      <MembershipCard />
    </div>
  )
}
