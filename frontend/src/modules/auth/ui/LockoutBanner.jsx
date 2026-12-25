import { FormBanner } from './FormBanner'

// Too many attempts: how long to wait, when the server said so.
export function LockoutBanner({ message, secondsLeft }) {
  if (secondsLeft === null) return <FormBanner>{message} Please try again later.</FormBanner>
  if (secondsLeft === 0) return <p role="status" className="m-0 text-sm">You can try again now.</p>
  const time = `${Math.floor(secondsLeft / 60)}:${String(secondsLeft % 60).padStart(2, '0')}`
  return <FormBanner>{`${message} Try again in ${time}.`}</FormBanner>
}
