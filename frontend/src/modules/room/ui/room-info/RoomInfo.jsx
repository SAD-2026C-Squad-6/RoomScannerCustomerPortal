import { formatMoney } from '../../../../shared/format/formatMoney'
import { Label } from '../../../../shared/ui'
import { AmenityList } from './AmenityList'

// Presentation only: the room's name, its provider, how many are left, the Premium discount, its services and the description.
// The discount is for information: the real one is calculated by the Provider Portal in the quote.

// { type: 'PERCENT', value: 10 } → "10%" · { type: 'FIXED', value: 4000, currency: 'AUD' } → "A$40"
const discountText = ({ type, value, currency }) =>
  type === 'PERCENT' ? `${value}%` : formatMoney({ amount: value, currency })

export function RoomInfo({ room, providerLine }) {
  const { name, quantityAvailable, premiumDiscount, amenities, description } = room

  return (
    <div className="flex flex-col gap-4">
      <div>
        <h1 className="m-0">{name}</h1>
        {providerLine && <p className="m-0 mt-1 text-gray-600">{providerLine}</p>}
        <div className="mt-2"><Label>{`${quantityAvailable} ${quantityAvailable === 1 ? 'room' : 'rooms'} left`}</Label></div>
      </div>

      {premiumDiscount && (
        <p className="m-0 rounded-md bg-amber-50 p-3 text-sm font-semibold text-amber-800">
          {`Premium members get ${discountText(premiumDiscount)} off this room.`}
        </p>
      )}

      {amenities.length > 0 && <AmenityList amenities={amenities} />}

      {description && (
        <section aria-label="Description">
          <h2 className="mt-0 mb-2">Description</h2>
          <p className="m-0 text-gray-700">{description}</p>
        </section>
      )}
    </div>
  )
}
