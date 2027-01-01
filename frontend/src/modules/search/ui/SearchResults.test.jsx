import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider, useLocation } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { toProvider } from '../../../shared/config/routes'
import { server } from '../../../mocks/server'
import { defaultStayDates } from '../../../shared/format/formatDate'
import { HomeSearch } from './HomeSearch'
import { SearchResults } from './SearchResults'

// Goes through every layer: SearchResults (UI) → hooks → searchService → httpClient → MSW mock of GET /search.

// What every search carries: the default stay and the page size.
const ALWAYS_SENT = { ...defaultStayDates(), pageSize: '20' }

const FIRST_PAGE = '20+ accommodation providers found' // Ho Chi Minh City: 24 mock providers, 20 per page

// Picks a city and presses Search.
function searchIn(cityId, keyword = '') {
  fireEvent.change(screen.getByLabelText('City'), { target: { value: cityId } })
  fireEvent.change(screen.getByLabelText('Hotel name or keyword'), { target: { value: keyword } })
  fireEvent.click(screen.getByRole('button', { name: 'Search' }))
}

// Shows what the search hands over to the provider page.
function ProviderPageStandIn() {
  const { pathname, search, state } = useLocation()
  return <pre>{JSON.stringify({ pathname, query: Object.fromEntries(new URLSearchParams(search)), name: state.name, subtitle: state.subtitle })}</pre>
}

function renderSearch(link = '/search') {
  const router = createMemoryRouter(
    [
      { path: '/search', element: <SearchResults /> },
      { path: '/providers/:providerId', element: <ProviderPageStandIn /> },
    ],
    { initialEntries: [link] },
  )
  render(<RouterProvider router={router} />)
  return router
}

// The search box of the home page; its Search button opens /search.
function renderHomeSearch() {
  const router = createMemoryRouter([{ path: '/', element: <HomeSearch /> }, { path: '/search', element: <p>Search page</p> }])
  render(<RouterProvider router={router} />)
  return router
}

