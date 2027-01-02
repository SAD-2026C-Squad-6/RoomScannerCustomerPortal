import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { EVENTS, resetEventMocks, setMockPremium } from '../../../mocks/handlers/events'
import { server } from '../../../mocks/server'
import { formatEventDates } from '../../../shared/format/formatDate'
import { EventList } from './EventList'

// Goes through every layer: EventList (UI) → hooks → eventService → httpClient → the event mocks.

const [JAZZ, , HUNG_KINGS] = EVENTS // the mocks start with Hung Kings as the only favourite
const page = (items) => HttpResponse.json({ items, nextCursor: null, total: null })

function renderEvents(link = '/events') {
  const router = createMemoryRouter([{ path: '/events', element: <EventList /> }], { initialEntries: [link] })
  render(<RouterProvider router={router} />)
  return router
}
const cardOf = async (name) => (await screen.findByRole('heading', { name })).closest('article')
const button = (name) => screen.findByRole('button', { name })
const cardNames = () => screen.queryAllByRole('article').map((card) => within(card).getByRole('heading').textContent)

// Records the query of every GET /events, still answering with the normal mock.
function recordQueries() {
  const sent = []
  server.use(
    http.get('*/api/events', ({ request }) => {
      sent.push(Object.fromEntries(new URL(request.url).searchParams))
      return undefined
    }),
  )
  return sent
}

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetEventMocks()
})
afterEach(cleanup)

describe('event cards', () => {
  it('show the dates in the city, and the city name', async () => {
    renderEvents()
    const card = await cardOf(JAZZ.name)
    expect(within(card).getByText(formatEventDates(JAZZ.startsAt, JAZZ.endsAt, 'Australia/Sydney'))).toBeTruthy()
    expect(await within(card).findByText('Sydney')).toBeTruthy()
  })
})

describe('filters', () => {
  it('are sent to the backend and written in the link', async () => {
    const sent = recordQueries()
    const router = renderEvents()
    await screen.findByRole('option', { name: 'Sydney' })
    fireEvent.change(screen.getByLabelText('City'), { target: { value: 'AU-SYD' } })
    await waitFor(() => expect(cardNames()).toEqual([JAZZ.name, 'Vivid Lights']))
    fireEvent.change(screen.getByLabelText('From'), { target: { value: '2099-05-01' } })
    expect(await screen.findByText('No upcoming events match your filters.')).toBeTruthy()
    expect(sent.at(-1)).toEqual({ cityId: 'AU-SYD', from: new Date(2099, 4, 1).toISOString() })
    expect(router.state.location.search).toBe('?cityId=AU-SYD&from=2099-05-01')
  })

  it('come back from the link', async () => {
    renderEvents('/events?cityId=AU-MEL')
    expect(await cardOf('Melbourne Design Fair')).toBeTruthy()
    expect(cardNames()).toHaveLength(1)
    await waitFor(() => expect(screen.getByLabelText('City').selectedOptions[0].textContent).toBe('Melbourne'))
  })

  it('ignore a date in the link that is in the past or not a date', async () => {
    const sent = recordQueries()
    renderEvents('/events?from=2020-01-01')
    await cardOf(JAZZ.name)
    cleanup()
    renderEvents('/events?from=soon')
    await cardOf(JAZZ.name)
    expect(sent).toEqual([{}, {}])
  })
})

describe('the date field', () => {
  it('keeps a year that is still being typed, without asking the backend for it', async () => {
    const sent = recordQueries()
    renderEvents()
    await cardOf(JAZZ.name)
    fireEvent.change(screen.getByLabelText('From'), { target: { value: '0002-05-01' } })
    await waitFor(() => expect(screen.getByLabelText('From').value).toBe('0002-05-01'))
    expect(sent).toEqual([{}])
  })
})

