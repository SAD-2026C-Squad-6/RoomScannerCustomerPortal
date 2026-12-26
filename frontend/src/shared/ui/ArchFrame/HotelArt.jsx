// Common UI (FE-M01): a drawn hotel front in emerald and gold, with the provider's initials on the sign.
// Shown in the arch frame when a provider has no picture, so a card never shows an empty grey box.
export function HotelArt({ initials = '' }) {
  const windows = []
  for (let row = 0; row < 2; row++) {
    for (let col = 0; col < 6; col++) {
      if (col === 2 || col === 3) continue // the sign sits in the middle
      windows.push(<path key={`${row}-${col}`} d={`M${44 + col * 40} ${row * 34 + 92}v-14a8 8 0 0 1 16 0v14z`} />)
    }
  }
  return (
    <svg viewBox="0 0 320 200" preserveAspectRatio="xMidYMid slice" aria-hidden="true" className="bg-premium">
      <rect width="320" height="200" fill="var(--rs-premium)" />
      <g fill="none" stroke="var(--rs-band-gold)" strokeWidth="1.4" opacity="0.85">
        <path d="M30 186V64l130-34 130 34v122" />
        <path d="M18 186h284" />
        {windows}
        <path d="M144 186v-34a16 16 0 0 1 32 0v34" />
        <path d="M160 40l4 5-4 5-4-5z" fill="var(--rs-band-gold)" stroke="none" />
      </g>
      <rect x="118" y="74" width="84" height="36" rx="3" fill="var(--rs-band)" stroke="var(--rs-band-gold)" strokeWidth="1.2" />
      <text x="160" y="100" textAnchor="middle" fontFamily="Cinzel, Georgia, serif" fontSize="22" fontWeight="700" letterSpacing="3" fill="var(--rs-band-gold)">
        {initials}
      </text>
    </svg>
  )
}
