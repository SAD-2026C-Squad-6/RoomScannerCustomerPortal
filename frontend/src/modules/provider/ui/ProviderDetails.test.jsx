import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { server } from '../../../mocks/server'
import { API_BASE_URL } from '../../../shared/config/apiPaths'
import { ROUTES, toProvider } from '../../../shared/config/routes'
import { useAuthStore } from '../../../shared/state/authStore'
import { ProviderDetails } from './ProviderDetails'

// Goes through every layer of the provider page, with the mocks of src/mocks/handlers/provider.js.

const SEARCH = 'cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18'

// Shows the link that "View details" opened.
function RoomPageStandIn() {
  const { pathname, search } = useLocation()
  return <p>{`Room page ${pathname}${search}`}</p>
}

// Shows the page that the customer comes back to after signing in.
function LoginPageStandIn() {
  return <p>{`Login page, then ${useLocation().state.from}`}</p>
}

// Opens the page the way the search page does: the search in the link, the provider's name in the state.
function renderProvider(providerId, { state = null, query = SEARCH } = {}) {
  const router = createMemoryRouter(
    [
      { path: ROUTES.provider, element: <ProviderDetails providerId={providerId} /> },
      { path: ROUTES.room, element: <RoomPageStandIn /> },
      { path: ROUTES.login, element: <LoginPageStandIn /> },
    ],
    { initialEntries: [{ pathname: toProvider(providerId), search: query && `?${query}`, state }] },
  )
  render(<RouterProvider router={router} />)
}

const signIn = () => useAuthStore.getState().setSession({ accessToken: 't', refreshToken: 'r', role: 'CUSTOMER' })
const signOut = () => useAuthStore.getState().clearSession()

const roomList = () => within(screen.getByRole('region', { name: 'Available rooms' }))

