import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { ALL_MOCK_BOOKINGS } from '../../../mocks/data/bookingData'
import { resetReviewMocks } from '../../../mocks/handlers/reviews'
import { server } from '../../../mocks/server'
import { formatDateRange } from '../../../shared/format/formatDate'
import { reviewService } from '../services/reviewService'
import { ReviewForm } from './ReviewForm'

// Goes through every layer: ReviewForm (UI) → hooks → reviewService → httpClient → the review and booking mocks.

const TO_REVIEW = 'bkg_mock_0003' // Saigon River Boutique
const REVIEW = 'mock-review-1' // Fitzroy Courtyard Lodge: Overall 5, Service 5, Friendliness 4, Room 3
const RED_FIELDS = 'Please check the fields marked in red.'

// Opened from another page, so there is something to go back to.
function openForm(props) {
  const router = createMemoryRouter(
    [
      { path: '/start', element: <p>Start</p> },
      { path: '/form', element: <ReviewForm {...props} /> },
      { path: '/reviews', element: <p>My reviews page</p> },
      { path: '/bookings', element: <p>My bookings page</p> },
    ],
    { initialEntries: ['/start', '/form'] },
  )
  render(<RouterProvider router={router} />)
  return router
}
const openNew = async (bookingRef = TO_REVIEW) => {
  const router = openForm({ bookingRef })
  await screen.findByRole('button', { name: 'Submit review' })
  return router
}
const openEdit = async () => {
  const router = openForm({ reviewId: REVIEW })
  await screen.findByRole('button', { name: 'Submit review' })
  return router
}

const stars = (label) => screen.getByRole('radiogroup', { name: `${label} (required)` })
const star = (label, count) => within(stars(label)).getByRole('radio', { name: count === 1 ? '1 star' : `${count} stars` })
const choose = (label, count) => fireEvent.click(star(label, count))
const drawn = (label) => stars(label).textContent.replace(/[^★☆]/g, '')
const options = (label) => within(screen.getByRole('group', { name: `${label} options` })).getAllByRole('checkbox')
const option = (name) => screen.getByRole('checkbox', { name })
const comment = () => screen.getByRole('textbox', { name: /^Comments/ })
const type = (text) => fireEvent.change(comment(), { target: { value: text } })
const press = (name) => fireEvent.click(screen.getByRole('button', { name }))
const fillStars = () => ['Overall', 'Service', 'Friendliness', 'Room'].forEach((label) => choose(label, 4))

// Counts the reviews that are sent, and lets the mock answer.
function countSent() {
  const sent = { count: 0 }
  server.use(
    http.post('*/api/reviews', () => {
      sent.count += 1
      return undefined
    }),
  )
  return sent
}

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetReviewMocks()
})
afterEach(cleanup)

