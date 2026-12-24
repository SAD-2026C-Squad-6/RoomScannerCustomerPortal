import { CityRibbon, FeaturedStays, HomeHero, HowItWorks, PremiumBand } from '../modules/home'

// The home page at "/": the hero with the search, the city ribbon, featured stays, the steps and Premium.
export function HomePage() {
  return (
    <>
      <HomeHero />
      <CityRibbon />
      <FeaturedStays />
      <HowItWorks />
      <PremiumBand />
    </>
  )
}
