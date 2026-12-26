import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ALL_MOCK_BOOKINGS } from '../../../mocks/data/bookingData'
import { resetReviewMocks } from '../../../mocks/handlers/reviews'
import { server } from '../../../mocks/server'
import { reviewService } from '../services/reviewService'
import { useReviewSource } from './useReviewSource'
import { useSaveReview } from './useSaveReview'

const TO_REVIEW = 'bkg_mock_0003' // Saigon River Boutique, in Not Reviewed
const CANCELLED = 'bkg_mock_0005'
const REVIEWED = 'bkg_mock_0006' // Fitzroy Courtyard Lodge, reviewed by mock-review-1
const REVIEW = 'mock-review-1'

const BODY = {
  overall: 4,
  comment: 'Great stay.',
  subcategories: {
    service: { stars: 4, feedbackOptions: ['SERVICE_HIGH_2'] },
    friendliness: { stars: 5, feedbackOptions: [] },
    room: { stars: 3, feedbackOptions: ['ROOM_MID_1'] },
  },
}

// An answer that waits until the test lets it go.
function gate() {
  let open
  const opened = new Promise((resolve) => {
    open = resolve
  })
  return { open, opened }
}
const wait = () => new Promise((resolve) => setTimeout(resolve, 50)) // time for an answer to reach the hook

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetReviewMocks()
})
afterEach(cleanup)

describe('useReviewSource', () => {
  async function openSource(props) {
    const hook = renderHook((current) => useReviewSource(current), { initialProps: props })
    await waitFor(() => expect(hook.result.current.status).not.toBe('loading'))
    return hook
  }
  const page = (items, nextCursor = null) => HttpResponse.json({ items, nextCursor, total: null })
  const review = (reviewId) => ({ reviewId, version: 1, bookingRef: REVIEWED, ...BODY })

  it('finds the stay to review', async () => {
    const { checkIn, checkOut } = ALL_MOCK_BOOKINGS.find((booking) => booking.bookingRef === TO_REVIEW)
    const hook = await openSource({ bookingRef: TO_REVIEW })
    expect(hook.result.current).toMatchObject({
      status: 'success',
      stay: { providerName: 'Saigon River Boutique', checkIn, checkOut },
      providerId: 'mock-saigon-river-boutique',
      review: null,
    })
  })

  it.each([CANCELLED, REVIEWED, 'unknown', null])('does not open for a booking that cannot be reviewed (%s)', async (bookingRef) => {
    expect((await openSource({ bookingRef })).result.current.status).toBe('notFound')
  })

  it('reports an error when the bookings cannot be loaded, and loads again', async () => {
    server.use(http.get('*/api/bookings/me', () => HttpResponse.error()))
    const hook = await openSource({ bookingRef: TO_REVIEW })
    expect(hook.result.current.status).toBe('error')
    expect(hook.result.current.errorMessage).toContain('Cannot reach the server')
    server.resetHandlers()
    act(() => hook.result.current.reload())
    await waitFor(() => expect(hook.result.current.status).toBe('success'))
  })

  it('finds the review to edit, with its version and stay', async () => {
    const hook = await openSource({ reviewId: REVIEW })
    expect(hook.result.current).toMatchObject({
      status: 'success',
      review: { reviewId: REVIEW, version: 1, overall: 5 },
      stay: { providerName: 'Fitzroy Courtyard Lodge' },
    })
  })

  it('looks on every page for the review', async () => {
    server.use(
      http.get('*/api/reviews/me', ({ request }) =>
        new URL(request.url).searchParams.get('cursor') === 'page-2' ? page([review('r2')]) : page([review('r1')], 'page-2'),
      ),
    )
    expect((await openSource({ reviewId: 'r2' })).result.current.review.reviewId).toBe('r2')
    expect((await openSource({ reviewId: 'r3' })).result.current.status).toBe('notFound')
  })

  it('opens the review without its stay when the bookings cannot be loaded', async () => {
    server.use(http.get('*/api/bookings/me', () => HttpResponse.error()))
    const hook = await openSource({ reviewId: REVIEW })
    expect(hook.result.current).toMatchObject({ status: 'success', stay: null, review: { reviewId: REVIEW } })
  })

  it('drops a late answer for an earlier review', async () => {
    const first = gate()
    let calls = 0
    let firstAnswered = false
    server.use(
      http.get('*/api/reviews/me', async () => {
        calls += 1
        if (calls > 1) return page([review('second')])
        await first.opened
        firstAnswered = true
        return page([review('first')])
      }),
    )
    const hook = renderHook((props) => useReviewSource(props), { initialProps: { reviewId: 'first' } })
    await waitFor(() => expect(calls).toBe(1))
    hook.rerender({ reviewId: 'second' })
    await waitFor(() => expect(hook.result.current.review?.reviewId).toBe('second'))
    await act(async () => {
      first.open()
      await vi.waitFor(() => expect(firstAnswered).toBe(true))
      await wait()
    })
    expect(hook.result.current.review.reviewId).toBe('second')
  })
})

