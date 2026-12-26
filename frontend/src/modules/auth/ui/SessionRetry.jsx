import { Button } from '../../../shared/ui'
import { useSessionRetry } from '../hooks/useSessionRetry'

export function SessionRetry() {
  const { retry, secondsLeft } = useSessionRetry()
  return (
    <div>
      <p role="alert">We couldn't check your existing session.</p>
      <Button type="button" onClick={retry} disabled={secondsLeft > 0}>
        {secondsLeft > 0 ? 'Check again in ' + secondsLeft + 's' : 'Check session again'}
      </Button>
    </div>
  )
}
