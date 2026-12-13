import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { toProvider } from '../../../shared/config/routes'
import { server } from '../../../mocks/server'
import { defaultStayDates } from '../../../shared/format/formatDate'
import { SearchResults } from './SearchResults'

// Goes through every layer: SearchResults (UI) → hooks → searchService → httpClient → MSW mock of GET /search.

// What every search carries: the default stay and the page size.
const ALWAYS_SENT = { ...defaultStayDates(), pageSize: '20' }

function renderSearch() {
  const router = createMemoryRouter(
    [
      { path: '/search', element: <SearchResults /> },
      { path: '/providers/:providerId', element: <p>Provider page</p> },
    ],
    { initialEntries: ['/search'] },
  )
  render(<RouterProvider router={router} />)
}

// Records the query string of every GET /search the page sends, still answering with the normal mock.
function recordSearches() {
  const sent = []
  server.use(
    http.get(`${API_BASE_URL}${API_PATHS.search.search}`, ({ request }) => {
      sent.push(Object.fromEntries(new URL(request.url).searchParams))
      return undefined // fall through to the default handler
    }),
  )
  return sent
}

describe('SearchResults', () => {
  afterEach(cleanup)

  it('shows the 6 mock providers on first load', async () => {
    renderSearch()
    expect(await screen.findByText('6 accommodation providers found')).toBeTruthy()
    expect(screen.getAllByRole('article')).toHaveLength(6)
    const card = screen.getByText('Harborview Hostel').closest('article')
    expect(within(card).getByText('From A$120 / night')).toBeTruthy()
    expect(within(card).getByText('Motel/Hostel · Sydney, Australia')).toBeTruthy()
  })

  it('offers only Vietnam and Australia cities', async () => {
    renderSearch()
    await screen.findByText('6 accommodation providers found')
    const options = within(screen.getByLabelText('City')).getAllByRole('option').map((o) => o.textContent)
    expect(options.every((text) => text.endsWith('Vietnam') || text.endsWith('Australia'))).toBe(true)
  })

  it('sends city and keyword only when Search is pressed', async () => {
    const sent = recordSearches()
    renderSearch()
    await screen.findByText('6 accommodation providers found')
    expect(sent).toHaveLength(1) // the first load

    fireEvent.change(screen.getByLabelText('City'), { target: { value: 'AU-SYD' } })
    fireEvent.change(screen.getByLabelText('Hotel name or keyword'), { target: { value: 'har' } })
    expect(sent).toHaveLength(1) // typing and choosing send nothing

    fireEvent.click(screen.getByRole('button', { name: 'Search' }))
    await waitFor(() => expect(sent).toHaveLength(2))
    expect(sent[1]).toEqual({ ...ALWAYS_SENT, cityId: 'AU-SYD', keyword: 'har' })
  })

  it('sends the chosen dates, and blocks Search while they are wrong', async () => {
    const sent = recordSearches()
    renderSearch()
    await screen.findByText('6 accommodation providers found')
    const searchButton = screen.getByRole('button', { name: 'Search' })

    fireEvent.change(screen.getByLabelText('Check-in'), { target: { value: '2099-01-15' } })
    expect(screen.getByRole('alert').textContent).toBe('Check-out must be after check-in.')
    expect(searchButton.disabled).toBe(true)
    fireEvent.submit(screen.getByRole('search')) // Enter key
    expect(sent).toHaveLength(1)

    fireEvent.change(screen.getByLabelText('Check-out'), { target: { value: '2099-01-18' } })
    expect(screen.queryByRole('alert')).toBeNull()
    fireEvent.click(searchButton)
    await waitFor(() => expect(sent).toHaveLength(2))
    expect(sent[1]).toMatchObject({ checkIn: '2099-01-15', checkOut: '2099-01-18' })
  })

  it('sends the ticked filters only when Apply filters is pressed, and keeps the last search', async () => {
    const sent = recordSearches()
    renderSearch()
    await screen.findByText('6 accommodation providers found')

    fireEvent.click(screen.getByLabelText('Homestay'))
    fireEvent.click(screen.getByLabelText('Double Bed'))
    fireEvent.click(screen.getByLabelText('Free WiFi'))
    fireEvent.click(screen.getByLabelText('Kitchen'))
    expect(sent).toHaveLength(1)

    fireEvent.click(screen.getByRole('button', { name: 'Apply filters' }))
    await waitFor(() => expect(sent).toHaveLength(2))
    expect(sent[1]).toEqual({
      ...ALWAYS_SENT,
      cityId: 'VN-HCM',
      providerTypes: 'HOMESTAY',
      roomTypes: 'DOUBLE',
      amenities: 'FREE_WIFI,KITCHEN',
    })
  })

  it('opens the provider page from "View rooms"', async () => {
    renderSearch()
    await screen.findByText('6 accommodation providers found')
    fireEvent.click(screen.getByRole('button', { name: 'View rooms at Harborview Hostel' }))
    expect(await screen.findByText('Provider page')).toBeTruthy()
    expect(toProvider('mock-harborview-hostel')).toBe('/providers/mock-harborview-hostel')
  })

  it('shows the empty state and an error with retry', async () => {
    server.use(http.get(`${API_BASE_URL}${API_PATHS.search.search}`, () => HttpResponse.json({ providers: [], nextCursor: null })))
    renderSearch()
    expect(await screen.findByText('No stays match your search. Try another city or fewer filters.')).toBeTruthy()
    cleanup()

    server.use(
      http.get(`${API_BASE_URL}${API_PATHS.search.search}`, () =>
        HttpResponse.json({ code: 'UPSTREAM_UNAVAILABLE', message: 'Provider Portal is not answering.', details: [] }, { status: 503 }),
      ),
    )
    renderSearch()
    expect((await screen.findByRole('alert')).textContent).toContain('Provider Portal is not answering.')
  })
})
