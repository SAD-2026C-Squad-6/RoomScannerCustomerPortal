import { useHomeCities } from '../hooks/useHomeCities'
import { useHomeVisitor } from '../hooks/useHomeVisitor'
import { HeroScene } from './HeroScene'
import { HeroSearch } from './HeroSearch'

// The first screen of the home page: an emerald band edge to edge, the title with gold light running through it,
// the search, and the 3D hotel scene on the right.
export function HomeHero() {
  const { cities, status } = useHomeCities()
  const { isCustomer } = useHomeVisitor()

  return (
    <section aria-labelledby="rs-home-title" className="rs-bleed rs-hero -mt-8 md:-mt-12">
      <div className="rs-hero-aurora" aria-hidden="true" />
      <div className="rs-container relative grid items-center gap-10 py-14 md:py-20 lg:grid-cols-[1.15fr_1fr]">
        <div className="rs-hero-copy">
          <p className="rs-hero-eyebrow">{isCustomer ? 'Welcome back' : 'Hotels · Resorts · Hostels — Vietnam & Australia'}</p>
          <h1 id="rs-home-title" className="rs-hero-title">
            Every stay begins
            <span className="rs-logo-text block">at the door.</span>
          </h1>
          <p className="rs-hero-lead">
            Compare real prices, book in a few clicks and walk into a room that feels like it was waiting for you.
          </p>
          <HeroSearch cities={cities} citiesLoading={status === 'loading'} />
        </div>
        <HeroScene />
      </div>
    </section>
  )
}
