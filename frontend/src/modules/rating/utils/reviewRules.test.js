import { describe, expect, it } from 'vitest'
import { CATEGORIES } from '../constants/feedbackOptions'
import { countWords, findErrors, starGroupOf, toFormValues, toReviewBody, withStars } from './reviewRules'

const REVIEW = {
  overall: 4,
  comment: 'Great stay.',
  subcategories: {
    service: { stars: 5, feedbackOptions: ['SERVICE_HIGH_2'] },
    friendliness: { stars: 3, feedbackOptions: [] },
    room: { stars: 1, feedbackOptions: ['ROOM_LOW_1', 'ROOM_LOW_2'] },
  },
}

describe('the options', () => {
  it('are two per star group, 18 in total, with codes that match their category and group', () => {
    const options = CATEGORIES.flatMap(({ key, options: groups }) =>
      Object.entries(groups).flatMap(([group, list]) => list.map(({ code }) => ({ code, prefix: `${key.toUpperCase()}_${group}_` }))),
    )
    expect(options).toHaveLength(18)
    expect(options.map(({ code }) => code)).toEqual(options.map(({ prefix }, index) => `${prefix}${(index % 2) + 1}`))
  })

  it.each([
    [null, null],
    [1, 'LOW'],
    [2, 'LOW'],
    [3, 'MID'],
    [4, 'HIGH'],
    [5, 'HIGH'],
  ])('%s stars belong to the group %s', (stars, group) => {
    expect(starGroupOf(stars)).toBe(group)
  })
})

describe('withStars', () => {
  const rating = { stars: 4, feedbackOptions: ['SERVICE_HIGH_1'] }
  it('keeps the ticks in the same group', () => {
    expect(withStars(rating, 5)).toEqual({ stars: 5, feedbackOptions: ['SERVICE_HIGH_1'] })
  })
  it('clears the ticks in another group', () => {
    expect(withStars({ ...rating, stars: 5 }, 2)).toEqual({ stars: 2, feedbackOptions: [] })
    expect(withStars(rating, 3)).toEqual({ stars: 3, feedbackOptions: [] })
  })
})

describe('countWords', () => {
  it('counts words over spaces and new lines', () => {
    expect(countWords('')).toBe(0)
    expect(countWords('  \n ')).toBe(0)
    expect(countWords(' Great   stay,\n\nclean rooms. ')).toBe(4)
  })
})

describe('findErrors', () => {
  it('asks for all four ratings, but not for options or a comment', () => {
    expect(findErrors(toFormValues())).toEqual({
      overall: 'Choose an overall rating.',
      service: 'Choose a rating for Service.',
      friendliness: 'Choose a rating for Friendliness.',
      room: 'Choose a rating for Room.',
    })
    expect(findErrors({ ...toFormValues(REVIEW), comment: '' })).toEqual({})
  })
  it('accepts 1,000 words and no more', () => {
    const withWords = (count) => findErrors({ ...toFormValues(REVIEW), comment: 'word '.repeat(count) })
    expect(withWords(1000)).toEqual({})
    expect(withWords(1001)).toEqual({ comment: 'Your comment can have up to 1,000 words.' })
  })
})

describe('the review and the form', () => {
  it('gives the same review back', () => {
    expect(toReviewBody(toFormValues(REVIEW))).toEqual(REVIEW)
  })
  it('sends no comment as null', () => {
    expect(toFormValues({ ...REVIEW, comment: null }).comment).toBe('')
    expect(toReviewBody({ ...toFormValues(REVIEW), comment: ' \n ' }).comment).toBeNull()
  })
})