describe('ProviderDetails', () => {
  beforeEach(signIn) // ratings and reviews are only for signed-in customers
  afterEach(() => {
    cleanup()
    signOut()
  })

  it("shows the drawn hotel with the initials when the hotel's picture can't be loaded", async () => {
    renderProvider('mock-harborview-hostel', { state: { name: 'Harborview Hostel', logoUrl: 'https://cdn.example/gone.png' } })
    const header = within((await screen.findByRole('heading', { level: 1 })).closest('header'))
    expect(header.queryByText('HH')).toBeNull()
    fireEvent.error(header.getByRole('presentation'))
    expect(header.getByText('HH')).toBeTruthy()
    expect(header.queryByRole('presentation')).toBeNull()
  })

  it('shows a guest the rooms and a sign-in link, without asking for the ratings', async () => {
    signOut()
    let ratingCalls = 0
    server.use(
      http.get(`${API_BASE_URL}/providers/:providerId/rating-stats`, () => {
        ratingCalls += 1
      }),
    )
    renderProvider('mock-harborview-hostel')
    expect(await roomList().findAllByRole('listitem')).toHaveLength(2)
    expect(screen.queryByRole('region', { name: 'Reviews' })).toBeNull()
    expect(ratingCalls).toBe(0)

    fireEvent.click(screen.getByRole('link', { name: 'Sign in to see ratings' }))
    expect(await screen.findByText(`Login page, then /providers/mock-harborview-hostel?${SEARCH}`)).toBeTruthy()
  })

  it('loads the ratings once the guest has signed in, and hides them when the session ends', async () => {
    signOut()
    renderProvider('mock-harborview-hostel')
    expect(screen.getByRole('link', { name: 'Sign in to see ratings' })).toBeTruthy()

    act(signIn)
    expect(await screen.findByText('(128 reviews)')).toBeTruthy()
    expect(screen.queryByRole('link', { name: 'Sign in to see ratings' })).toBeNull()

    act(signOut)
    expect(screen.getByRole('link', { name: 'Sign in to see ratings' })).toBeTruthy()
    expect(screen.queryByText('(128 reviews)')).toBeNull()
  })

  it('shows the provider sent by the search page, and a link back', () => {
    renderProvider('mock-harborview-hostel', { state: { name: 'Harborview Hostel', subtitle: 'Motel/Hostel · Sydney, Australia' } })
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Harborview Hostel')
    expect(screen.getByText('Motel/Hostel · Sydney, Australia')).toBeTruthy()
    expect(screen.getByRole('link', { name: /Back to Search/ }).getAttribute('href')).toBe(`${ROUTES.search}?${SEARCH}`)
  })

  it('still opens from a link without that information', () => {
    renderProvider('mock-harborview-hostel')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Accommodation provider')
  })

  it('shows the averages and the feedback options customers chose', async () => {
    renderProvider('mock-harborview-hostel')
    expect(await screen.findByText('(128 reviews)')).toBeTruthy()
    expect(screen.getAllByText('4.6 / 5')).toHaveLength(2) // header and statistics
    const service = within(screen.getByRole('region', { name: 'Service' }))
    expect(service.getByText('4.5 / 5')).toBeTruthy()
    const options = service.getAllByRole('listitem').map((item) => item.textContent)
    expect(options[0]).toBe('The services are highly convenient and efficient95 (74%)') // the most chosen first
    expect(options[1]).toBe('The food is delicious77 (60%)')
    expect(service.queryByText('Services were unreliable')).toBeNull() // nobody chose it
  })

  it('shows the top 3 feedback options per group, and the rest after "See all feedback"', async () => {
    renderProvider('mock-harborview-hostel')
    const toggle = await screen.findByRole('button', { name: 'See all feedback' })
    const service = within(screen.getByRole('region', { name: 'Service' }))
    expect(service.getAllByRole('listitem')).toHaveLength(3)
    expect(service.queryByText('Service was slow')).toBeNull() // fifth most chosen

    fireEvent.click(toggle)
    expect(toggle.getAttribute('aria-expanded')).toBe('true')
    expect(service.getAllByRole('listitem')).toHaveLength(5) // every option someone chose
    expect(service.getByText('Service was slow')).toBeTruthy()

    fireEvent.click(screen.getByRole('button', { name: 'Show less feedback' }))
    expect(service.getAllByRole('listitem')).toHaveLength(3)
  })

  it('links the review count in the header down to the reviews, and keeps the name and the search', async () => {
    renderProvider('mock-harborview-hostel', { state: { name: 'Harborview Hostel' } })
    const link = await screen.findByRole('link', { name: '(128 reviews)' })
    expect(link.getAttribute('href')).toBe(`${toProvider('mock-harborview-hostel')}?${SEARCH}#reviews`)

    fireEvent.click(link)
    expect(await screen.findByRole('heading', { level: 1, name: 'Harborview Hostel' })).toBeTruthy()
    expect((await screen.findByRole('region', { name: 'Reviews' })).id).toBe('reviews')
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
    expect(await screen.findByText('(128 reviews)')).toBeTruthy()
  })

  it('lists all rooms with rooms left and price, and opens one with the same search', async () => {
    renderProvider('mock-harborview-hostel')
    const rows = (await roomList().findAllByRole('listitem')).map((row) => row.textContent)
    expect(rows).toEqual(['Single/Twin Bed5 rooms left$78 / nightView details', 'Double Bed2 rooms left$123 / nightView details'])
    expect(roomList().getByText('Jan 15 – Jan 18, 2099')).toBeTruthy()
    expect(roomList().queryByRole('button', { name: 'Show all rooms' })).toBeNull() // nothing was filtered

    fireEvent.click(roomList().getByRole('button', { name: 'View details of Single/Twin Bed' }))
    expect(await screen.findByText(`Room page /providers/mock-harborview-hostel/rooms/mock-hv-twin?${SEARCH}`)).toBeTruthy()
  })

  it('lists only the matching rooms after a filtered search, until "Show all rooms"', async () => {
    const query = `${SEARCH}&amenities=KITCHEN`
    renderProvider('mock-harborview-hostel', { query, state: { name: 'Harborview Hostel', searchQuery: query } })
    expect(await roomList().findAllByRole('listitem')).toHaveLength(1)
    expect(roomList().getByText('Double Bed')).toBeTruthy()

    fireEvent.click(roomList().getByRole('button', { name: 'Show all rooms' }))
    expect(await roomList().findByText('Single/Twin Bed')).toBeTruthy()
    expect(roomList().getAllByRole('listitem')).toHaveLength(2)
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Harborview Hostel') // the header stays
    // Back to Search still has the filter.
    expect(screen.getByRole('link', { name: /Back to Search/ }).getAttribute('href')).toBe(`${ROUTES.search}?${query}`)
  })

  it('says when no room is free, and when the Provider Portal does not answer', async () => {
    renderProvider('mock-harborview-hostel', { query: `${SEARCH}&roomTypes=BUNK` })
    expect(await roomList().findByText('No rooms available for your dates.')).toBeTruthy()
    cleanup()
    renderProvider('mock-harborview-hostel', { query: `${SEARCH}&keyword=timeout` })
    expect((await roomList().findByRole('alert')).textContent).toContain('Provider Portal is not responding.')
    expect(await screen.findByText('(128 reviews)')).toBeTruthy() // the ratings still show
  })

  it('asks for a search when the link has none', () => {
    renderProvider('mock-harborview-hostel', { query: '' })
    expect(roomList().getByRole('link', { name: /Choose a city and dates/ }).getAttribute('href')).toBe(ROUTES.search)
  })

  it('shows the 4 newest reviews, and the rest 20 at a time in the window', async () => {
    renderProvider('mock-harborview-hostel')
    const reviews = within(await screen.findByRole('region', { name: 'Reviews' }))
    expect(reviews.getAllByRole('listitem')).toHaveLength(4)

    fireEvent.click(reviews.getByRole('button', { name: 'See all reviews' }))
    const dialog = within(screen.getByRole('dialog', { name: 'All reviews' }))
    expect(dialog.getByText('Showing 20 of 128 reviews, newest first')).toBeTruthy()
    expect(dialog.getAllByRole('listitem')).toHaveLength(20)
    // The list is a named Tab stop, so the keyboard can still scroll it once Load more is gone.
    expect(dialog.getByRole('region', { name: 'All reviews' }).tabIndex).toBe(0)

    fireEvent.click(dialog.getByRole('button', { name: 'Load more reviews' }))
    expect(await dialog.findByText('Showing 40 of 128 reviews, newest first')).toBeTruthy()

    fireEvent.keyDown(document, { key: 'Escape' })
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(reviews.getAllByRole('listitem')).toHaveLength(4) // the page still shows 4
  })

  it.each([
    ['mock-nha-be-garden-motel', 2],
    ['mock-cu-chi-countryside-homestay', 4],
  ])('has no "See all reviews" when everything is already on the page (%s)', async (providerId, count) => {
    renderProvider(providerId)
    const reviews = within(await screen.findByRole('region', { name: 'Reviews' }))
    expect(reviews.getAllByRole('listitem')).toHaveLength(count)
    expect(reviews.queryByRole('button')).toBeNull()
  })

  it('says "No reviews yet" when there are none', async () => {
    renderProvider('mock-banana-leaf-homestay')
    expect(await screen.findByText('No reviews yet')).toBeTruthy()
  })

  it('keeps the loaded reviews when the next 20 fail, and tries again', async () => {
    let isDown = true
    server.use(
      http.get(`${API_BASE_URL}/providers/:providerId/rating-stats`, ({ request }) =>
        isDown && new URL(request.url).searchParams.has('commentsCursor')
          ? HttpResponse.json({ code: 'INTERNAL_ERROR', message: 'Reviews are not available.', details: [] }, { status: 500 })
          : undefined,
      ),
    )
    renderProvider('mock-harborview-hostel')
    fireEvent.click(await screen.findByRole('button', { name: 'See all reviews' }))
    const dialog = within(screen.getByRole('dialog'))
    fireEvent.click(dialog.getByRole('button', { name: 'Load more reviews' }))
    expect((await dialog.findByRole('alert')).textContent).toContain('Reviews are not available.')
    expect(dialog.getAllByRole('listitem')).toHaveLength(20)

    isDown = false
    fireEvent.click(dialog.getByRole('button', { name: 'Try again' }))
    expect(await dialog.findByText('Showing 40 of 128 reviews, newest first')).toBeTruthy()
  })

  it('starts again from the first 20 when the reviews changed in the meantime', async () => {
    let hasChanged = false
    server.use(
      http.get(`${API_BASE_URL}/providers/:providerId/rating-stats`, ({ request }) =>
        hasChanged && new URL(request.url).searchParams.has('commentsCursor')
          ? HttpResponse.json({ code: 'COMMENTS_CHANGED', message: 'Reviews changed.', details: [] }, { status: 409 })
          : undefined,
      ),
    )
    renderProvider('mock-harborview-hostel')
    fireEvent.click(await screen.findByRole('button', { name: 'See all reviews' }))
    const dialog = within(screen.getByRole('dialog'))
    fireEvent.click(dialog.getByRole('button', { name: 'Load more reviews' }))
    expect(await dialog.findByText('Showing 40 of 128 reviews, newest first')).toBeTruthy()

    hasChanged = true
    fireEvent.click(dialog.getByRole('button', { name: 'Load more reviews' }))
    expect(await dialog.findByText('Showing 20 of 128 reviews, newest first')).toBeTruthy()
    expect(dialog.getByText('The reviews have changed. Showing the newest ones.')).toBeTruthy()
    expect(dialog.queryByRole('alert')).toBeNull()

    // The next load works, so the message goes away.
    hasChanged = false
    fireEvent.click(dialog.getByRole('button', { name: 'Load more reviews' }))
    expect(await dialog.findByText('Showing 40 of 128 reviews, newest first')).toBeTruthy()
    expect(dialog.queryByText(/reviews have changed/)).toBeNull()
  })

  it('no longer says that the reviews changed when the window is closed and opened again', async () => {
    // This hotel's mock answers COMMENTS_CHANGED after 40 reviews.
    renderProvider('mock-circular-quay-hotel')
    fireEvent.click(await screen.findByRole('button', { name: 'See all reviews' }))
    fireEvent.click(screen.getByRole('button', { name: 'Load more reviews' }))
    expect(await screen.findByText(/^Showing 40 of/)).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Load more reviews' }))
    expect(await screen.findByText(/reviews have changed/)).toBeTruthy()

    fireEvent.click(screen.getByRole('button', { name: 'Close' }))
    fireEvent.click(screen.getByRole('button', { name: 'See all reviews' }))
    expect(screen.getByText(/^Showing 20 of/)).toBeTruthy()
    expect(screen.queryByText(/reviews have changed/)).toBeNull()
  })
})
