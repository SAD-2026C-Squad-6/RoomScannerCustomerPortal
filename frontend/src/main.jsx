// Strip the Google result query before routeConfig creates the browser router.
import { resumeGoogleRestart, initialSsoQuery } from './shared/http/ssoArrival'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { RouterProvider } from 'react-router-dom'
import { router } from './app/routeConfig'
import { restoreSession } from './shared/http/session'
import './styles/global.css'

// With VITE_USE_MOCKS=true the app answers API calls from src/mocks (MSW),
// so pages can be built before the backend endpoints exist.
async function startMocks() {
  if (import.meta.env.VITE_USE_MOCKS !== 'true') return
  const { worker } = await import('./mocks/browser')
  await worker.start({ onUnhandledRequest: 'bypass' })
}

startMocks().then(() => {
  // The restarted ticket exchange bootstraps its own CSRF and refuses a live session on the server.
  if (!resumeGoogleRestart(window, initialSsoQuery())) restoreSession()
  createRoot(document.getElementById('root')).render(
    <StrictMode>
      <RouterProvider router={router} />
    </StrictMode>,
  )
})
