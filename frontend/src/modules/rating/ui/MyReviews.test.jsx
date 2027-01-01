import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { ALL_MOCK_BOOKINGS } from '../../../mocks/data/bookingData'
import { resetReviewMocks } from '../../../mocks/handlers/reviews'
import { server } from '../../../mocks/server'
import { formatDateRange } from '../../../shared/format/formatDate'
import { MyReviews } from './MyReviews'

// Goes through every layer: MyReviews (UI) → hooks → reviewService → httpClient → the review and booking mocks.
// The mocks start with one review, for the stay at Fitzroy Courtyard Lodge.

const LODGE = 'Fitzroy Courtyard Lodge'
const SAIGON = 'Saigon River Boutique'
const LODGE_STAY = ALL_MOCK_BOOKINGS.find((booking) => booking.bookingRef === 'bkg_mock_0006')

const Path = () => <output>{useLocation().pathname}</output>
const openPage = () => render(<MyReviews />, { wrapper: MemoryRouter })
const cardOf = async (title) => (await screen.findByRole('heading', { name: title })).closest('article')
const dialog = () => screen.queryByRole('dialog', { name: 'Delete this review?' })
const openDialog = async (title) => {
  fireEvent.click(await screen.findByRole('button', { name: `Delete: ${title}` }))
  return within(dialog())
}

const review = (fields) => ({ reviewId: 'r1', bookingRef: 'bkg_mock_0006', overall: 4, comment: 'Fine.', ...fields })
const page = (items, nextCursor = null) => HttpResponse.json({ items, nextCursor, total: null })
const answer = (items) => server.use(http.get('*/api/reviews/me', () => page(items)))

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetReviewMocks()
})
afterEach(cleanup)

describe('the list', () => {
  it('shows the hotel, the stay dates, the stars and the comment', async () => {
    openPage()
    const card = within(await cardOf(LODGE))
    expect(card.getByText(formatDateRange(LODGE_STAY.checkIn, LODGE_STAY.checkOut))).toBeTruthy()
    expect(card.getByRole('img', { name: '5 out of 5 stars' })).toBeTruthy()
    expect(card.getByText(/Clean rooms, straightforward check-in/)).toBeTruthy()
  })

  it('shows a review without its hotel when the bookings cannot be loaded', async () => {
    server.use(http.get('*/api/bookings/me', () => HttpResponse.error()))
    openPage()
    const card = await cardOf('Your review')
    expect(within(card).getByRole('img', { name: '5 out of 5 stars' })).toBeTruthy()
    expect(card.textContent).not.toMatch(/\d{4}/) // no dates
    expect((await openDialog('Your review')).getByRole('button', { name: 'Delete' })).toBeTruthy()
  })

  it('shows HTML in a comment as text, and a review without a comment', async () => {
    answer([review({ comment: '<b>bold</b>' }), review({ reviewId: 'r2', bookingRef: 'bkg_mock_0003', comment: null })])
    openPage()
    expect(within(await cardOf(LODGE)).getByText('<b>bold</b>')).toBeTruthy()
    const noComment = await cardOf(SAIGON)
    expect(within(noComment).getByRole('img', { name: '4 out of 5 stars' })).toBeTruthy()
    expect(noComment.querySelector('p')).toBeNull()
  })

  it('says where to start when there are no reviews', async () => {
    answer([])
    openPage()
    expect(await screen.findByText('You have no reviews yet')).toBeTruthy()
    expect(screen.getByRole('link', { name: 'My bookings' }).getAttribute('href')).toBe('/bookings')
  })

  it('shows an error, and loads again with Try again', async () => {
    server.use(http.get('*/api/reviews/me', () => HttpResponse.error()))
    openPage()
    expect(await screen.findByText(/Cannot reach the server/)).toBeTruthy()
    server.resetHandlers()
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    await cardOf(LODGE)
  })

  it('adds the next page', async () => {
    server.use(
      http.get('*/api/reviews/me', ({ request }) =>
        new URL(request.url).searchParams.has('cursor')
          ? page([review({ reviewId: 'r2', bookingRef: 'bkg_mock_0003' })])
          : page([review()], 'page-2'),
      ),
    )
    openPage()
    fireEvent.click(await screen.findByRole('button', { name: 'Load more' }))
    await cardOf(SAIGON)
    expect(screen.getAllByRole('article')).toHaveLength(2)
    expect(screen.queryByRole('button', { name: 'Load more' })).toBeNull()
  })
})

