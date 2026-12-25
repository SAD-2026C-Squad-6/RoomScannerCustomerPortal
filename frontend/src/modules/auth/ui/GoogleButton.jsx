import { authService } from '../services/authService'

// "Continue with Google": a link, because the whole browser goes to Google and back.
export function GoogleButton() {
  return (
    <a href={authService.googleUrl} className="rounded-md border border-slate-400 px-5 py-2.5 text-center font-semibold text-gray-900">
      Continue with Google
    </a>
  )
}
