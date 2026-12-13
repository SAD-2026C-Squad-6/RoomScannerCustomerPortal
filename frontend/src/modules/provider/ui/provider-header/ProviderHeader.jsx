import { Link } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'

// Presentation only: the provider's logo, name and "Hotel · Sydney, Australia", with a link back to Search.

export function ProviderHeader({ name = 'Accommodation provider', logoUrl, subtitle }) {
  return (
    <header className="flex flex-col gap-3">
      <Link to={ROUTES.search} className="text-sm font-semibold text-primary">← Back to Search</Link>
      <div className="flex items-center gap-4 rounded-lg border border-slate-300 bg-white p-5">
        {logoUrl && <img src={logoUrl} alt="" className="h-20 w-32 shrink-0 rounded-md object-cover" />}
        <div>
          <h1 className="m-0">{name}</h1>
          {subtitle && <p className="m-0 mt-1 text-gray-600">{subtitle}</p>}
        </div>
      </div>
    </header>
  )
}
