import { Link } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { useHomeVisitor } from '../hooks/useHomeVisitor'
import { useReveal } from '../hooks/useReveal'
import { SectionTitle } from './SectionTitle'

// Presentation only: three doors to the main features. Search and events for everyone;
// the third is "My bookings" for a customer and "Create an account" for a guest. An admin gets only the first two.

const ICONS = {
  search: <><circle cx="13" cy="13" r="7" /><path d="M18.5 18.5l6 6" /></>,
  events: <><rect x="5" y="7" width="20" height="18" rx="2" /><path d="M5 12h20M10 4v5M20 4v5M10 17h3M17 17h3M10 21h3" /></>,
  bookings: <><path d="M7 4h16v22l-8-5-8 5z" /><path d="M11 10h8M11 14h5" /></>,
  account: <><circle cx="15" cy="11" r="5" /><path d="M6 26a9 9 0 0 1 18 0" /></>,
}

function Door({ to, icon, title, text, tag, index }) {
  return (
    <li className="rs-door" style={{ '--rs-delay': `${index * 120}ms` }}>
      <Link to={to} className="rs-door-link">
        <span className="rs-door-icon" aria-hidden="true">
          <svg viewBox="0 0 30 30" width="28" height="28" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round">
            {ICONS[icon]}
          </svg>
        </span>
        <span className="flex items-center gap-2">
          <span className="font-heading text-2xl font-semibold text-gray-900">{title}</span>
          {tag && <span className="rs-door-tag">{tag}</span>}
        </span>
        <span className="text-gray-600">{text}</span>
        <span className="rs-stay-link mt-auto">
          Open
          <span aria-hidden="true">→</span>
        </span>
      </Link>
    </li>
  )
}

export function ExploreLinks() {
  const { isCustomer, isGuest } = useHomeVisitor()
  const [ref, shown] = useReveal()

  const third = isCustomer
    ? { to: ROUTES.myBookings, icon: 'bookings', title: 'My bookings', text: 'Your stays, payments and cancellations in one place.' }
    : isGuest && { to: ROUTES.register, icon: 'account', title: 'Create an account', text: 'Sign up free to book rooms and keep your stays together.' }

  return (
    <section ref={ref} aria-labelledby="rs-explore-title" className="rs-home-section" data-shown={shown}>
      <SectionTitle id="rs-explore-title" eyebrow="Explore" title="Where would you like to go?" />
      <ul className={`m-0 grid list-none gap-6 p-0 ${third ? 'md:grid-cols-3' : 'md:grid-cols-2'}`}>
        <Door index={0} to={ROUTES.search} icon="search" title="Find a stay" text="Hotels, resorts and hostels in Vietnam and Australia, with real prices for your dates." />
        <Door index={1} to={ROUTES.events} icon="events" title="Regional events" tag="Premium" text="Festivals and shows in the cities we cover, so you can plan your stay around them." />
        {third && <Door index={2} {...third} />}
      </ul>
    </section>
  )
}
