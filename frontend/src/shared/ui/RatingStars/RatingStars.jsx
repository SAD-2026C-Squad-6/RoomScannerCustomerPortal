import { useId } from 'react'

// Common UI (FE-M01): gold rating stars. Only a picture: the number next to them is what screen readers read.

const STAR = 'M12 2.5l2.9 6 6.6.9-4.8 4.6 1.2 6.5L12 17.4l-5.9 3.1 1.2-6.5-4.8-4.6 6.6-.9z'
const GLINT = 'M5 0l1.1 3.9L10 5 6.1 6.1 5 10 3.9 6.1 0 5l3.9-1.1z'

// A polished gold gradient, defined once per drawing so each star can use it.
function GoldDefs({ id }) {
  return (
    <defs>
      <linearGradient id={id} x1="0" y1="0" x2="1" y2="1">
        <stop offset="0" stopColor="var(--rs-metal-light)" />
        <stop offset="0.55" stopColor="var(--rs-metal-mid)" />
        <stop offset="1" stopColor="var(--rs-metal-dark)" />
      </linearGradient>
    </defs>
  )
}

function Glint({ style }) {
  return (
    <svg viewBox="0 0 10 10" className="rs-star-glint" style={style} aria-hidden="true">
      <path d={GLINT} fill="currentColor" />
    </svg>
  )
}

// One gold star with a glint, for the small "4.6 / 5" labels.
export function StarIcon({ size = 14 }) {
  const id = useId()
  return (
    <span className="rs-stars" style={{ fontSize: size }} aria-hidden="true">
      <svg width={size} height={size} viewBox="0 0 24 24">
        <GoldDefs id={id} />
        <path d={STAR} fill={`url(#${id})`} className="rs-star-gold" style={{ fill: `url(#${id})` }} />
      </svg>
      <Glint style={{ top: '-0.2em', right: '-0.25em' }} />
    </span>
  )
}

// Five stars, filled in gold up to `value` (0–5), with glints that twinkle one after another.
export function RatingStars({ value = 0, size = 20 }) {
  const id = useId()
  const percent = Math.max(0, Math.min(5, value)) * 20
  const row = (className, fill) =>
    [0, 1, 2, 3, 4].map((i) => (
      <svg key={i} width={size} height={size} viewBox="0 0 24 24" className="shrink-0" style={{ marginRight: size * 0.15 }}>
        <path d={STAR} className={className} fill={fill} style={fill ? { fill } : undefined} />
      </svg>
    ))
  const lit = Math.round(value) // glints only on the stars that are filled

  return (
    <span className="rs-stars" style={{ fontSize: size }} aria-hidden="true">
      <svg width="0" height="0" className="absolute">
        <GoldDefs id={id} />
      </svg>
      {row('rs-star-empty', 'currentColor')}
      <span className="rs-stars-fill" style={{ width: `${percent}%` }}>
        {row('rs-star-gold', `url(#${id})`)}
      </span>
      {Array.from({ length: lit }, (_, i) => (
        <Glint key={i} style={{ top: '-0.15em', left: `${i * 23 + 12}%`, animationDelay: `${i * 0.55}s` }} />
      ))}
    </span>
  )
}