describe('useSaveReview', () => {
  const NEW = { bookingRef: TO_REVIEW, providerId: 'mock-saigon-river-boutique', body: BODY }

  function openForm({ isFieldKnown = true } = {}) {
    const report = { onSaved: vi.fn(), onFieldErrors: vi.fn(() => isFieldKnown) }
    return { report, hook: renderHook(() => useSaveReview(report)) }
  }
  const submit = (hook, input) => act(() => hook.result.current.save(input))
  const refuse = (method, status, code, details = []) =>
    server.use(http[method]('*/api/reviews*', () => HttpResponse.json({ code, message: 'From the backend.', details }, { status })))

  it('saves a new review', async () => {
    const { report, hook } = openForm()
    await submit(hook, NEW)
    expect(report.onSaved).toHaveBeenCalledOnce()
    expect(hook.result.current).toMatchObject({ isSaving: false, problem: null })
    expect((await reviewService.getMyReviews()).items[0]).toMatchObject({ ...BODY, bookingRef: TO_REVIEW, version: 1 })
  })

  it('saves an edit as the next version', async () => {
    const { report, hook } = openForm()
    await submit(hook, { review: { reviewId: REVIEW, version: 1 }, body: { ...BODY, comment: null } })
    expect(report.onSaved).toHaveBeenCalledOnce()
    expect((await reviewService.getMyReviews()).items).toMatchObject([{ reviewId: REVIEW, version: 2, overall: 4, comment: null }])
  })

  it.each([
    [409, 'REVIEW_EXISTS', undefined, 'exists', 'You have already reviewed this stay.'],
    [403, 'REVIEW_NOT_ELIGIBLE', 'STAY_NOT_STARTED', 'notAllowed', 'You can review this stay from your check-in day.'],
    [403, 'REVIEW_NOT_ELIGIBLE', 'BOOKING_CANCELLED', 'notAllowed', "This booking was cancelled, so it can't be reviewed."],
    [403, 'REVIEW_NOT_ELIGIBLE', 'NOT_CONFIRMED', 'notAllowed', "This booking can't be reviewed."],
    [404, 'NOT_FOUND', undefined, 'notAllowed', "This booking can't be reviewed."],
    [502, 'REVIEW_ELIGIBILITY_UNAVAILABLE', undefined, 'retry', "We can't check your booking right now. Please try again."],
    [504, 'PARTNER_TIMEOUT', undefined, 'retry', "We can't check your booking right now. Please try again."],
    [503, 'REVIEW_READ_UNAVAILABLE', undefined, 'retry', 'From the backend.'],
  ])('explains %i %s %s', async (status, code, issue, kind, message) => {
    refuse('post', status, code, issue ? [{ field: 'bookingRef', issue }] : [])
    const { report, hook } = openForm()
    await submit(hook, NEW)
    expect(hook.result.current).toMatchObject({ isSaving: false, problem: { kind, message } })
    expect(report.onSaved).not.toHaveBeenCalled()
  })

  it('explains an edit of an old version, and of a review that is gone', async () => {
    const { hook } = openForm()
    await submit(hook, { review: { reviewId: REVIEW, version: 7 }, body: BODY })
    expect(hook.result.current.problem).toEqual({ kind: 'conflict', message: 'This review was changed somewhere else.' })
    await submit(hook, { review: { reviewId: 'gone', version: 1 }, body: BODY })
    expect(hook.result.current.problem).toEqual({ kind: 'gone', message: 'This review no longer exists.' })
  })

  it('leaves a refused field to the form, or says it when the form does not have it', async () => {
    const details = [{ field: 'service', issue: 'invalid' }]
    refuse('post', 400, 'VALIDATION_FAILED', details)
    const { report, hook } = openForm()
    await submit(hook, NEW)
    expect(report.onFieldErrors).toHaveBeenCalledExactlyOnceWith(details)
    expect(hook.result.current.problem).toBeNull()

    const other = openForm({ isFieldKnown: false })
    await submit(other.hook, NEW)
    expect(other.hook.result.current.problem).toEqual({ kind: 'retry', message: 'From the backend.' })
  })

  it('can be sent again after a failure', async () => {
    server.use(http.post('*/api/reviews', () => HttpResponse.error()))
    const { report, hook } = openForm()
    await submit(hook, NEW)
    expect(hook.result.current.problem.message).toContain('Cannot reach the server')
    server.resetHandlers()
    await submit(hook, NEW)
    expect(hook.result.current.problem).toBeNull()
    expect(report.onSaved).toHaveBeenCalledOnce()
  })

  it('does not report a save after the customer has left the page', async () => {
    const answer = gate()
    server.use(
      http.post('*/api/reviews', async () => {
        await answer.opened
        return HttpResponse.json({}, { status: 201 })
      }),
    )
    const { report, hook } = openForm()
    let saving
    act(() => {
      saving = hook.result.current.save(NEW)
    })
    expect(hook.result.current.isSaving).toBe(true)
    hook.unmount()
    answer.open()
    await saving
    expect(report.onSaved).not.toHaveBeenCalled()
  })
})
