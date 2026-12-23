import { formatDateRange } from '../../../shared/format/formatDate'
import { formatMoney } from '../../../shared/format/formatMoney'

// UI layer (FE-L02): what is being paid for. A booking (the draft, or the order from the backend) or the Premium plan.

const plural = (count, one, many = `${one}s`) => `${count} ${count === 1 ? one : many}`

function bookingRows({ checkIn, checkOut, quantity, nights, adults, children, subtotal, discount }) {
  const rows = [
    ['Dates', `${formatDateRange(checkIn, checkOut)}${nights ? ` · ${plural(nights, 'night')}` : ''}`],
    ['Rooms', quantity],
  ]
  // The order from the backend has no guests and no discount; the draft has them.
  if (adults != null) rows.push(['Guests', `${plural(adults, 'adult')}${children ? `, ${plural(children, 'child', 'children')}` : ''}`])
  if (discount?.amount > 0) rows.push(['Subtotal', formatMoney(subtotal)], ['Discount', `−${formatMoney(discount)}`])
  return rows
}

export function OrderSummary({ order, plan }) {
  const rows = plan ? [] : bookingRows(order)
  return (
    <section aria-label="Order summary" className="rounded-lg border border-slate-300 bg-white p-5">
      <h2 className="m-0">{plan ? plan.name : order.providerName}</h2>
      <p className="mt-1 mb-4">{plan ? `${plan.priceLabel}, valid ${plan.validityMonths} months` : order.roomName}</p>
      <dl className="m-0 grid grid-cols-[auto_1fr] gap-x-6 gap-y-2">
        {[...rows, ['Total', formatMoney(plan ? plan.price : order.total)]].map(([name, value]) => (
          <div key={name} className={`contents ${name === 'Total' ? 'font-semibold' : ''}`}>
            <dt>{name}</dt>
            <dd className="m-0 text-right">{value}</dd>
          </div>
        ))}
      </dl>
    </section>
  )
}
