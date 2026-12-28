import { useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../shared/config/routes'
import { useAuthStore } from '../../../shared/state/authStore'
import { signOut } from '../services/signOut'

// Hook layer (FE-L03): sign out, then the sign-in page. `status` is authStore.signOut.
export function useLogout() {
  const navigate = useNavigate()
  const status = useAuthStore((state) => state.signOut)
  const goToLogin = () => navigate(ROUTES.login, { replace: true })

  return {
    status,
    logout: async () => {
      if (await signOut()) goToLogin()
    },
    signInAgain: () => {
      useAuthStore.getState().clearSession()
      goToLogin()
    },
  }
}
