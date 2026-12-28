import { useLocation, useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { useAuthStore } from '../../../shared/state/authStore'
import { authService } from '../services/authService'
import { useSecondsLeft } from './useSecondsLeft'
import { signOut } from '../services/signOut'

// Hook layer (FE-L03): sign out, then the sign-in page. `status` is authStore.signOut.
export function useLogout() {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const status = useAuthStore((state) => state.signOut)
  const secondsLeft = useSecondsLeft(useAuthStore((state) => state.signOutWait))
  const goToLogin = () => navigate(ROUTES.login, { replace: true })

  return {
    status,
    secondsLeft,
    logout: async () => {
      // The result page stays mounted under SignOutStatus and still holds the one-use ticket.
      const resumeGoogle = status === 'retry' && pathname === ROUTES.ssoResult
      const target = status === 'retry' ? useAuthStore.getState().signOutTarget : null
      if (!(await signOut(target))) return
      if (target === 'google') authService.startGoogle()
      else if (!resumeGoogle) goToLogin()
    },
    signInAgain: () => {
      useAuthStore.getState().clearSession()
      goToLogin()
    },
  }
}
