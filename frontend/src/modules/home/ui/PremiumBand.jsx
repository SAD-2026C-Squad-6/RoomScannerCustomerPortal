import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { buttonClass } from '../../../shared/ui'
import { useReveal } from '../hooks/useReveal'
import { useTilt } from '../hooks/useTilt'

// Presentation only: the Premium invitation. A dark emerald block with a ring of gold light running round its edge,
// the benefits, and a gold member card that leans towards the mouse.

const PERKS = ['Regional events in every city we cover', 'Save the events you love', 'Places to stay suggested 2 months before']

export function PremiumBand() {
  const [ref, shown] = useReveal()
  const cardRef = useTilt(14)

  return (
    <section ref={ref} aria-labelledby="rs-premium-title" className="rs-home-section" data-shown={shown}>
      <div className="rs-premium-band">
        <div className="relative grid items-center gap-10 p-8 md:p-14 lg:grid-cols-[1.2fr_1fr]">
          <div>
            <p className="rs-home-eyebrow">RoomScanner Premium</p>
            <h2 id="rs-premium-title" className="m-0 text-4xl text-on-premium md:text-5xl">
              Never miss <span className="rs-logo-text">the moment</span>
            </h2>
            <ul className="m-0 mt-6 flex list-none flex-col gap-3 p-0 text-on-premium">
              {PERKS.map((perk) => (
                <li key={perk} className="flex items-center gap-3">
                  <span className="rs-perk-gem" aria-hidden="true" />
                  {perk}
                </li>
              ))}
            </ul>
            <Link to={ROUTES.premium} className={`${buttonClass('primary')} mt-8`}>Discover Premium</Link>
          </div>
          <div className="flex justify-center" aria-hidden="true">
            <div ref={cardRef} className="rs-member-card">
              <div className="rs-member-card-face">
                <span className="rs-member-card-chip" />
                <span className="rs-member-card-brand">RoomScanner</span>
                <span className="rs-member-card-tier">Premium</span>
                <span className="rs-member-card-line">Member since 2026</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  )
}
