import { useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { byHand } from '../../../../shared/http/session'
import { Button } from '../../../../shared/ui'

// Why the review can't be written or saved, and the way on. `problem` is { kind, message } from useSaveReview.
// 'retry' has no button: the customer presses Submit again. 'conflict' loads the review again with `onReload`.

const WAY_ON = {
  exists: { label: 'Go to My reviews', to: ROUTES.reviews },
  gone: { label: 'Back to My reviews', to: ROUTES.reviews },
  notAllowed: { label: 'Back to My bookings', to: ROUTES.myBookings },
}

export function SaveProblem({ problem, onReload }) {
  const navigate = useNavigate()
  const wayOn = WAY_ON[problem.kind]

  return (
    <div role="alert" className="flex flex-col items-start gap-3 rounded-lg border border-danger p-4 text-danger">
      <span>{problem.message}</span>
      {wayOn && <Button variant="secondary" size="sm" onClick={() => navigate(wayOn.to)}>{wayOn.label}</Button>}
      {problem.kind === 'conflict' && (
        <Button variant="secondary" size="sm" onClick={byHand(onReload)}>Load the latest version</Button>
      )}
    </div>
  )
}
