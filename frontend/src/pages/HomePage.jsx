import { CityRibbon, ExploreLinks, FeaturedStays, HomeHero, HowItWorks, PremiumBand } from '../modules/home'

// The home page at "/": the hero with the search, the city ribbon, featured stays, links to the main features, the steps and Premium.
export function HomePage() {
  return (
    <>
      <HomeHero />
      <CityRibbon />
      <FeaturedStays />
      <ExploreLinks />
      <HowItWorks />
      <PremiumBand />
    </>
  )
}
