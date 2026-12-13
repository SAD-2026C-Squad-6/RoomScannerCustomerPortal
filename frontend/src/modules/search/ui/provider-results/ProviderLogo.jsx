import { useState } from 'react'
import { initialsOf } from '../../utils/providerSummary'

// Presentation only: the provider's logo, or a grey box with its initials when there is
// no logoUrl or the image fails to load. Cards never show a broken-image icon.

export function ProviderLogo({ name, logoUrl, className = '' }) {
  const [failed, setFailed] = useState(false)

  if (!logoUrl || failed) {
    return (
      <div
        aria-hidden="true"
        className={`flex items-center justify-center bg-slate-200 text-2xl font-bold text-slate-500 ${className}`}
      >
        {initialsOf(name)}
      </div>
    )
  }
  return <img src={logoUrl} alt={`${name} logo`} onError={() => setFailed(true)} className={`object-cover ${className}`} />
}
