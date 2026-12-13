import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { server } from '../../../mocks/server'
import { API_BASE_URL } from '../../../shared/config/apiPaths'
import { ROUTES, toProvider } from '../../../shared/config/routes'
import { ProviderDetails } from './ProviderDetails'

// Goes through every layer of the provider page, with the mocks of src/mocks/handlers/provider.js.

// Opens the page the way the search page does: the search in the link, the provider's name in the state.
function renderProvider(providerId, { state = null, query = 'cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18' } = {}) {
  const router = createMemoryRouter(
    [{ path: ROUTES.provider, element: <ProviderDetails providerId={providerId} /> }],
    { initialEntries: [{ pathname: toProvider(providerId), search: query, state }] },
  )
  render(<RouterProvider router={router} />)
}

describe('ProviderDetails', () => {
  afterEach(cleanup)

  it('shows the provider sent by the search page, and a link back', () => {
    renderProvider('mock-harborview-hostel', { state: { name: 'Harborview Hostel', subtitle: 'Motel/Hostel · Sydney, Australia' } })
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Harborview Hostel')
    expect(screen.getByText('Motel/Hostel · Sydney, Australia')).toBeTruthy()
    expect(screen.getByRole('link', { name: /Back to Search/ }).getAttribute('href')).toBe(ROUTES.search)
  })

  it('still opens from a link without that information', () => {
    renderProvider('mock-harborview-hostel')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Accommodation provider')
  })

  it('shows the averages and the feedback options customers chose', async () => {
    renderProvider('mock-harborview-hostel')
    expect(await screen.findByText('Rating: 4.6 / 5 (128 reviews)')).toBeTruthy()
    const service = within(screen.getByRole('region', { name: 'Service' }))
    expect(service.getByText('4.5 / 5')).toBeTruthy()
    const options = service.getAllByRole('listitem').map((item) => item.textContent)
    expect(options[0]).toBe('The services are highly convenient and efficient74%') // the most chosen first
    expect(options[1]).toBe('The food is delicious60%')
    expect(service.queryByText('Services were unreliable')).toBeNull() // nobody chose it
  })

  it('says "No ratings yet" instead of 0 stars', async () => {
    renderProvider('mock-banana-leaf-homestay')
    expect(await screen.findAllByText('No ratings yet')).toHaveLength(2) // header and statistics
  })

  it('keeps the page when the ratings fail, and tries again', async () => {
    let isDown = true
    server.use(
      http.get(`${API_BASE_URL}/providers/:providerId/rating-stats`, () =>
        isDown ? HttpResponse.json({ code: 'INTERNAL_ERROR', message: 'Ratings are not available.', details: [] }, { status: 500 }) : undefined,
      ),
    )
    renderProvider('mock-harborview-hostel', { state: { name: 'Harborview Hostel' } })
    expect((await screen.findByRole('alert')).textContent).toContain('Ratings are not available.')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Harborview Hostel')

    isDown = false
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Rating: 4.6 / 5 (128 reviews)')).toBeTruthy()
  })
})
