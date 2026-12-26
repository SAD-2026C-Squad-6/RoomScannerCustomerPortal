import { CATEGORIES } from '../constants/feedbackOptions'

// The rules of the review form as small pure functions. No React, easy to unit test.
// The form's values: { overall, service, friendliness, room, comment }. A category is { stars, feedbackOptions },
// and stars are 1 to 5, or null while the customer has not chosen. The four scores never change each other.

export const MAX_WORDS = 1000

// 5 → 'HIGH'. null while there are no stars: then there are no options to show.
export function starGroupOf(stars) {
  if (stars == null) return null
  if (stars <= 2) return 'LOW'
  return stars === 3 ? 'MID' : 'HIGH'
}

// New stars for a category. The ticks stay in the same group (4 → 5) and are cleared in another one (5 → 2),
// because the backend only accepts options that match the stars.
export const withStars = (rating, stars) => ({
  stars,
  feedbackOptions: starGroupOf(stars) === starGroupOf(rating.stars) ? rating.feedbackOptions : [],
})

export const countWords = (text) => text.split(/\s+/).filter(Boolean).length

// What is missing or wrong, as messages by field. {} when the review can be sent.
export function findErrors(values) {
  const errors = {}
  if (values.overall == null) errors.overall = 'Choose an overall rating.'
  for (const { key, label } of CATEGORIES) {
    if (values[key].stars == null) errors[key] = `Choose a rating for ${label}.`
  }
  if (countWords(values.comment) > MAX_WORDS) errors.comment = 'Your comment can have up to 1,000 words.'
  return errors
}

const EMPTY_RATING = { stars: null, feedbackOptions: [] }
const EMPTY_FORM = { overall: null, service: EMPTY_RATING, friendliness: EMPTY_RATING, room: EMPTY_RATING, comment: '' }

// The values the form opens with: a saved review (edit), or an empty form (no review yet).
export const toFormValues = (review) =>
  review ? { overall: review.overall, ...review.subcategories, comment: review.comment ?? '' } : EMPTY_FORM

// The form's values as the backend wants them. An empty comment is null.
export const toReviewBody = ({ overall, service, friendliness, room, comment }) => ({
  overall,
  comment: comment.trim() || null,
  subcategories: { service, friendliness, room },
})
