import { useEffect, useState } from 'react'

// Seconds until `until`, counted down every second from `from` (times in ms); 0 without a deadline.
export function useSecondsLeft({ from, until } = {}) {
  const [now, setNow] = useState(0)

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
