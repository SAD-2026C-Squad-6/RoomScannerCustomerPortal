import { Button } from '../../../../shared/ui'

// Presentation only: what went wrong in one part of the page, with "Try again" for that part.
export function ErrorBox({ message, onRetry }) {
  return (
    <div role="alert" className="flex flex-col items-start gap-3 rounded-lg border border-danger p-4 text-danger">
      <span>{message}</span>
      <Button variant="secondary" size="sm" onClick={onRetry}>Try again</Button>
    </div>
  )
}
