import { cleanup, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, expect, it } from 'vitest'
import { resetReviewMocks } from '../mocks/handlers/reviews'
import { ROUTES, toEditReview, toNewReview } from '../shared/config/routes'
import { ReviewFormPage } from './ReviewFormPage'

// The two URLs of the review form: each one opens the right form with the id from the URL.

const openPage = (url) => {
  const routes = [ROUTES.newReview, ROUTES.editReview].map((path) => ({ path, element: <ReviewFormPage /> }))
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [url] })} />)
}

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetReviewMocks()
})
afterEach(cleanup)

it.each([
  ['Write a review', toNewReview('bkg_mock_0003'), 'Saigon River Boutique'],
  ['Edit review', toEditReview('mock-review-1'), 'Fitzroy Courtyard Lodge'],
])('opens "%s"', async (title, url, hotel) => {
  openPage(url)
  expect(await screen.findByText(hotel)).toBeTruthy()
  expect(screen.getByRole('heading', { level: 1, name: title })).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Submit review' })).toBeTruthy()
})

it('says so when the URL has no booking', async () => {
  openPage(ROUTES.newReview)
  expect((await screen.findByRole('alert')).textContent).toContain("This booking can't be reviewed.")
})