it('Edit opens the form for that review', async () => {
  render(<><MyReviews /><Path /></>, { wrapper: MemoryRouter })
  fireEvent.click(await screen.findByRole('button', { name: `Edit: ${LODGE}` }))
  expect(screen.getByText('/reviews/mock-review-1/edit')).toBeTruthy()
})

describe('Delete', () => {
  it('deletes only the chosen review', async () => {
    answer([review(), review({ reviewId: 'mock-review-1', bookingRef: 'bkg_mock_0003' })])
    openPage()
    const window = await openDialog(SAIGON)
    expect(window.getByText(SAIGON)).toBeTruthy()
    fireEvent.click(window.getByRole('button', { name: 'Delete' }))
    await waitFor(() => expect(dialog()).toBeNull())
    expect(screen.getAllByRole('article')).toHaveLength(1)
    await cardOf(LODGE)
  })

  it('shows the empty text after the last review', async () => {
    openPage()
    fireEvent.click((await openDialog(LODGE)).getByRole('button', { name: 'Delete' }))
    expect(await screen.findByText('You have no reviews yet')).toBeTruthy()
    expect(dialog()).toBeNull()
  })

  it.each([
    ['Cancel', () => fireEvent.click(screen.getByRole('button', { name: 'Cancel' }))],
    ['the Escape key', () => fireEvent.keyDown(document, { key: 'Escape' })],
    ['a click outside', () => fireEvent.click(dialog().parentElement)],
  ])('keeps the review with %s', async (_name, close) => {
    let isAsked = false
    server.use(
      http.delete('*/api/reviews/:reviewId', () => {
        isAsked = true
        return undefined
      }),
    )
    openPage()
    await openDialog(LODGE)
    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Cancel' }))
    close()
    expect(dialog()).toBeNull()
    await cardOf(LODGE)
    expect(isAsked).toBe(false)
  })

  it('shows a failure in the window, and the review stays', async () => {
    server.use(http.delete('*/api/reviews/:reviewId', () => HttpResponse.error()))
    openPage()
    const window = await openDialog(LODGE)
    fireEvent.click(window.getByRole('button', { name: 'Delete' }))
    expect((await window.findByRole('alert')).textContent).toContain('Cannot reach the server')
    await cardOf(LODGE)

    server.resetHandlers()
    fireEvent.click(window.getByRole('button', { name: 'Delete' })) // the customer tries again
    expect(await screen.findByText('You have no reviews yet')).toBeTruthy()
  })

  it('stays open while the backend is deleting', async () => {
    let answerNow
    const mayAnswer = new Promise((resolve) => {
      answerNow = resolve
    })
    server.use(
      http.delete('*/api/reviews/:reviewId', async () => {
        await mayAnswer
        return new HttpResponse(null, { status: 204 })
      }),
    )
    openPage()
    const window = await openDialog(LODGE)
    fireEvent.click(window.getByRole('button', { name: 'Delete' }))
    expect(window.getByRole('button', { name: 'Deleting…' }).disabled).toBe(true)
    expect(window.getByRole('button', { name: 'Cancel' }).disabled).toBe(true)
    fireEvent.keyDown(document, { key: 'Escape' })
    fireEvent.click(dialog().parentElement)
    expect(dialog()).toBeTruthy()
    answerNow()
    await waitFor(() => expect(dialog()).toBeNull())
  })
})

describe('a page can change how the reviews look (headless business component)', () => {
  // The page's own template: a short line, with the same Edit action.
  const ReviewLine = ({ item, actions }) => (
    <p>
      {`${item.overall} stars`} <button type="button" onClick={() => actions.onEdit(item)}>Change</button>
    </p>
  )

  it('uses the template the page gives, with the same data and actions', async () => {
    render(<><MyReviews RowTemplate={ReviewLine} /><Path /></>, { wrapper: MemoryRouter })
    fireEvent.click(await screen.findByRole('button', { name: 'Change' }))
    expect(screen.queryAllByRole('article')).toHaveLength(0) // no ReviewCard
    expect(screen.getByRole('status').textContent).toMatch(/^\/reviews\/.+\/edit$/)
  })
})
