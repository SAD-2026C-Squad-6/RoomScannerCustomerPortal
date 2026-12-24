import { formatDateRange } from '../../../shared/format/formatDate'
import { formatMoney } from '../../../shared/format/formatMoney'
import { Panel } from '../../../shared/ui'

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
    <Panel aria-label="Order summary">
      <p className="m-0 text-xs font-semibold tracking-[0.22em] text-primary uppercase">{plan ? 'Membership' : 'Your stay'}</p>
      <h2 className="mt-1 mb-1">{plan ? plan.name : order.providerName}</h2>
      <p className="mt-0 mb-5 text-gray-600">{plan ? `${plan.priceLabel}, valid ${plan.validityMonths} months` : order.roomName}</p>
      <dl className="m-0 grid grid-cols-[auto_1fr] gap-x-6 gap-y-2.5">
        {rows.map(([name, value]) => (
          <div key={name} className="contents">
            <dt className="text-gray-600">{name}</dt>
            <dd className="m-0 text-right">{value}</dd>
          </div>
        ))}
        <div className="col-span-2 mt-2 flex items-baseline justify-between border-t border-slate-200 pt-4">
          <dt className="font-semibold">Total</dt>
          <dd className="m-0 font-heading text-3xl font-bold text-gray-900">{formatMoney(plan ? plan.price : order.total)}</dd>
        </div>
      </dl>
    </Panel>
  )
}