const CITIES_FAILED = "The cities can't be loaded. Reload the page."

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
  afterEach(() => {
    cleanup()
    vi.unstubAllGlobals()
  })

  it('loads the next page when the end of the list comes on screen', async () => {
    let scrollToEnd
    vi.stubGlobal('IntersectionObserver', class {
      constructor(callback) {
        scrollToEnd = () => callback([{ isIntersecting: true }])
      }
      observe() {}
      disconnect() {}
    })
    const sent = recordSearches()
    renderSearch()
    await screen.findByText(FIRST_PAGE)
    await waitFor(() => expect(scrollToEnd).toBeDefined())
    expect(sent).toHaveLength(1) // only the first 20

    await act(() => scrollToEnd())
    expect(await screen.findByText('24 accommodation providers found')).toBeTruthy()
    expect(sent.map((params) => params.cursor)).toEqual([undefined, '20'])
  })

  it('shows the first page, then the rest with "Load more providers"', async () => {
    renderSearch()
    expect(await screen.findByText(FIRST_PAGE)).toBeTruthy()
    expect(screen.getAllByRole('article')).toHaveLength(20)

    fireEvent.click(screen.getByRole('button', { name: 'Load more providers' }))
    expect(await screen.findByText('24 accommodation providers found')).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Load more providers' })).toBeNull() // nothing left
  })

  it('shows type, searched city, lowest price and rating on a card', async () => {
    renderSearch()
    await screen.findByText(FIRST_PAGE)
    searchIn('AU-SYD')
    expect(await screen.findByText('4 accommodation providers found')).toBeTruthy()
    const card = screen.getByText('Harborview Hostel').closest('article')
    expect(within(card).getByText('From $78 / night')).toBeTruthy()
    expect(within(card).getByText('Motel/Hostel · Sydney, Australia')).toBeTruthy()
    expect(within(card).getByText('4.6 / 5')).toBeTruthy()
  })

  it('offers only Vietnam and Australia cities', async () => {
    renderSearch()
    await screen.findByText(FIRST_PAGE)
    const options = within(screen.getByLabelText('City')).getAllByRole('option').map((o) => o.textContent)
    expect(options.every((text) => text.endsWith('Vietnam') || text.endsWith('Australia'))).toBe(true)
  })

  it('sends city and keyword only when Search is pressed', async () => {
    const sent = recordSearches()
    renderSearch()
    await screen.findByText(FIRST_PAGE)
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
    await screen.findByText(FIRST_PAGE)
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
    await screen.findByText(FIRST_PAGE)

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

  it('opens the provider page from "View rooms", with the search and the provider\'s name', async () => {
    renderSearch()
    await screen.findByText(FIRST_PAGE)
    searchIn('AU-SYD')
    fireEvent.click(await screen.findByRole('button', { name: 'View rooms at Harborview Hostel' }))
    expect(JSON.parse((await screen.findByText(/pathname/)).textContent)).toEqual({
      pathname: toProvider('mock-harborview-hostel'),
      query: { ...ALWAYS_SENT, cityId: 'AU-SYD' },
      name: 'Harborview Hostel',
      subtitle: 'Motel/Hostel · Sydney, Australia',
    })
  })

  it('opens with the search in the link', async () => {
    const sent = recordSearches()
    renderSearch('/search?cityId=AU-SYD&checkIn=2099-01-15&checkOut=2099-01-18&keyword=har&amenities=KITCHEN')
    await screen.findByText(/providers found/)
    expect(screen.getByLabelText('City').value).toBe('AU-SYD')
    expect(screen.getByLabelText('Check-in').value).toBe('2099-01-15')
    expect(screen.getByLabelText('Kitchen').checked).toBe(true)
    expect(sent).toEqual([
      { cityId: 'AU-SYD', checkIn: '2099-01-15', checkOut: '2099-01-18', keyword: 'har', amenities: 'KITCHEN', pageSize: '20' },
    ])
  })

  it.each([
    ['only a city, as in an event notification', '/search?cityId=VN-VTR'],
    ['dates in the past', '/search?cityId=VN-VTR&checkIn=2020-01-15&checkOut=2020-01-18'],
  ])('uses the default dates when the link has %s', async (_, link) => {
    const sent = recordSearches()
    renderSearch(link)
    expect(await screen.findByText('1 accommodation providers found')).toBeTruthy()
    expect(sent).toEqual([{ ...ALWAYS_SENT, cityId: 'VN-VTR' }])
  })

  it('follows a notification that is opened while the page is on screen', async () => {
    const router = renderSearch()
    await screen.findByText(FIRST_PAGE)
    await act(() => router.navigate('/search?cityId=VN-VTR'))
    expect(await screen.findByText('1 accommodation providers found')).toBeTruthy()
    expect(screen.getByLabelText('City').value).toBe('VN-VTR')
  })

  it('keeps ticked boxes that were not applied when Search is pressed', async () => {
    renderSearch()
    await screen.findByText(FIRST_PAGE)
    fireEvent.click(screen.getByLabelText('Kitchen'))
    searchIn('AU-SYD')
    await screen.findByText('4 accommodation providers found')
    expect(screen.getByLabelText('Kitchen').checked).toBe(true)
  })

  it('keeps the search when the customer comes back from a provider', async () => {
    const router = renderSearch()
    await screen.findByText(FIRST_PAGE)
    searchIn('AU-SYD')
    fireEvent.click(await screen.findByRole('button', { name: 'View rooms at Harborview Hostel' }))
    await screen.findByText(/pathname/)

    await act(() => router.navigate(-1))
    expect(await screen.findByText('4 accommodation providers found')).toBeTruthy()
    expect(screen.getByLabelText('City').value).toBe('AU-SYD')
  })

  it('says when the Provider Portal does not answer, and tries again', async () => {
    let isDown = true
    server.use(
      http.get(`${API_BASE_URL}${API_PATHS.search.search}`, () =>
        isDown ? HttpResponse.json({ code: 'PARTNER_TIMEOUT', message: 'timeout', details: [] }, { status: 504 }) : undefined,
      ),
    )
    renderSearch()
    expect((await screen.findByRole('alert')).textContent).toContain('Provider Portal is not responding. Please try again.')
    isDown = false
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText(FIRST_PAGE)).toBeTruthy()
  })

  it('keeps the list when the next page fails, and tries that page again', async () => {
    let isDown = true
    server.use(
      http.get(`${API_BASE_URL}${API_PATHS.search.search}`, ({ request }) =>
        isDown && new URL(request.url).searchParams.has('cursor')
          ? HttpResponse.json({ code: 'PARTNER_TIMEOUT', message: 'timeout', details: [] }, { status: 504 })
          : undefined,
      ),
    )
    renderSearch()
    await screen.findByText(FIRST_PAGE)
    fireEvent.click(screen.getByRole('button', { name: 'Load more providers' }))
    expect((await screen.findByRole('alert')).textContent).toContain('Provider Portal is not responding.')
    expect(screen.getAllByRole('article')).toHaveLength(20)

    isDown = false
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('24 accommodation providers found')).toBeTruthy()
    expect(screen.queryByRole('alert')).toBeNull()
  })

  it('drops a next page that arrives after a new search', async () => {
    let releasePage
    const gate = new Promise((resolve) => (releasePage = resolve))
    let pageAnswered = false
    server.use(
      http.get(`${API_BASE_URL}${API_PATHS.search.search}`, async ({ request }) => {
        if (!new URL(request.url).searchParams.has('cursor')) return undefined
        await gate
        pageAnswered = true
        return undefined
      }),
    )
    renderSearch()
    await screen.findByText(FIRST_PAGE)
    fireEvent.click(screen.getByRole('button', { name: 'Load more providers' }))
    searchIn('AU-SYD')
    await screen.findByText('4 accommodation providers found')
    releasePage()
    await waitFor(() => expect(pageAnswered).toBe(true))
    await new Promise((resolve) => setTimeout(resolve, 50)) // let the late answer reach the hook
    expect(screen.getAllByRole('article')).toHaveLength(4)
  })

  it('shows the empty state and an error with retry', async () => {
    renderSearch()
    await screen.findByText(FIRST_PAGE)
    searchIn('AU-BNE')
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

  // #204: without the list, the City field showed the code VN-HCM.
  describe.each([
    ['search page', () => renderSearch()],
    ['home page', () => renderHomeSearch()],
  ])('the City field on the %s', (_, open) => {
    const shownCity = () => screen.getByLabelText('City').selectedOptions[0].textContent

    it('says that the list is loading, then shows the city', async () => {
      let sendCities
      server.use(
        http.get(`${API_BASE_URL}${API_PATHS.search.cities}`, async () => {
          await new Promise((resolve) => { sendCities = resolve })
          return undefined
        }),
      )
      open()
      expect(shownCity()).toBe('Loading cities…')
      expect(screen.getByLabelText('City').disabled).toBe(true)
      await waitFor(() => expect(sendCities).toBeTruthy())
      sendCities()
      await waitFor(() => expect(shownCity()).toBe('Ho Chi Minh City, Vietnam'))
      expect(screen.queryByText(CITIES_FAILED)).toBeNull()
    })

    it('says that the list failed, and still searches in the chosen city', async () => {
      server.use(
        http.get(`${API_BASE_URL}${API_PATHS.search.cities}`, () =>
          HttpResponse.json({ code: 'UPSTREAM_UNAVAILABLE', message: 'Down.' }, { status: 503 })),
      )
      const router = open()
      expect(await screen.findByText(CITIES_FAILED)).toBeTruthy()
      expect(shownCity()).toBe('City list unavailable')
      fireEvent.change(screen.getByLabelText('Hotel name or keyword'), { target: { value: 'har' } })
      fireEvent.click(screen.getByRole('button', { name: 'Search' }))
      await waitFor(() => expect(router.state.location.search).toContain('keyword=har'))
      expect(router.state.location.search).toContain('cityId=VN-HCM')
    })
  })
})