describe('favourites', () => {
  it('can be added, and removed under Favourites, where the card then leaves', async () => {
    const router = renderEvents()
    fireEvent.click(await button(`Favourite: ${JAZZ.name}`))
    expect(await button(`Favourited: ${JAZZ.name}`)).toBeTruthy()

    fireEvent.click(screen.getByRole('button', { name: 'Favourites' }))
    await waitFor(() => expect(cardNames()).toEqual([JAZZ.name, HUNG_KINGS.name]))
    expect(router.state.location.search).toBe('?view=favorites')
    expect(screen.queryByLabelText('City')).toBeNull()

    fireEvent.click(await button(`Favourited: ${JAZZ.name}`))
    await waitFor(() => expect(cardNames()).toEqual([HUNG_KINGS.name]))
    fireEvent.click(await button(`Favourited: ${HUNG_KINGS.name}`))
    expect(await screen.findByText('You have no Favourite events yet.')).toBeTruthy()
  })

  it('show a cancelled event, which can still be removed', async () => {
    server.use(http.get('*/api/events/favorites', () => page([{ ...HUNG_KINGS, status: 'CANCELLED', isFavorite: true }])))
    renderEvents('/events?view=favorites')
    expect(within(await cardOf(HUNG_KINGS.name)).getByText('Cancelled')).toBeTruthy()
    fireEvent.click(await button(`Favourited: ${HUNG_KINGS.name}`))
    await waitFor(() => expect(cardNames()).toEqual([]))
  })

  it('reload the list when the event is gone', async () => {
    let isCancelled = false
    server.use(
      http.get('*/api/events', () => (isCancelled ? page([HUNG_KINGS]) : page([JAZZ, HUNG_KINGS]))),
      http.post('*/api/events/:eventId/favorite', () => {
        isCancelled = true
        return HttpResponse.json({ code: 'EVENT_NOT_FOUND', message: 'Gone', details: [] }, { status: 404 })
      }),
    )
    renderEvents()
    fireEvent.click(await button(`Favourite: ${JAZZ.name}`))
    expect(await screen.findByText('This event is no longer available.')).toBeTruthy()
    await waitFor(() => expect(cardNames()).toEqual([HUNG_KINGS.name]))
  })
})

describe('when something goes wrong', () => {
  it('shows the error, and Try again loads the events', async () => {
    server.use(http.get('*/api/events', () => HttpResponse.error(), { once: true }))
    renderEvents()
    fireEvent.click(await button('Try again'))
    expect(await cardOf(JAZZ.name)).toBeTruthy()
  })

  it('asks a Standard customer to upgrade', async () => {
    setMockPremium(false)
    renderEvents()
    const link = await screen.findByRole('link', { name: 'Upgrade to Premium' })
    expect(link.getAttribute('href')).toBe('/premium')
    expect(screen.queryByLabelText('City')).toBeNull()
    expect(screen.getByText('Regional events are available with Premium.')).toBeTruthy()
    expect(screen.queryByText(/included with your Premium membership/)).toBeNull()
  })

  it('mentions the membership only after the list has loaded, not while loading or after a network error', async () => {
    const neutral = 'Regional events are available with Premium.'
    const member = 'Upcoming regional events included with your Premium membership.'
    server.use(http.get('*/api/events', () => HttpResponse.error(), { once: true }))
    renderEvents()
    expect(screen.getByText('Loading events…')).toBeTruthy()
    expect(screen.getByText(neutral)).toBeTruthy()

    const retry = await button('Try again')
    expect(screen.getByText(neutral)).toBeTruthy()
    expect(screen.queryByText(member)).toBeNull()

    fireEvent.click(retry)
    await cardOf(JAZZ.name)
    expect(screen.getByText(member)).toBeTruthy()
    expect(screen.queryByText(neutral)).toBeNull()
  })

  it('asks to upgrade when Premium ends while the page is open', async () => {
    renderEvents()
    const favorite = await button(`Favourite: ${JAZZ.name}`)
    setMockPremium(false)
    fireEvent.click(favorite)
    expect(await screen.findByText('Upgrade to Premium to view events')).toBeTruthy()
    expect(cardNames()).toEqual([])
  })
})

describe('a page can change how the events look (headless business component)', () => {
  // The page's own template: one line per event, with the same Favorite action as the cards.
  function EventLine({ item, actions }) {
    return (
      <p>
        {item.name}{' '}
        <button type="button" onClick={() => actions.onChange(item.eventId, true)}>{`Save ${item.name}`}</button>
      </p>
    )
  }

  it('uses the template and layout the page gives, with the same data and actions', async () => {
    const router = createMemoryRouter([{ path: '/events', element: <EventList RowTemplate={EventLine} layout="list" /> }], { initialEntries: ['/events'] })
    render(<RouterProvider router={router} />)

    expect(await screen.findByRole('button', { name: `Save ${JAZZ.name}` })).toBeTruthy()
    expect(screen.queryAllByRole('article')).toHaveLength(0) // no EventCard
    expect(screen.getByRole('list', { name: 'Events' }).className).toContain('flex-col')
  })
})
