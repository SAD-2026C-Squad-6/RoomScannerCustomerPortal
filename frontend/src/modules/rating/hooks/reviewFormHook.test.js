import { act, cleanup, renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { toReviewBody } from '../utils/reviewRules'
import { useReviewForm } from './useReviewForm'

const REVIEW = {
  overall: 4,
  comment: 'Great stay.',
  subcategories: {
    service: { stars: 5, feedbackOptions: ['SERVICE_HIGH_2'] },
    friendliness: { stars: 4, feedbackOptions: ['FRIENDLINESS_HIGH_1'] },
    room: { stars: 3, feedbackOptions: [] },
  },
}

const openForm = (review) => renderHook(() => useReviewForm(review)).result
// Does one thing in the form and gives back the answer.
function run(form, action) {
  let answer
  act(() => {
    answer = action(form.current)
  })
  return answer
}

afterEach(cleanup)

describe('useReviewForm', () => {
  it('opens empty for a new review, and with the saved values for an edit', () => {
    expect(openForm().current.values).toMatchObject({ overall: null, service: { stars: null, feedbackOptions: [] }, comment: '' })
    expect(toReviewBody(openForm(REVIEW).current.values)).toEqual(REVIEW)
  })

  it('changes one score without touching the others', () => {
    const form = openForm(REVIEW)
    run(form, (f) => f.setStars('service', 2))
    expect(toReviewBody(form.current.values)).toEqual({
      ...REVIEW,
      subcategories: { ...REVIEW.subcategories, service: { stars: 2, feedbackOptions: [] } }, // 5 → 2 clears the ticks
    })
    run(form, (f) => f.setOverall(1))
    expect(form.current.values).toMatchObject({ overall: 1, friendliness: REVIEW.subcategories.friendliness })
  })

  it('ticks and unticks an option', () => {
    const form = openForm(REVIEW)
    run(form, (f) => f.toggleOption('service', 'SERVICE_HIGH_1'))
    expect(form.current.values.service.feedbackOptions).toEqual(['SERVICE_HIGH_2', 'SERVICE_HIGH_1'])
    run(form, (f) => f.toggleOption('service', 'SERVICE_HIGH_2'))
    expect(form.current.values.service.feedbackOptions).toEqual(['SERVICE_HIGH_1'])
  })

  it('shows what is missing after validate, until it is fixed', () => {
    const form = openForm()
    run(form, (f) => f.setOverall(4))
    expect(form.current.errors).toEqual({})

    expect(run(form, (f) => f.validate())).toBe(false)
    expect(Object.keys(form.current.errors)).toEqual(['service', 'friendliness', 'room'])
    run(form, (f) => f.setStars('service', 4))
    expect(form.current.errors.service).toBeUndefined()
    run(form, (f) => f.setStars('friendliness', 4))
    run(form, (f) => f.setStars('room', 4))
    expect(run(form, (f) => f.validate())).toBe(true)
  })

  it('counts the words, and keeps the message while the comment is still too long', () => {
    const form = openForm(REVIEW)
    expect(form.current.wordCount).toBe(2)
    run(form, (f) => f.setComment('word '.repeat(1005)))
    expect(run(form, (f) => f.validate())).toBe(false)
    run(form, (f) => f.setComment('word '.repeat(1001)))
    expect(form.current.errors.comment).toBe('Your comment can have up to 1,000 words.')
    run(form, (f) => f.setComment('word '.repeat(1000)))
    expect(form.current.errors.comment).toBeUndefined()
  })

  it.each(['service', 'subcategories.service.stars'])('shows a field that the backend refused (%s)', (field) => {
    const form = openForm(REVIEW)
    expect(run(form, (f) => f.showFieldErrors([{ field, issue: 'invalid' }]))).toBe(true)
    expect(form.current.errors).toEqual({ service: 'Please check your rating for Service.' })
    run(form, (f) => f.setStars('service', 4))
    expect(form.current.errors.service).toBeUndefined()
  })

  it('says when the refused field is not in the form', () => {
    const form = openForm(REVIEW)
    expect(run(form, (f) => f.showFieldErrors([{ field: 'providerId', issue: 'booking_provider_mismatch' }]))).toBe(false)
    expect(form.current.errors).toEqual({})
  })
})
