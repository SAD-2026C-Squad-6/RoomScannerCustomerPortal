import { useSearchParams } from 'react-router-dom'
import { PREMIUM_PLAN } from '../modules/membership'
import { PaymentCheckout } from '../modules/payment'

// Premium checkout (wireframe §10 frame 2): the Payment module's checkout with the Membership module's plan.
export function PremiumCheckoutPage() {
  const [params] = useSearchParams()
  return <PaymentCheckout mode="premium" plan={PREMIUM_PLAN} isResuming={params.get('resume') === 'true'} />
}
