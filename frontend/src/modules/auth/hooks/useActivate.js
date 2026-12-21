import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { authService } from '../services/authService'

// Hook layer (FE-L03): the emailed link /activate?token=… The call is made only when the customer presses the button:
// an email scanner that opens the link must not use it up (it works once).
// status: 'ready' | 'working' | 'active' | 'invalid' | 'unknown'

export function useActivate() {
  const { pathname, search } = useLocation()
  const navigate = useNavigate()
  const [token] = useState(() => new URLSearchParams(search).get('token'))
  const [status, setStatus] = useState(token ? 'ready' : 'invalid')

  const activate = async () => {
    setStatus('working')
    try {
      await authService.activate(token)
      setStatus('active')
    } catch (error) {
      // Without a clear answer it may have worked, so never say that it failed.
      setStatus(error.status === 400 ? 'invalid' : 'unknown')
    }
    navigate(pathname, { replace: true }) // takes the token out of the address bar
  }

  return { status, activate }
}
