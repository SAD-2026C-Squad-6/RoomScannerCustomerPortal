import { MembershipCard } from '../modules/membership'
import { AvatarUpload, ProfileForm } from '../modules/profile'
import { PageHeader } from '../shared/ui'

// Main content on the left, a side panel on the right; stacked below the md breakpoint.
const TWO_COLUMNS = 'grid items-start gap-6 md:grid-cols-[minmax(0,2fr)_minmax(16rem,1fr)]'

// Profile page (wireframe §04): the Profile module's form and photo, and the Membership module's card.
export function ProfilePage() {
  return (
    <>
      <PageHeader eyebrow="Account" title="My profile" description="Your details, your photo and your membership." />
      <div className={TWO_COLUMNS}>
        <ProfileForm />
        <div className="flex flex-col gap-6">
          <AvatarUpload />
          <MembershipCard />
        </div>
      </div>
    </>
  )
}