describe('write a review', () => {
  it('sends the review of the stay and goes to My reviews', async () => {
    const { checkIn, checkOut } = ALL_MOCK_BOOKINGS.find((booking) => booking.bookingRef === TO_REVIEW)
    const router = await openNew()
    expect(screen.getByRole('heading', { level: 1, name: 'Write a review' })).toBeTruthy()
    expect(screen.getByText('Saigon River Boutique')).toBeTruthy()
    expect(screen.getByText(`Stay dates: ${formatDateRange(checkIn, checkOut)}`)).toBeTruthy()

    choose('Overall', 4)
    choose('Service', 5)
    fireEvent.click(option('The food is delicious'))
    choose('Friendliness', 3)
    choose('Room', 1)
    type('Great stay.')
    expect(drawn('Overall')).toBe('★★★★☆')
    press('Submit review')

    expect(await screen.findByText('My reviews page')).toBeTruthy()
    expect((await reviewService.getMyReviews()).items[0]).toMatchObject({
      bookingRef: TO_REVIEW,
      providerId: 'mock-saigon-river-boutique',
      overall: 4,
      comment: 'Great stay.',
      subcategories: {
        service: { stars: 5, feedbackOptions: ['SERVICE_HIGH_1'] },
        friendliness: { stars: 3, feedbackOptions: [] },
        room: { stars: 1, feedbackOptions: [] },
      },
    })
    await router.navigate(-1) // Back skips the finished form
    expect(await screen.findByText('Start')).toBeTruthy()
  })

  it('shows the options that match the stars', async () => {
    await openNew()
    expect(screen.queryAllByRole('checkbox')).toHaveLength(0)
    choose('Room', 4)
    expect(options('Room')).toHaveLength(2)
    fireEvent.click(option('Room was clean and comfortable'))
    choose('Room', 5) // the same group: the tick stays
    expect(option('Room was clean and comfortable').checked).toBe(true)
    choose('Room', 2)
    expect(screen.queryByRole('checkbox', { name: 'Room was clean and comfortable' })).toBeNull()
    expect(options('Room').map((box) => box.checked)).toEqual([false, false])
    expect(drawn('Service')).toBe('☆☆☆☆☆') // the scores are separate
  })

  it('shows what is missing and sends nothing', async () => {
    const sent = countSent()
    await openNew()
    choose('Service', 3)
    press('Submit review')
    expect(screen.getByText(RED_FIELDS)).toBeTruthy()
    expect(within(stars('Overall').parentElement).getByText('Choose an overall rating.')).toBeTruthy()
    expect(['Overall', 'Service', 'Friendliness', 'Room'].map((label) => stars(label).getAttribute('aria-invalid'))).toEqual([
      'true', 'false', 'true', 'true',
    ])
    await new Promise((resolve) => setTimeout(resolve, 50))
    expect(sent.count).toBe(0)

    fillStars()
    expect(screen.queryByText(RED_FIELDS)).toBeNull()
    press('Submit review')
    await screen.findByText('My reviews page')
    expect(sent.count).toBe(1)
  })

  it('counts the words and refuses more than 1,000', async () => {
    const sent = countSent()
    await openNew()
    fillStars()
    expect(screen.getByText('0 / 1,000 words')).toBeTruthy()
    type('word '.repeat(1001))
    expect(screen.getByText('1,001 / 1,000 words')).toBeTruthy()
    press('Submit review')
    expect(screen.getByText('Your comment can have up to 1,000 words.')).toBeTruthy()
    expect(sent.count).toBe(0)
    type('word '.repeat(1000))
    press('Submit review')
    await screen.findByText('My reviews page')
  })
})

describe('edit a review', () => {
  it('opens filled in and saves the change', async () => {
    await openEdit()
    expect(screen.getByRole('heading', { level: 1, name: 'Edit review' })).toBeTruthy()
    expect(screen.getByText('Fitzroy Courtyard Lodge')).toBeTruthy()
    expect(['Overall', 'Service', 'Friendliness', 'Room'].map(drawn)).toEqual(['★★★★★', '★★★★★', '★★★★☆', '★★★☆☆'])
    expect(options('Friendliness').map((box) => box.checked)).toEqual([true, true])
    expect(comment().value).toMatch(/^Clean rooms/)

    choose('Overall', 2)
    type('')
    press('Submit review')
    await screen.findByText('My reviews page')
    expect((await reviewService.getMyReviews()).items).toMatchObject([{ reviewId: REVIEW, version: 2, overall: 2, comment: null }])
  })

  it('opens without the hotel when the bookings cannot be loaded', async () => {
    server.use(http.get('*/api/bookings/me', () => HttpResponse.error()))
    await openEdit()
    expect(screen.queryByText(/Stay dates/)).toBeNull()
    expect(drawn('Overall')).toBe('★★★★★')
  })
})

