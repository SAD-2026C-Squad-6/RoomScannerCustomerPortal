import { useReveal } from '../hooks/useReveal'
import { SectionTitle } from './SectionTitle'

// Presentation only: the three steps, each under a small gold arch. They rise in one after another
// when the section scrolls into view, and a gold line is drawn between them.

const STEPS = [
  { numeral: 'I', title: 'Find a room', text: 'Pick a city and your dates. Filter by type, room and amenities until it feels right.' },
  { numeral: 'II', title: 'Book it', text: 'Choose your rooms and pay securely online. The hotel then confirms your booking.' },
  { numeral: 'III', title: 'Enjoy your stay', text: 'Walk in, rest well, and tell other guests how it was with a review.' },
]

export function HowItWorks() {
  const [ref, shown] = useReveal()

  return (
    <section ref={ref} aria-labelledby="rs-steps-title" className="rs-home-section" data-shown={shown}>
      <SectionTitle id="rs-steps-title" eyebrow="How it works" title="Three steps to the door" />
      <ol className="rs-steps">
        {STEPS.map((step, index) => (
          <li key={step.numeral} className="rs-step" style={{ '--rs-delay': `${index * 160}ms` }}>
            <span className="rs-step-arch" aria-hidden="true">
              <span>{step.numeral}</span>
            </span>
            <h3 className="m-0 mt-5 text-2xl">{step.title}</h3>
            <p className="m-0 mt-2 text-gray-600">{step.text}</p>
          </li>
        ))}
      </ol>
    </section>
  )
}
