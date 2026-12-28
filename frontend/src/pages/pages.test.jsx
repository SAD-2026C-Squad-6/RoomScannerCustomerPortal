import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { ROUTES, toRoom } from '../shared/config/routes'
import { RoomDetailPage } from './RoomDetailPage'

// Pages compose modules: each page reads the ids from the URL and passes them down as props.

function renderAt(path, element, url) {
  const router = createMemoryRouter([{ path, element }], { initialEntries: [url] })
  render(<RouterProvider router={router} />)
}

describe('pages that compose two modules', () => {
  afterEach(cleanup)

  it('room detail: Room details + Booking panel, with the real price of the room from the URL', async () => {
    const link = `${toRoom('mock-harborview-hostel', 'mock-harborview-hostel-2')}?cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18`
    renderAt(ROUTES.room, <RoomDetailPage />, link)
    expect((await screen.findByRole('heading', { level: 1 })).textContent).toBe('Double Bed')
    const panel = screen.getByRole('complementary', { name: 'Booking panel' })
    expect(panel.textContent).toContain('$123 / night')
    expect(screen.getByLabelText('Check-in date').value).toBe('2099-01-15') // the searched dates
    // 2 rooms are left: the counter stops at 2.
    fireEvent.click(screen.getByRole('button', { name: 'Increase rooms' }))
    expect(screen.getByRole('button', { name: 'Increase rooms' }).disabled).toBe(true)
  })

  it('room detail: shows a price with cents, and the total for 3 nights', async () => {
    const link = `${toRoom('mock-henry-suites', 'mock-henry-suites-1')}?cityId=VN-HCM&checkIn=2099-01-15&checkOut=2099-01-18`
    renderAt(ROUTES.room, <RoomDetailPage />, link)
    const panel = await screen.findByRole('complementary', { name: 'Booking panel' })
    expect(panel.textContent).toContain('$82.50 / night')
    expect(panel.textContent).toContain('$247.50')
  })
})