describe('when saving fails', () => {
  const refuse = (method, status, code, details = []) =>
    server.use(http[method]('*/api/reviews*', () => HttpResponse.json({ code, message: 'From the backend.', details }, { status })))

  it.each([
    [409, 'REVIEW_EXISTS', 'You have already reviewed this stay.', 'Go to My reviews', 'My reviews page'],
    [403, 'REVIEW_NOT_ELIGIBLE', "This booking can't be reviewed.", 'Back to My bookings', 'My bookings page'],
    [404, 'REVIEW_NOT_FOUND', 'This review no longer exists.', 'Back to My reviews', 'My reviews page'],
  ])('%i %s: says why and shows the way on', async (status, code, message, button, page) => {
    refuse('post', status, code)
    await openNew()
    fillStars()
    type('Great stay.')
    press('Submit review')
    expect(await screen.findByText(message)).toBeTruthy()
    expect(comment().value).toBe('Great stay.')
    press(button)
    expect(await screen.findByText(page)).toBeTruthy()
  })

  it('keeps the review, and Submit works again', async () => {
    server.use(http.post('*/api/reviews', () => HttpResponse.error()))
    await openNew()
    fillStars()
    type('Great stay.')
    press('Submit review')
    const alert = await screen.findByRole('alert')
    expect(alert.textContent).toContain('Cannot reach the server')
    expect(within(alert).queryByRole('button')).toBeNull()
    expect(comment().value).toBe('Great stay.')
    expect(drawn('Overall')).toBe('★★★★☆')
    server.resetHandlers()
    press('Submit review')
    expect(await screen.findByText('My reviews page')).toBeTruthy()
  })

  it('shows the field that the backend refused', async () => {
    refuse('post', 400, 'VALIDATION_FAILED', [{ field: 'service', issue: 'invalid' }])
    await openNew()
    fillStars()
    press('Submit review')
    expect(await screen.findByText('Please check your rating for Service.')).toBeTruthy()
    expect(screen.getByText(RED_FIELDS)).toBeTruthy()
  })

  it('loads the latest version only when the customer asks for it', async () => {
    await openEdit()
    const [review] = (await reviewService.getMyReviews()).items
    await reviewService.updateReview(REVIEW, { ...review, overall: 1, comment: 'From another tab.' })

    type('My new text.')
    press('Submit review')
    expect(await screen.findByText('This review was changed somewhere else.')).toBeTruthy()
    expect(comment().value).toBe('My new text.')
    press('Load the latest version')
    await waitFor(() => expect(comment().value).toBe('From another tab.'))
    expect(drawn('Overall')).toBe('★☆☆☆☆')
    expect(screen.queryByRole('alert')).toBeNull()

    type('My new text.')
    press('Submit review') // now with the new version
    expect(await screen.findByText('My reviews page')).toBeTruthy()
  })
})

describe('when the form cannot open', () => {
  it.each([
    ['a cancelled booking', { bookingRef: 'bkg_mock_0005' }, "This booking can't be reviewed.", 'Back to My bookings', 'My bookings page'],
    ['an unknown review', { reviewId: 'gone' }, 'This review no longer exists.', 'Back to My reviews', 'My reviews page'],
  ])('%s: says why and shows the way back', async (_name, props, message, button, page) => {
    openForm(props)
    expect(await screen.findByText(message)).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Submit review' })).toBeNull()
    press(button)
    expect(await screen.findByText(page)).toBeTruthy()
  })

  it('loads again with Try again', async () => {
    server.use(http.get('*/api/bookings/me', () => HttpResponse.error()))
    openForm({ bookingRef: TO_REVIEW })
    await screen.findByText(/Cannot reach the server/)
    server.resetHandlers()
    press('Try again')
    expect(await screen.findByRole('button', { name: 'Submit review' })).toBeTruthy()
  })
})

it('is locked while saving', async () => {
  let answerNow
  const mayAnswer = new Promise((resolve) => {
    answerNow = resolve
  })
  server.use(
    http.post('*/api/reviews', async () => {
      await mayAnswer
      return undefined
    }),
  )
  await openNew()
  fillStars()
  press('Submit review')
  const button = await screen.findByRole('button', { name: 'Submitting…' })
  for (const control of [button, comment(), star('Overall', 1), screen.getByRole('button', { name: 'Cancel' })]) {
    expect(control.matches(':disabled')).toBe(true)
  }
  answerNow()
  expect(await screen.findByText('My reviews page')).toBeTruthy()
})

it.each([
  ['My bookings', openNew, 'My bookings page'],
  ['My reviews', openEdit, 'My reviews page'],
])('Cancel goes back to %s', async (_name, open, page) => {
  await open()
  press('Cancel')
  expect(await screen.findByText(page)).toBeTruthy()
})
