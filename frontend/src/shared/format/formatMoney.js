// Money from the API is { amount, currency } in minor units. Prices are in USD (decided 22 Dec): USD 18900 = $189.
// Other currencies still format correctly: AUD 12050 = A$120.50, VND 1800000 = 1,800,000 ₫.

const fractionDigits = (currency) =>
  new Intl.NumberFormat('en-US', { style: 'currency', currency }).resolvedOptions().maximumFractionDigits

export function formatMoney(money) {
  if (!money || typeof money.amount !== 'number') return ''
  const { amount, currency } = money
  const major = amount / 10 ** fractionDigits(currency)

  // The wireframe writes Vietnamese đồng as "1,800,000 ₫" (symbol after the number).
  if (currency === 'VND') return `${new Intl.NumberFormat('en-US').format(major)} ₫`

  // Whole amounts drop the cents ("A$120"), others keep them ("A$120.50").
  return new Intl.NumberFormat('en-US', {
    style: 'currency',
    currency,
    minimumFractionDigits: Number.isInteger(major) ? 0 : undefined,
  }).format(major)
}
