import { Link } from 'react-router-dom'
import { buttonClass } from '../../../shared/ui'
import { useFeaturedStays } from '../hooks/useFeaturedStays'
import { useHomeCities } from '../hooks/useHomeCities'
import { useReveal } from '../hooks/useReveal'
import { searchLink } from '../utils/homeLinks'
import { SectionTitle } from './SectionTitle'
import { StayCard } from './StayCard'

// The three best rated stays in the featured city. While they load, three shimmering cards hold their place.
// If the search fails or finds nothing, the section steps aside: the home page never shows an error box here.
export function FeaturedStays() {
  const { providers, status, stay } = useFeaturedStays()
  const { cities } = useHomeCities()
  const [ref, shown] = useReveal()
  const city = cities.find((item) => item.cityId === stay.cityId)
  const cityName = city?.name ?? 'Ho Chi Minh City'

  if (status === 'error' || (status === 'success' && providers.length === 0)) return null

  return (
    <section ref={ref} aria-labelledby="rs-featured-title" className="rs-home-section" data-shown={shown}>
      <SectionTitle id="rs-featured-title" eyebrow={`Featured in ${cityName}`} title="Stays our guests love">
        Hand-picked by their ratings, ready for your dates.
      </SectionTitle>
      {status === 'loading' ? (
        <div role="status" aria-label="Loading featured stays" className="grid gap-8 md:grid-cols-3">
          {[0, 1, 2].map((i) => <div key={i} className="rs-skeleton h-96 rounded-3xl" />)}
        </div>
      ) : (
        <div className="grid gap-8 md:grid-cols-3">
          {providers.map((provider, index) => (
            <StayCard key={provider.providerId} provider={provider} cityName={cityName} stay={stay} index={index} />
          ))}
        </div>
      )}
      <div className="mt-10 text-center">
        <Link to={searchLink(stay)} className={buttonClass('secondary')}>See every stay in {cityName}</Link>
      </div>
    </section>
  )
}
