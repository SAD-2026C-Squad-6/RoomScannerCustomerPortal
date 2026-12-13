import { cleanup, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { ROUTES, toProvider } from '../../../shared/config/routes'
import { ProviderDetails } from './ProviderDetails'

// Goes through every layer of the provider page, with the mocks of src/mocks/handlers/provider.js.

// Opens the page the way the search page does: the search in the link, the provider's name in the state.
function renderProvider(providerId, { state = null, query = 'cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18' } = {}) {
  const router = createMemoryRouter(
    [{ path: ROUTES.provider, element: <ProviderDetails /> }],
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
})
