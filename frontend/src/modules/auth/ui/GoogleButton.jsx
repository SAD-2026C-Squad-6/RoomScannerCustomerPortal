import { buttonClass } from '../../../shared/ui'
import { authService } from '../services/authService'

// "Continue with Google": a link, because the whole browser goes to Google and back.
export function GoogleButton() {
  return (
    <a href={authService.googleUrl} className={buttonClass('secondary')}>
      Continue with Google
    </a>
  )
}
