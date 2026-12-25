import { Label } from '../Label/Label'

// Common UI (FE-M01): an average rating, "4.6 / 5", or "No ratings yet" when it is null.
export function RatingLabel({ rating }) {
  return <Label>{rating == null ? 'No ratings yet' : `${rating.toFixed(1)} / 5`}</Label>
}
