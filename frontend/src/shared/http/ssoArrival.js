import { ROUTES } from '../config/routes'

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
