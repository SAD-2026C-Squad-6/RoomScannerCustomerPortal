import { formatMoney } from "../../../../shared/format/formatMoney"

// Presentation only: the grey price box of the booking panel.
//   before the request → estimate from the room's price per night (if the page gave it);
//   after the request  → the backend's exact quote (subtotal, Premium discount, total).

const money = (value) => ({ amount: value.amount, currency: value.currency })

export function PriceSummary({ order, pricePerNight, nights, rooms }) {
  const row = 'flex items-center justify-between text-sm'

  if (order) {
    const { subtotal, discount, total } = order.price
    return (
      <div className="flex flex-col gap-1 rounded-md bg-gray-100 p-3">
        <div className={row}>
          <span>Subtotal</span>
          <span>{formatMoney(money(subtotal))}</span>
        </div>
        {discount.amount > 0 && (
          <div className={row}>
            <span>Premium discount</span>
            <span>-{formatMoney(money(discount))}</span>
          </div>
        )}
        <div className={`${row} text-base font-bold`}>
          <span>{`Total (${order.nights} ${order.nights === 1 ? 'night' : 'nights'})`}</span>
          <span>{formatMoney(money(total))}</span>
        </div>
      </div>
    )
  }

  if (!pricePerNight) {
    return <p className="m-0 rounded-md bg-gray-100 p-3 text-sm text-gray-600">The exact price is shown after you request a booking.</p>
  }

  const estimate = { amount: pricePerNight.amount * nights * rooms, currency: pricePerNight.currency }
  return (
    <div className="flex flex-col gap-1 rounded-md bg-gray-100 p-3">
      <div className={row}>
        <span>Price per night</span>
        <span>{`${formatMoney(pricePerNight)} / night`}</span>
      </div>
      <div className={`${row} text-base font-bold`}>
        <span>{nights > 0 ? `Estimated total (${nights} ${nights === 1 ? 'night' : 'nights'})` : 'Estimated total'}</span>
        <span>{nights > 0 ? formatMoney(estimate) : '—'}</span>
      </div>
    </div>
  )
}