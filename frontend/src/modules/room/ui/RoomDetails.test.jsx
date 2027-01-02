import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { server } from '../../../mocks/server'
import { API_BASE_URL } from '../../../shared/config/apiPaths'
import { ROUTES, toProvider, toRoom } from '../../../shared/config/routes'
import { RoomDetails } from './RoomDetails'

// Goes through every layer of the room page, with the rooms of src/mocks/handlers/provider.js.

const SEARCH = 'cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18'
const PROVIDER = { name: 'Harborview Hostel', subtitle: 'Motel/Hostel · Sydney, Australia' }

// Stands in for the booking panel: shows what it is given.
const panel = ({ room, cityId, checkIn, checkOut }) => <p>{`Panel ${room.pricePerNight.amount} ${cityId} ${checkIn} ${checkOut}`}</p>

function renderRoom(roomId, { providerId = 'mock-harborview-hostel', query = SEARCH, state = PROVIDER } = {}) {
  const router = createMemoryRouter(
    [{ path: ROUTES.room, element: <RoomDetails providerId={providerId} roomId={roomId} renderBookingPanel={panel} /> }],
    { initialEntries: [{ pathname: toRoom(providerId, roomId), search: query, state }] },
  )
  render(<RouterProvider router={router} />)
}

describe('RoomDetails', () => {
  afterEach(cleanup)

  it('shows the room and its provider, and gives the room, the city and the dates to the booking panel', async () => {
    renderRoom('mock-hv-twin')
    expect((await screen.findByRole('heading', { level: 1 })).textContent).toBe('Single/Twin Bed')
    expect(screen.getByText('Harborview Hostel · Motel/Hostel · Sydney, Australia')).toBeTruthy()
    expect(screen.getByText('5 rooms left')).toBeTruthy()
    expect(screen.getByText('Panel 7800 AU-SYD 2099-01-15 2099-01-18')).toBeTruthy()
    expect(screen.getByRole('link', { name: /Back to Provider/ }).getAttribute('href')).toBe(
      `${toProvider('mock-harborview-hostel')}?${SEARCH}`,
    )
  })

  it('shows the Premium discount as a percentage or an amount, and nothing without one', async () => {
    renderRoom('mock-hv-twin')
    expect(await screen.findByText('Premium members get 10% off this room.')).toBeTruthy()
    cleanup()
    renderRoom('mock-circular-quay-hotel-2', { providerId: 'mock-circular-quay-hotel' })
    expect(await screen.findByText('Premium members get $40 off this room.')).toBeTruthy()
    cleanup()
    renderRoom('mock-harborview-hostel-2')
    await screen.findByText('Double Bed')
    expect(screen.queryByText(/Premium members/)).toBeNull()
  })

  it('makes a small photo the large one when it is clicked', async () => {
    renderRoom('mock-hv-twin')
    expect(await screen.findByAltText('Single/Twin Bed, photo 1 of 3')).toBeTruthy()
    const second = screen.getByRole('button', { name: 'Show photo 2' })
    fireEvent.click(second)
    expect(screen.getByAltText('Single/Twin Bed, photo 2 of 3').src).toBe(second.querySelector('img').src)
  })

  it("says so when a photo can't be loaded, and still shows the others", async () => {
    renderRoom('mock-hv-twin')
    fireEvent.error(await screen.findByAltText('Single/Twin Bed, photo 1 of 3'))
    expect(screen.getByText("This photo can't be loaded")).toBeTruthy()
    expect(screen.queryByAltText('Single/Twin Bed, photo 1 of 3')).toBeNull()

    const second = screen.getByRole('button', { name: 'Show photo 2' })
    fireEvent.click(second)
    expect(screen.getByAltText('Single/Twin Bed, photo 2 of 3')).toBeTruthy()
    expect(screen.queryByText("This photo can't be loaded")).toBeNull()

    fireEvent.error(second.querySelector('img')) // the small one: an empty box, the button stays
    expect(second.querySelector('img')).toBeNull()
  })

  it('has no small photos for a single photo, and says when there are none', async () => {
    const query = SEARCH.replace('AU-SYD', 'VN-HCM')
    renderRoom('mock-mai-house-1', { providerId: 'mock-mai-house', query })
    expect(await screen.findByAltText('Single/Twin Bed, photo 1 of 1')).toBeTruthy()
    expect(screen.queryByRole('button', { name: /Show photo/ })).toBeNull()
    cleanup()
    renderRoom('mock-mai-house-2', { providerId: 'mock-mai-house', query })
    expect(await screen.findByText('No photos yet')).toBeTruthy()
  })

  it('lists every service of the room, not only the searched one', async () => {
    renderRoom('mock-harborview-hostel-2', { query: `${SEARCH}&amenities=KITCHEN` })
    const amenities = within(await screen.findByRole('region', { name: 'Amenities' }))
    expect(amenities.getAllByRole('listitem').map((item) => item.textContent)).toEqual(['Free WiFi', 'Kitchen', 'Washing machine'])
  })

  it('leaves out the services and the description when the API sends none', async () => {
    const room = { roomId: 'r-1', name: 'Loft', quantityAvailable: 1, pricePerNight: { amount: 100, currency: 'USD' }, images: [], amenities: [], premiumDiscount: null }
    server.use(http.get(`${API_BASE_URL}/providers/:providerId/rooms`, () => HttpResponse.json({ rooms: [room] })))
    renderRoom('r-1')
    expect(await screen.findByText('1 room left')).toBeTruthy()
    expect(screen.queryByRole('region', { name: 'Description' })).toBeNull()
    expect(screen.queryByRole('region', { name: 'Amenities' })).toBeNull()
  })

  it('says when the room is not free for the dates, without a booking panel', async () => {
    renderRoom('nothing')
    expect(await screen.findByText('This room is not available for your dates.')).toBeTruthy()
    expect(screen.queryByText(/Panel/)).toBeNull()
  })

  it('says when the Provider Portal does not answer, and tries again', async () => {
    let isDown = true
    server.use(
      http.get(`${API_BASE_URL}/providers/:providerId/rooms`, () =>
        isDown ? HttpResponse.json({ code: 'PARTNER_TIMEOUT', message: 'timeout', details: [] }, { status: 504 }) : undefined,
      ),
    )
    renderRoom('mock-hv-twin')
    expect((await screen.findByRole('alert')).textContent).toContain('Provider Portal is not responding.')

    isDown = false
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Single/Twin Bed')).toBeTruthy()
  })

  it('asks for a search when the link has none', () => {
    renderRoom('mock-hv-twin', { query: '' })
    expect(screen.getByRole('link', { name: /Choose a city and dates/ }).getAttribute('href')).toBe(ROUTES.search)
  })
})
