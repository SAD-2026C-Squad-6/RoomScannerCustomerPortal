import { useState } from 'react'
import { initialsOf } from '../../../../shared/format/initials'
import { ArchFrame, HotelArt } from '../../../../shared/ui'

// Presentation only: the provider's picture in the gold hotel frame, or a drawn hotel front with its
// initials when there is no logoUrl or the image fails to load. Cards never show a broken-image icon.

export function ProviderLogo({ name, logoUrl, className = '' }) {
  const [failed, setFailed] = useState(false)

  return (
    <ArchFrame className={className}>
      {!logoUrl || failed ? (
        <HotelArt initials={initialsOf(name)} />
      ) : (
        <img src={logoUrl} alt={`${name} logo`} onError={() => setFailed(true)} className="object-cover" />
      )}
    </ArchFrame>
  )
}
