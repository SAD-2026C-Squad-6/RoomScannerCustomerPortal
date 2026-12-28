import { Button } from '../../../shared/ui'
import { useSessionRetry } from '../hooks/useSessionRetry'
import { FormBanner } from './FormBanner'

export function SessionRetry() {
  const { retry, secondsLeft } = useSessionRetry()
  return (
    <div className="flex flex-col items-start gap-3">
      <FormBanner>We couldn't check your existing session.</FormBanner>
      <Button type="button" onClick={retry} disabled={secondsLeft > 0}>
        {secondsLeft > 0 ? 'Check again in ' + secondsLeft + 's' : 'Check session again'}
      </Button>
    </div>
  )
}
