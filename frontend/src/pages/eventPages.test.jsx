import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, Outlet, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { EVENTS, resetEventMocks, setMockPremium } from '../mocks/handlers/events'
import { server } from '../mocks/server'
import { MembershipBadge } from '../modules/membership'
import { ROUTES } from '../shared/config/routes'
import { useAuthStore } from '../shared/state/authStore'
import { EventDetailPage } from './EventDetailPage'
import { EventsPage } from './EventsPage'
import { NotificationsPage } from './NotificationsPage'

// Events + Membership: after 403 PREMIUM_REQUIRED the header must not say Premium any more.

const UPGRADE = 'Upgrade to Premium to view events'
let membership // the answer of GET /subscriptions/me

function endPremium() {
  setMockPremium(false)
  membership = { membershipTier: 'STANDARD', activeFrom: null, activeTo: null, lastPurchase: null }
}

// The pages under the header's membership label, opened by a Premium customer.
async function openEvents(link = '/events') {
  const layout = <><MembershipBadge /><Outlet /></>
  const children = [
    { path: ROUTES.events, element: <EventsPage /> },
    { path: ROUTES.event, element: <EventDetailPage /> },
    { path: ROUTES.notifications, element: <NotificationsPage /> },
  ]
  render(<RouterProvider router={createMemoryRouter([{ element: layout, children }], { initialEntries: [link] })} />)
  await screen.findByRole('link', { name: 'Membership: Premium' })
}
const pressFavorite = async () => fireEvent.click(await screen.findByRole('button', { name: `Favourite: ${EVENTS[0].name}` }))

beforeEach(() => {
  window.history.replaceState({}, '', 'http://localhost:3000/')
  resetEventMocks()
  membership = { membershipTier: 'PREMIUM', activeFrom: '2026-01-01', activeTo: '2027-01-01', lastPurchase: null }
  server.use(http.get('*/api/subscriptions/me', () => HttpResponse.json(membership)))
  useAuthStore.getState().setSession({ accessToken: 'mock-access-token', role: 'CUSTOMER' })
})
afterEach(() => {
  cleanup()
  useAuthStore.getState().clearSession()
})

describe('when Premium ends while the page is open', () => {
  it('the list asks to upgrade and the header changes to Standard', async () => {
    await openEvents()
    await screen.findByText(EVENTS[0].name)
    endPremium()
    await pressFavorite()
    expect(await screen.findByText(UPGRADE)).toBeTruthy()
    expect(await screen.findByRole('link', { name: 'Membership: Standard' })).toBeTruthy()
  })

  it('the details page does the same', async () => {
    await openEvents()
    fireEvent.click(await screen.findByRole('link', { name: EVENTS[0].name }))
    await screen.findByRole('heading', { level: 1, name: EVENTS[0].name })
    endPremium()
    await pressFavorite()
    expect(await screen.findByText(UPGRADE)).toBeTruthy()
    expect(await screen.findByRole('link', { name: 'Membership: Standard' })).toBeTruthy()
  })

  it('the inbox checks the membership each time it loads its list', async () => {
    await openEvents('/notifications')
    await screen.findByRole('heading', { name: 'Notifications' })
    endPremium()
    fireEvent.click(screen.getByRole('button', { name: 'Unread' }))
    expect(await screen.findByRole('link', { name: 'Membership: Standard' })).toBeTruthy()
  })

  it('still asks to upgrade when the membership cannot be read', async () => {
    await openEvents()
    await screen.findByText(EVENTS[0].name)
    setMockPremium(false)
    let asked = 0
    server.use(
      http.get('*/api/subscriptions/me', () => {
        asked += 1
        return HttpResponse.error()
      }),
    )
    await pressFavorite()
    expect(await screen.findByText(UPGRADE)).toBeTruthy()
    await waitFor(() => expect(asked).toBe(1))
    expect(screen.getByRole('link', { name: 'Membership: Premium' })).toBeTruthy()
  })
})
