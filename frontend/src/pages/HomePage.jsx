import { CityRibbon, ExploreLinks, FeaturedStays, HomeHero, HowItWorks, PremiumBand } from '../modules/home'
import { HomeSearch } from '../modules/search'

// The home page at "/": the hero with the Search module's search box, the city ribbon, featured stays,
// links to the main features, the steps and Premium.
export function HomePage() {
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
