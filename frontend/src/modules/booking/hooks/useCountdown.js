import { useEffect, useState } from 'react'

// Hook layer: seconds left until `expiresAt` (ISO date-time), ticking once a second. null when there is no deadline.
export function useCountdown(expiresAt) {
  const secondsLeft = () => (expiresAt ? Math.max(0, Math.ceil((Date.parse(expiresAt) - Date.now()) / 1000)) : null)
  const [seconds, setSeconds] = useState(secondsLeft)

  useEffect(() => {
    setSeconds(secondsLeft())
    if (!expiresAt) return undefined
    const timer = setInterval(() => setSeconds(secondsLeft()), 1000)
    return () => clearInterval(timer)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [expiresAt])

  return seconds
}

// 900 → "15:00"
export const formatCountdown = (seconds) =>
  `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`

// "2:35 PM", in the browser's time zone
export const formatTime = (instant) =>
  new Intl.DateTimeFormat('en-US', { hour: 'numeric', minute: '2-digit' }).format(new Date(instant))
