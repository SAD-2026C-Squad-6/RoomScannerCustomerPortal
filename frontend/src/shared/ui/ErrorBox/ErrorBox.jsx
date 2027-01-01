import { byHand } from '../../http/session'
import { Button } from '../Button/Button'

// Common UI (FE-M01): what went wrong in one part of a page, with "Try again" for that part.
export function ErrorBox({ message, onRetry }) {
  return (
    <div role="alert" className="flex flex-col items-start gap-3 rounded-xl border border-danger/40 bg-red-50 p-4 text-danger">
      <span>{message}</span>
      <Button variant="secondary" size="sm" onClick={byHand(onRetry)}>Try again</Button>
    </div>
  )
}
