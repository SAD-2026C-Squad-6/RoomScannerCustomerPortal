// Placeholder component. The provider's rating statistics (GET /providers/{providerId}/rating-stats)
// are built in card #46. Shown on the provider page next to the Provider module's rooms.
export function RatingStats({ providerId }) {
  return (
    <aside aria-label="Rating statistics">
      <h2>Ratings</h2>
      <p>{providerId ? 'Coming in card #46.' : 'No provider.'}</p>
    </aside>
  )
}
