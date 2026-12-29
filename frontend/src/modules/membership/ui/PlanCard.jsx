import { Label } from '../../../shared/ui'

// One plan with its features; `children` is the label or button for the customer's situation.
// tone 'premium' is the dark emerald card with gold, the one dark block of the page (as Premium is everywhere).
// Only a current Premium plan gets the gold ring: for a Standard member the gold must lead to Premium, not to Standard.

const TONES = {
  standard: 'border-slate-200 bg-white',
  premium: 'border-gold/60 bg-premium text-on-premium [--rs-heading:var(--rs-band-gold)]',
}

export function PlanCard({ name, price, features, isCurrent, tone = 'standard', children }) {
  const isPremium = tone === 'premium'
  return (
    <section
      aria-label={name}
      className={`relative flex flex-col gap-5 rounded-2xl border p-6 shadow-[0_1px_3px_rgb(0_0_0/0.05)] md:p-8 ${TONES[tone]} ${isCurrent && isPremium ? 'ring-2 ring-gold/70 ring-offset-2 ring-offset-[var(--rs-bg)]' : ''}`}
    >
      <div className="flex items-center justify-between gap-3">
        <h2 className="m-0">{name}</h2>
        {isCurrent && <Label tone="success">Current plan</Label>}
      </div>
      <p className={`m-0 font-heading text-4xl font-bold ${isPremium ? 'text-gold' : 'text-gray-900'}`}>{price}</p>
      <ul className={`m-0 flex flex-col gap-2.5 border-t pt-5 pl-0 ${isPremium ? 'border-gold/25' : 'border-slate-200'}`}>
        {features.map((feature) => (
          <li key={feature} className="flex list-none items-start gap-2.5">
            <CheckIcon className={isPremium ? 'text-gold' : 'text-primary'} />
            {feature}
          </li>
        ))}
      </ul>
      {children}
    </section>
  )
}

const CheckIcon = ({ className }) => (
  <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" className={`mt-0.5 shrink-0 ${className}`}>
    <path d="M5 12.5l4.5 4.5L19 7.5" />
  </svg>
)
