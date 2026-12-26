import { formatMoney } from '../../../../shared/format/formatMoney'
import { Button, Label } from '../../../../shared/ui'

// Presentation only: one room. Name and "3 rooms left" on the left; the price per night, large, and "View details" on the right.

export function RoomRow({ room, onViewDetails }) {
  const { name, quantityAvailable, pricePerNight } = room

  return (
    <li className="flex flex-wrap items-center gap-x-6 gap-y-3 py-5 first:pt-0 last:pb-0">
      <div className="flex min-w-0 flex-col items-start gap-1.5">
        <strong className="font-heading text-xl">{name}</strong>
        <Label>{`${quantityAvailable} ${quantityAvailable === 1 ? 'room' : 'rooms'} left`}</Label>
      </div>
      <p className="m-0 ml-auto text-right">
        <span className="font-heading text-2xl font-semibold text-gray-900">{formatMoney(pricePerNight)}</span>
        <span className="text-sm text-gray-600"> / night</span>
      </p>
      <Button variant="secondary" size="sm" onClick={() => onViewDetails(room.roomId)} aria-label={`View details of ${name}`}>
        View details
      </Button>
    </li>
  )
}
