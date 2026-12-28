import { formatMoney } from '../../shared/format/formatMoney'

// The one plan RoomScanner sells (CP-SUB-S01). The backend fixes the price; this copy is only for display.
// The label comes from the price in US cents, so the two can never disagree ("$100 / year").
const price = { amount: 10000, currency: 'USD' }

export const PREMIUM_PLAN = {
  name: 'Premium membership',
  price,
  priceLabel: `${formatMoney(price)} / year`,
  validityMonths: 12,
}
