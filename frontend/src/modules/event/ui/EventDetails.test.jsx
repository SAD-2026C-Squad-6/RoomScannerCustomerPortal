import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider, useParams } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { EVENTS, resetEventMocks, setMockPremium } from '../../../mocks/handlers/events'
import { server } from '../../../mocks/server'
import { ROUTES, toEvent } from '../../../shared/config/routes'
import { eventStayDates, formatEventDates } from '../../../shared/format/formatDate'
import { EventDetails } from './EventDetails'
import { EventList } from './EventList'

const JAZZ = { ...EVENTS[0], isFavorite: false }

const Details = () => <EventDetails eventId={useParams().eventId} />

function renderApp(entry) {
  const router = createMemoryRouter(
    [
      { path: ROUTES.events, element: <EventList /> },
      { path: ROUTES.event, element: <Details /> },
    ],
    { initialEntries: [entry] },
  )
  render(<RouterProvider router={router} />)
  return router
}
// Opens the details the way a card does.
const openDetails = (event = JAZZ) =>
  renderApp({ pathname: toEvent(event.eventId), state: { event, listQuery: '?cityId=AU-SYD' } })
const favorite = () => screen.getByRole('button', { name: `Favourite: ${JAZZ.name}` })

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetEventMocks()
})
afterEach(cleanup)

describe('event details', () => {
  it('open from the list, and the way back keeps the filters', async () => {
    const router = renderApp('/events?cityId=AU-SYD')
    fireEvent.click(await screen.findByRole('link', { name: JAZZ.name }))

    expect((await screen.findByRole('heading', { level: 1 })).textContent).toBe(JAZZ.name)
    expect(router.state.location.pathname).toBe(toEvent(JAZZ.eventId))
    expect(screen.getByText(formatEventDates(JAZZ.startsAt, JAZZ.endsAt, JAZZ.timeZone))).toBeTruthy()
    expect(screen.getByText(JAZZ.location)).toBeTruthy()
    expect(screen.getByText(JAZZ.description)).toBeTruthy()
    const search = await screen.findByRole('link', { name: 'Search stays in Sydney' })
    const { checkIn, checkOut } = eventStayDates(JAZZ)
    expect(search.getAttribute('href')).toBe(`/search?cityId=AU-SYD&checkIn=${checkIn}&checkOut=${checkOut}`)

    fireEvent.click(screen.getByRole('link', { name: '← Back to Regional events' }))
    expect(await screen.findByRole('heading', { name: 'Regional events' })).toBeTruthy()
    expect(router.state.location.search).toBe('?cityId=AU-SYD')
  })

  it('go to the list when the link was opened without an event', async () => {
    const router = renderApp(toEvent(JAZZ.eventId))
    expect(await screen.findByRole('heading', { name: 'Regional events' })).toBeTruthy()
    expect(router.state.location.pathname).toBe('/events')
  })

  it('keep a new favourite with the link, for a reload', async () => {
    const router = openDetails()
    fireEvent.click(favorite())
    expect(await screen.findByRole('button', { name: `Favourited: ${JAZZ.name}` })).toBeTruthy()
    expect(router.state.location.state).toEqual({ event: { ...JAZZ, isFavorite: true }, listQuery: '?cityId=AU-SYD' })
  })

  it('do not bring the customer back when they left before the favourite was saved', async () => {
    let answer
    const mayAnswer = new Promise((resolve) => {
      answer = resolve
    })
    server.use(
      http.post('*/api/events/:eventId/favorite', async () => {
        await mayAnswer
        return HttpResponse.json({}, { status: 201 })
      }),
    )
    const router = openDetails()
    fireEvent.click(favorite())
    fireEvent.click(screen.getByRole('link', { name: '← Back to Regional events' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/events'))
    await act(async () => {
      answer()
      await new Promise((resolve) => setTimeout(resolve, 100)) // time for the answer to reach the hook
    })
    expect(router.state.location.pathname).toBe('/events')
  })

  it('say so when the event is gone', async () => {
    server.use(
      http.post('*/api/events/:eventId/favorite', () =>
        HttpResponse.json({ code: 'EVENT_NOT_FOUND', message: 'Gone', details: [] }, { status: 404 }),
      ),
    )
    openDetails()
    fireEvent.click(favorite())
    expect(await screen.findByText('This event is no longer available.')).toBeTruthy()
    expect(screen.queryByRole('button')).toBeNull()
    expect(screen.queryByRole('link', { name: /Search stays/ })).toBeNull()
  })

  it('ask to upgrade when Premium has ended', async () => {
    setMockPremium(false)
    openDetails()
    fireEvent.click(favorite())
    expect(await screen.findByText('Upgrade to Premium to view events')).toBeTruthy()
    expect(screen.queryByText(JAZZ.name)).toBeNull()
  })

  it('label a cancelled event and offer no stays for it', () => {
    openDetails({ ...JAZZ, status: 'CANCELLED', isFavorite: true })
    expect(screen.getByText('Cancelled')).toBeTruthy()
    expect(screen.queryByRole('link', { name: /Search stays/ })).toBeNull()
  })
})
