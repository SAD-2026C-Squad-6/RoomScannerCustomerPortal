import { useFeaturedStays } from '../hooks/useFeaturedStays'
import { useTilt } from '../hooks/useTilt'

// Presentation only: the 2.5D picture beside the hero title. A grand hotel arch with lit windows,
// a gold ring turning around it, and two cards floating in front, each on its own depth,
// so the whole scene leans towards the mouse like a little diorama. Only decoration: hidden from screen readers.
// The rating card shows the real best rated stay of the featured section; until it has loaded, or when there is
// none, it says "Rated by real guests" with no number, so the page never shows a made-up score.

const WINDOWS = []
for (let row = 0; row < 3; row++) {
  for (let col = 0; col < 4; col++) {
    WINDOWS.push({ x: 92 + col * 34, y: 150 + row * 46, delay: ((row * 4 + col) * 0.73) % 5 })
  }
}

function Facade() {
  return (
    <svg viewBox="0 0 320 380" className="rs-scene-facade" aria-hidden="true">
      <defs>
        <linearGradient id="rs-home-metal" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="var(--rs-metal-light)" />
          <stop offset="0.5" stopColor="var(--rs-metal-mid)" />
          <stop offset="1" stopColor="var(--rs-metal-dark)" />
        </linearGradient>
        <radialGradient id="rs-home-door" cx="0.5" cy="0.9" r="0.8">
          <stop offset="0" stopColor="#fff4cf" />
          <stop offset="0.5" stopColor="#e9c65e" stopOpacity="0.8" />
          <stop offset="1" stopColor="#e9c65e" stopOpacity="0" />
        </radialGradient>
      </defs>
      {/* building */}
      <path d="M40 370V150a120 120 0 0 1 240 0v220z" fill="#10261f" stroke="url(#rs-home-metal)" strokeWidth="5" />
      <path d="M58 370V152a102 102 0 0 1 204 0v218" fill="none" stroke="url(#rs-home-metal)" strokeWidth="1.5" opacity="0.7" />
      {/* keystone */}
      <path d="M160 18l11 14-11 14-11-14z" fill="url(#rs-home-metal)" />
      {/* rose window */}
      <circle cx="160" cy="96" r="26" fill="none" stroke="url(#rs-home-metal)" strokeWidth="2" />
      <g stroke="url(#rs-home-metal)" strokeWidth="1.2" opacity="0.8">
        {[0, 30, 60, 90, 120, 150].map((angle) => (
          <line key={angle} x1="160" y1="70" x2="160" y2="122" transform={`rotate(${angle} 160 96)`} />
        ))}
      </g>
      <circle cx="160" cy="96" r="6" fill="url(#rs-home-metal)" />
      {/* windows that light up one by one */}
      {WINDOWS.map(({ x, y, delay }) => (
        <path
          key={`${x}-${y}`}
          d={`M${x} ${y + 30}v-18a8 8 0 0 1 16 0v18z`}
          className="rs-scene-window"
          style={{ animationDelay: `${delay}s` }}
        />
      ))}
      {/* door with light */}
      <ellipse cx="160" cy="360" rx="70" ry="40" fill="url(#rs-home-door)" opacity="0.55" className="rs-scene-doorglow" />
      <path d="M134 370v-46a26 26 0 0 1 52 0v46z" fill="url(#rs-home-door)" stroke="url(#rs-home-metal)" strokeWidth="2.5" />
      <path d="M20 372h280" stroke="url(#rs-home-metal)" strokeWidth="4" strokeLinecap="round" />
    </svg>
  )
}

const STAR = 'M12 2.5l2.9 6 6.6.9-4.8 4.6 1.2 6.5L12 17.4l-5.9 3.1 1.2-6.5-4.8-4.6 6.6-.9z'

export function HeroScene() {
  const ref = useTilt(9)
  const best = useFeaturedStays().providers.find((provider) => provider.overallRating != null)

  return (
    <div ref={ref} className="rs-scene" aria-hidden="true">
      <div className="rs-scene-stage">
        <div className="rs-scene-halo" />
        <div className="rs-scene-ring">
          <span className="rs-scene-ring-gem" />
          <span className="rs-scene-ring-gem" />
          <span className="rs-scene-ring-gem" />
        </div>
        <Facade />
        <div className="rs-scene-card rs-scene-card-rating">
          <span className="rs-scene-stars">
            {[0, 1, 2, 3, 4].map((i) => (
              <svg key={i} viewBox="0 0 24 24" width="14" height="14"><path d={STAR} fill="currentColor" /></svg>
            ))}
          </span>
          {best ? (
            <>
              <strong>{`${best.overallRating.toFixed(1)} / 5`}</strong>
              <span>{best.name}</span>
            </>
          ) : (
            <strong>Rated by real guests</strong>
          )}
        </div>
        <div className="rs-scene-card rs-scene-card-key">
          <svg viewBox="0 0 32 32" width="26" height="26" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect x="3" y="7" width="26" height="18" rx="3" />
            <path d="M3 13h26M8 20h6" />
          </svg>
          <span>
            <strong>Pay online</strong>
            <span>The hotel confirms your booking</span>
          </span>
        </div>
        <div className="rs-scene-dust">
          {Array.from({ length: 12 }, (_, i) => (
            <span key={i} style={{ left: `${(i * 37) % 100}%`, animationDelay: `${(i * 0.9) % 7}s`, animationDuration: `${6 + (i % 4)}s` }} />
          ))}
        </div>
      </div>
    </div>
  )
}
