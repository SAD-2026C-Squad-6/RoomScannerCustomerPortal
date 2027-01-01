import { Link } from 'react-router-dom'
import { Button } from '../../../shared/ui'

// Why the payment could not start, and the one thing to do about it. Nothing when there is no error.
export function CheckoutError({ error }) {
  if (!error) return null
  const { message, action } = error
  return (
    <div role="alert" className="flex flex-col items-start gap-3 rounded-xl border border-danger/40 bg-red-50 p-4 text-danger">
      <span>{message}</span>
      {action?.to && <Link to={action.to} className="font-semibold text-primary underline decoration-gold/70 underline-offset-4 hover:decoration-primary">{action.label}</Link>}
      {action?.onClick && <Button variant="secondary" size="sm" onClick={action.onClick}>{action.label}</Button>}
    </div>
  )
}
