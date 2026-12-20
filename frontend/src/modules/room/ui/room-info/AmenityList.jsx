import { amenityLabel } from '../../../../shared/config/amenities'

// Presentation only: every service of the room, not only the ones the customer searched for.
export function AmenityList({ amenities }) {
  return (
    <section aria-label="Amenities">
      <h2 className="mt-0 mb-2">Amenities</h2>
      <ul className="m-0 grid list-none grid-cols-2 gap-2 p-0 text-gray-700">
        {amenities.map((code) => (
          <li key={code}>{amenityLabel(code)}</li>
        ))}
      </ul>
    </section>
  )
}
