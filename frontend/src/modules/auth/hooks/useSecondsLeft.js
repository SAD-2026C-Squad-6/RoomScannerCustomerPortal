import { useEffect, useState } from 'react'

// The wait after a 429 / 423, from the server's Retry-After (seconds). A fixed end time stays right when the tab was
// in the background. until is null when the server did not say how long.
export function waitFor(retryAfterSeconds) {
  const from = Date.now()
  return { from, until: retryAfterSeconds == null ? null : from + retryAfterSeconds * 1000 }
}

// Seconds until `until`, counted down every second from `from` (times in ms); 0 without a deadline.
export function useSecondsLeft({ from, until } = {}) {
  // The clock when the page opened: a wait that is already over must not show its full length until the first tick.
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    if (!until) return undefined
    const tick = () => setNow(Date.now())
    const timer = setInterval(tick, 1000)
    document.addEventListener('visibilitychange', tick) // browsers slow timers down in a hidden tab
    return () => {
      clearInterval(timer)
      document.removeEventListener('visibilitychange', tick)
    }
  }, [until])

  // `now` is an old tick until the first second of a new deadline has passed: `from` is later then.
  return until ? Math.max(0, Math.ceil((until - Math.max(now, from)) / 1000)) : 0
}
