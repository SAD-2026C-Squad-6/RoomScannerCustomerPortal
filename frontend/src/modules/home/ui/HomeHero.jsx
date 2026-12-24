import { useHomeVisitor } from '../hooks/useHomeVisitor'
import { HeroScene } from './HeroScene'

// The first screen of the home page: the title with gold light running through it, the search box,
// and the 3D hotel scene on the right. The search box belongs to the Search module (HomeSearch); a module
// never imports another, so the page passes it in as `search` and the hero only gives it its glass panel.
export function HomeHero({ search }) {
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
          {search && <div className="rs-hero-search">{search}</div>}
        </div>
        <HeroScene />
      </div>
    </section>
  )
}
