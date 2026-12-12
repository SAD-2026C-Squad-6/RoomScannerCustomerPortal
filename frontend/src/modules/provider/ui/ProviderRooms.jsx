// Placeholder component. The provider's rooms (GET /providers/{providerId}/rooms) are built in card #45.
export function ProviderRooms({ providerId }) {
  return (
    <section aria-label="Provider rooms">
      <h1>Provider</h1>
      <p>{`Rooms of provider ${providerId}: coming in card #45.`}</p>
    </section>
  )
}
