import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ALL_MOCK_BOOKINGS } from '../../../mocks/data/bookingData'
import { resetReviewMocks } from '../../../mocks/handlers/reviews'
import { server } from '../../../mocks/server'
import { useDeleteReview } from './useDeleteReview'
import { useMyReviews } from './useMyReviews'

const REVIEW = 'mock-review-1' // the one review the mocks start with, for the stay bkg_mock_0006
const LODGE = ALL_MOCK_BOOKINGS.find((booking) => booking.bookingRef === 'bkg_mock_0006')

const ids = (hook) => hook.result.current.reviews.map((review) => review.reviewId)
const review = (reviewId, bookingRef) => ({ reviewId, bookingRef, overall: 4, comment: null })
const page = (items, nextCursor = null) => HttpResponse.json({ items, nextCursor, total: null }) // null, as on the backend

async function openList() {
  const hook = renderHook(() => useMyReviews())
  await waitFor(() => expect(hook.result.current.status).not.toBe('loading'))
  return hook
}

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetReviewMocks()
})
afterEach(cleanup)

describe('useMyReviews', () => {
  it('gives each review the hotel and the dates of its booking', async () => {
    const hook = await openList()
    expect(ids(hook)).toEqual([REVIEW])
    expect(hook.result.current.reviews[0].stay).toEqual({
      providerName: 'Fitzroy Courtyard Lodge',
      checkIn: LODGE.checkIn,
      checkOut: LODGE.checkOut,
    })
    expect(hook.result.current.hasMore).toBe(false)
  })

  it('still shows the reviews when the bookings cannot be loaded', async () => {
    server.use(http.get('*/api/bookings/me', () => HttpResponse.error()))
    const hook = await openList()
    expect(hook.result.current).toMatchObject({ status: 'success', errorMessage: null })
    expect(hook.result.current.reviews).toMatchObject([{ reviewId: REVIEW, stay: null }])
  })

  it('adds the next page, and keeps the reviews when that page fails', async () => {
    let isDown = true
    server.use(
      http.get('*/api/reviews/me', ({ request }) => {
        const cursor = new URL(request.url).searchParams.get('cursor')
        if (!cursor) return page([review('r1', 'unknown')], 'page-2')
        if (isDown) return HttpResponse.error()
        return cursor === 'page-2' ? page([review('r2', 'bkg_mock_0003')]) : page([])
      }),
    )
    const hook = await openList()
    expect(hook.result.current.reviews[0].stay).toBeNull() // no booking with this number
    await act(() => hook.result.current.loadMore())
    expect(ids(hook)).toEqual(['r1'])
    expect(hook.result.current).toMatchObject({ status: 'success', hasMore: true })
    expect(hook.result.current.errorMessage).toContain('Cannot reach the server')

    isDown = false
    await act(() => hook.result.current.loadMore())
    expect(ids(hook)).toEqual(['r1', 'r2'])
    expect(hook.result.current.reviews[1].stay.providerName).toBe('Saigon River Boutique')
    expect(hook.result.current).toMatchObject({ hasMore: false, errorMessage: null })
  })

  it('knows there is more when a page comes back empty', async () => {
    server.use(http.get('*/api/reviews/me', () => page([], 'page-2')))
    const hook = await openList()
    expect(hook.result.current).toMatchObject({ reviews: [], hasMore: true })
  })

  it('reports an error, and loads again with reload', async () => {
    server.use(http.get('*/api/reviews/me', () => HttpResponse.error()))
    const hook = await openList()
    expect(hook.result.current.status).toBe('error')
    expect(hook.result.current.errorMessage).toContain('Cannot reach the server')
    server.resetHandlers()
    act(() => hook.result.current.reload())
    await waitFor(() => expect(ids(hook)).toEqual([REVIEW]))
    expect(hook.result.current).toMatchObject({ status: 'success', errorMessage: null })
  })

  it('drops a late answer for an older list', async () => {
    let answerFirst
    const firstMayAnswer = new Promise((resolve) => {
      answerFirst = resolve
    })
    let calls = 0
    let firstAnswered = false
    server.use(
      http.get('*/api/reviews/me', async () => {
        calls += 1
        if (calls > 1) return page([review('new', 'x')])
        await firstMayAnswer
        firstAnswered = true
        return page([review('old', 'x')])
      }),
    )
    const hook = renderHook(() => useMyReviews())
    await waitFor(() => expect(calls).toBe(1))
    act(() => hook.result.current.reload())
    await waitFor(() => expect(ids(hook)).toEqual(['new']))
    await act(async () => {
      answerFirst()
      await vi.waitFor(() => expect(firstAnswered).toBe(true))
      await new Promise((resolve) => setTimeout(resolve, 50)) // time for the answer to reach the hook
    })
    expect(ids(hook)).toEqual(['new'])
  })
})

describe('useDeleteReview', () => {
  function openButton(onDeleted = vi.fn()) {
    return { onDeleted, hook: renderHook(() => useDeleteReview({ onDeleted })) }
  }
  const press = (hook, reviewId) => act(() => hook.result.current.deleteReview(reviewId))

  it('deletes the review, and the page takes it off the list', async () => {
    const list = await openList()
    const { hook } = openButton((reviewId) => list.result.current.removeFromList(reviewId))
    await press(hook, REVIEW)
    expect(ids(list)).toEqual([])
    expect(ids(await openList())).toEqual([]) // also gone on the backend
  })

  it('counts a review that is already gone as deleted', async () => {
    const { hook, onDeleted } = openButton()
    await press(hook, 'gone')
    expect(onDeleted).toHaveBeenCalledExactlyOnceWith('gone')
    expect(hook.result.current).toMatchObject({ isDeleting: false, errorMessage: null })
  })

  it('reports any other failure, and the review stays', async () => {
    server.use(http.delete('*/api/reviews/:reviewId', () => HttpResponse.error()))
    const { hook, onDeleted } = openButton()
    await press(hook, REVIEW)
    expect(onDeleted).not.toHaveBeenCalled()
    expect(hook.result.current.isDeleting).toBe(false)
    expect(hook.result.current.errorMessage).toContain('Cannot reach the server')
  })
})
