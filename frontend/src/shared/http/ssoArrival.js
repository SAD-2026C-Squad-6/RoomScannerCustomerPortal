import { ROUTES } from '../config/routes'
import { useAuthStore } from '../state/authStore'

// This module runs before the browser router and the first restore request. Keep the one-use
// query out of router history, storage and referrers. The result page clears it after mount.
export function captureSsoArrival(browser) {
  const { pathname, search } = browser.location
  if (pathname !== ROUTES.ssoResult || !search) return ''
  browser.history.replaceState(browser.history.state, '', pathname)
  return search
}

let arrival = captureSsoArrival(window)
export const initialSsoQuery = () => arrival
export function forgetSsoQuery() {
  arrival = ''
}

// A fresh Google start checks the server cookie before redirecting. After a lost refresh reply,
// don't rotate that same cookie a second time on return. No credential or account data is stored.
const RESTART = 'roomscanner.google.restart'

export function markGoogleRestart(browser) {
  try {
    browser.sessionStorage.setItem(RESTART, '1')
    return true
  } catch {
    return false
  }
}

function consumeGoogleRestart(browser, query) {
  try {
    const pending = browser.sessionStorage.getItem(RESTART) === '1'
    if (pending) browser.sessionStorage.removeItem(RESTART)
    return pending && Boolean(query)
  } catch {
    // When storage is blocked across the redirect, let the backend check the session at exchange.
    return Boolean(query)
  }
}

export function resumeGoogleRestart(browser, query) {
  const restarting = consumeGoogleRestart(browser, query)
  // Keep the restart button after a cancelled consent screen. A fresh ticket can still be exchanged.
  useAuthStore.getState().setGoogleRestart(restarting)
  return restarting
}
