import { Navigate } from 'react-router-dom'
import { CityRibbon, ExploreLinks, FeaturedStays, HomeHero, HowItWorks, PremiumBand } from '../modules/home'
import { HomeSearch } from '../modules/search'
import { ROUTES } from '../shared/config/routes'
import { useSession } from '../shared/state/authStore'

// The home page at "/": the hero with the Search module's search box, the city ribbon, featured stays,
// links to the main features, the steps and Premium.
// It is made for customers: an admin who opens "/" (or clicks the logo) goes to the admin page (#134, agreed in #147).
export function HomePage() {
  const { role } = useSession()
  if (role === 'ADMIN') return <Navigate to={ROUTES.admin} replace />
  return (
    <>
      <HomeHero search={<HomeSearch />} />
      <CityRibbon />
      <FeaturedStays />
      <ExploreLinks />
      <HowItWorks />
      <PremiumBand />
    </>
  )
}
