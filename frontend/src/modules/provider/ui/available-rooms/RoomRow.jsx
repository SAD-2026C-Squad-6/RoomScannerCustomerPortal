import { formatMoney } from '../../../../shared/format/formatMoney'
import { Button, Label } from '../../../../shared/ui'

// Presentation only: one room. Name · "3 rooms left" · price per night · "View details".

export function RoomRow({ room, onViewDetails }) {
  const { name, quantityAvailable, pricePerNight } = room

  return (
    <li className="flex flex-wrap items-center gap-x-4 gap-y-2 rounded-md border border-slate-200 p-4">
      <strong>{name}</strong>
      <Label>{`${quantityAvailable} ${quantityAvailable === 1 ? 'room' : 'rooms'} left`}</Label>
      <span className="ml-auto text-sm font-semibold">{`${formatMoney(pricePerNight)} / night`}</span>
      <Button variant="secondary" size="sm" onClick={() => onViewDetails(room.roomId)} aria-label={`View details of ${name}`}>
        View details
      </Button>
    </li>
  )
}
