import { cleanup, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { ROUTES, toProvider, toRoom } from '../shared/config/routes'
import { ProviderPage } from './ProviderPage'
import { RoomDetailPage } from './RoomDetailPage'

// Pages compose modules: each page reads the ids from the URL and passes them down as props.

function renderAt(path, element, url) {
  const router = createMemoryRouter([{ path, element }], { initialEntries: [url] })
  render(<RouterProvider router={router} />)
}

describe('pages that compose two modules', () => {
  afterEach(cleanup)

  it('room detail: Room details + Booking panel, with the room from the URL', () => {
    renderAt(ROUTES.room, <RoomDetailPage />, toRoom('p-1', 'r-7'))
    expect(screen.getByRole('region', { name: 'Room details' }).textContent).toContain('Room r-7')
    expect(screen.getByRole('complementary', { name: 'Booking panel' }).textContent).toContain('Booking request')
  })

  it('provider: the provider rooms + the rating statistics', () => {
    renderAt(ROUTES.provider, <ProviderPage />, toProvider('p-1'))
    expect(screen.getByRole('region', { name: 'Provider rooms' }).textContent).toContain('p-1')
    expect(screen.getByRole('complementary', { name: 'Rating statistics' })).toBeTruthy()
  })
})
