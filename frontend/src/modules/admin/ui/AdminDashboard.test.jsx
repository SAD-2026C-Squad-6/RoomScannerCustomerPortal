import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { resetAdminEventMocks } from '../../../mocks/handlers/adminEvents'
import { EVENTS } from '../../../mocks/handlers/events'
import { server } from '../../../mocks/server'
import { API_BASE_URL } from '../../../shared/config/apiPaths'
import { useAuthStore } from '../../../shared/state/authStore'
import { AdminDashboard } from './AdminDashboard'

// Card #134: the admin page through all three layers (UI → hooks → adminEventService) against the MSW mocks of
// GET, POST and PUT /admin/events (Internal contract 5b).

const url = (path) => `${API_BASE_URL}${path}`
const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } })
const row = (name) => screen.getByRole('article', { name })

async function openPage() {
  render(<AdminDashboard />)
  await screen.findByRole('article', { name: 'Sydney Harbour Jazz Festival' })
}

// Opens the form and waits for the cities (GET /cities), which fill the City list.
async function openForm(button) {
  fireEvent.click(button)
  await screen.findByRole('option', { name: 'Viet Tri City' })
}

describe('AdminDashboard (#134)', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetAdminEventMocks()
  })
  afterEach(cleanup)

  it('lists the events with their status', async () => {
    await openPage()
    const names = within(screen.getByRole('list', { name: 'Events' })).getAllByRole('heading').map((h) => h.textContent)
    expect(names[0]).toBe('Sydney Harbour Jazz Festival')
    expect(within(row('Melbourne Design Fair')).getByText('Published')).toBeTruthy()
  })

  it('creates an event, sending the times typed in the city as UTC', async () => {
    let sent
    server.events.on('request:start', async ({ request }) => {
      if (request.method === 'POST' && request.url.endsWith('/admin/events')) sent = await request.clone().json()
    })
    await openPage()
    await openForm(screen.getByRole('button', { name: 'New event' }))
    type('Name', 'Đền Hùng Spring Fair')
    type('City', 'VN-VTR')
    type('Location', 'Hùng Temple, Phú Thọ')
    type('Starts', '2030-04-12T00:00')
    type('Ends', '2030-04-15T00:00')
    fireEvent.click(screen.getByRole('button', { name: 'Create event' }))

    expect(await screen.findByText('"Đền Hùng Spring Fair" is published.')).toBeTruthy()
    expect(sent).toMatchObject({ cityId: 'VN-VTR', startsAt: '2030-04-11T17:00:00Z', endsAt: '2030-04-14T17:00:00Z', description: null })
    expect(await screen.findByRole('article', { name: 'Đền Hùng Spring Fair' })).toBeTruthy()
    server.events.removeAllListeners()
  })

  it('checks the form before sending: required fields, the end after the start, the length limits', async () => {
    await openPage()
    await openForm(screen.getByRole('button', { name: 'New event' }))
    fireEvent.click(screen.getByRole('button', { name: 'Create event' }))
    expect(screen.getAllByText('Required.')).toHaveLength(5)

    type('Name', 'x'.repeat(201))
    type('City', 'AU-SYD')
    type('Location', 'Opera House')
    type('Starts', '2030-01-02T10:00')
    type('Ends', '2030-01-02T10:00')
    fireEvent.click(screen.getByRole('button', { name: 'Create event' }))
    expect(screen.getByText('At most 200 characters.', { selector: '.text-danger' })).toBeTruthy()
    expect(screen.getByText('Must be after the start.')).toBeTruthy()
  })

  it("shows the backend's own validation answer under the field", async () => {
    server.use(http.post(url('/admin/events'), () =>
      HttpResponse.json({ code: 'VALIDATION_FAILED', message: 'Some fields are not valid.', details: [{ field: 'location', issue: 'too_long' }] }, { status: 400 })))
    await openPage()
    await openForm(screen.getByRole('button', { name: 'New event' }))
    type('Name', 'Fair')
    type('City', 'AU-SYD')
    type('Location', 'Park')
    type('Starts', '2030-01-02T10:00')
    type('Ends', '2030-01-03T10:00')
    fireEvent.click(screen.getByRole('button', { name: 'Create event' }))
    expect(await screen.findByText('At most 300 characters.', { selector: '.text-danger' })).toBeTruthy()
  })

  it('edits only what changed, with the version it read', async () => {
    let sent
    server.events.on('request:start', async ({ request }) => {
      if (request.method === 'PUT') sent = await request.clone().json()
    })
    await openPage()
    await openForm(within(row('Melbourne Design Fair')).getByRole('button', { name: 'Edit' }))
    type('Location', 'Melbourne Museum')
    fireEvent.click(screen.getByRole('button', { name: 'Save changes' }))

    expect(await screen.findByText('"Melbourne Design Fair" is saved.')).toBeTruthy()
    expect(sent).toEqual({ version: 1, location: 'Melbourne Museum' })
    expect(within(row('Melbourne Design Fair')).getByText(/Melbourne Museum/)).toBeTruthy()
    server.events.removeAllListeners()
  })

  it('asks before cancelling, then shows the event as cancelled', async () => {
    await openPage()
    fireEvent.click(within(row('Vivid Lights')).getByRole('button', { name: 'Cancel event' }))
    fireEvent.click(within(row('Vivid Lights')).getByRole('button', { name: 'Keep it' }))
    fireEvent.click(within(row('Vivid Lights')).getByRole('button', { name: 'Cancel event' }))
    fireEvent.click(within(row('Vivid Lights')).getByRole('button', { name: 'Yes, cancel event' }))

    expect(await screen.findByText('"Vivid Lights" is cancelled.')).toBeTruthy()
    expect(within(row('Vivid Lights')).getByText('Cancelled')).toBeTruthy()
    expect(within(row('Vivid Lights')).queryByRole('button', { name: 'Edit' })).toBeNull()
  })

  it('after a version conflict, says so and reads the list again', async () => {
    server.use(http.put(url('/admin/events/:id'), () =>
      HttpResponse.json({ code: 'VERSION_CONFLICT', message: 'Changed elsewhere.', details: [] }, { status: 409 })))
    await openPage()
    await openForm(within(row('Melbourne Design Fair')).getByRole('button', { name: 'Edit' }))
    type('Location', 'Somewhere else')
    fireEvent.click(screen.getByRole('button', { name: 'Save changes' }))

    expect(await screen.findByText(/was changed meanwhile/)).toBeTruthy()
    expect(screen.queryByRole('form', { name: 'Edit Melbourne Design Fair' })).toBeNull()
    await waitFor(() => expect(row('Melbourne Design Fair')).toBeTruthy())
  })

  it('a customer is refused by the backend: the page shows the error, not an empty list', async () => {
    server.use(http.get(url('/admin/events'), () =>
      HttpResponse.json({ code: 'FORBIDDEN', message: 'Only an administrator can do this.', details: [] }, { status: 403 })))
    render(<AdminDashboard />)
    expect(await screen.findByText('Only an administrator can do this.')).toBeTruthy()
    expect(screen.queryByText(/No upcoming events/)).toBeNull()
  })

  it('after Load more, an event that comes again is shown once, as it is now', async () => {
    const [first, second, third] = EVENTS
    const moved = { ...first, location: 'A new place', version: first.version + 1 }
    server.use(http.get(url('/admin/events'), ({ request }) =>
      new URL(request.url).searchParams.get('cursor')
        ? HttpResponse.json({ items: [moved, third], nextCursor: null, total: null })
        : HttpResponse.json({ items: [first, second], nextCursor: 'page-2', total: null })))
    render(<AdminDashboard />)
    fireEvent.click(await screen.findByRole('button', { name: 'Load more' }))

    await waitFor(() => expect(screen.getAllByRole('article')).toHaveLength(3))
    expect(within(row(first.name)).getByText(/A new place/)).toBeTruthy()
  })

  it('puts the focus in the Name field, so the form is in view after Edit on a lower row', async () => {
    await openPage()
    await openForm(within(row('Melbourne Design Fair')).getByRole('button', { name: 'Edit' }))
    expect(document.activeElement).toBe(screen.getByLabelText('Name'))
  })

  it('Edit again on the open event brings the form back, with what was typed', async () => {
    await openPage()
    const edit = within(row('Melbourne Design Fair')).getByRole('button', { name: 'Edit' })
    await openForm(edit)
    type('Name', 'Melbourne Design Week')
    edit.focus()
    fireEvent.click(edit)
    expect(document.activeElement).toBe(screen.getByLabelText('Name'))
    expect(screen.getByLabelText('Name').value).toBe('Melbourne Design Week')
  })

  it("says so when the cities can't be loaded, as no event can be created without one", async () => {
    server.use(http.get(url('/cities'), () =>
      HttpResponse.json({ code: 'INTERNAL_ERROR', message: 'Something went wrong.', details: [] }, { status: 500 })))
    await openPage()
    fireEvent.click(screen.getByRole('button', { name: 'New event' }))
    expect(await screen.findByText("The cities can't be loaded. Reload the page.")).toBeTruthy()
  })
})

// The token has expired and the service for a new one is busy (Minh, PR #171).
describe.each([
  [503, 'AUTH_DEPENDENCY_UNAVAILABLE', {}],
  [429, 'AUTH_RATE_LIMITED', { 'Retry-After': '1' }],
])('Load more while the service for a new token is busy (%i)', (status, code, headers) => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] }) // only the clock: answers still come in real time
    useAuthStore.getState().setSession({ accessToken: 'old-token', role: 'ADMIN' })
  })
  afterEach(() => {
    cleanup()
    vi.useRealTimers()
    useAuthStore.getState().clearSession()
  })

  it('asks for a new token again when the admin clicks it again, and only then', async () => {
    const event = (eventId, name) => ({
      eventId, name, cityId: 'AU-SYD', location: 'Park', description: null, status: 'PUBLISHED', version: 1,
      startsAt: '2030-01-02T10:00:00Z', endsAt: '2030-01-03T10:00:00Z',
    })
    let refreshCalls = 0
    let isBusy = true
    server.use(
      http.get(url('/admin/events'), ({ request }) => {
        if (!new URL(request.url).searchParams.get('cursor')) return HttpResponse.json({ items: [event('e1', 'First')], nextCursor: 'c2' })
        if (request.headers.get('Authorization') === 'Bearer new-token') return HttpResponse.json({ items: [event('e2', 'Second')], nextCursor: null })
        return HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })
      }),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        if (isBusy) return HttpResponse.json({ code, message: 'Busy' }, { status, headers })
        return HttpResponse.json({ accessToken: 'new-token', user: { userId: 'a1', role: 'ADMIN' } })
      }),
    )
    render(<AdminDashboard />)
    fireEvent.click(await screen.findByRole('button', { name: 'Load more' }))
    await screen.findByRole('alert')
    expect(refreshCalls).toBe(1)

    vi.setSystemTime(Date.now() + 2_000) // Retry-After is over, and the service works again
    isBusy = false
    fireEvent.click(await screen.findByRole('button', { name: 'Load more' }))
    expect(await screen.findByRole('article', { name: 'Second' })).toBeTruthy()
    expect(refreshCalls).toBe(2)
  })

  it('opening the page does not ask again by itself', async () => {
    let refreshCalls = 0
    server.use(
      http.get(url('/admin/events'), () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.json({ code, message: 'Busy' }, { status, headers })
      }),
    )
    render(<AdminDashboard />)
    await screen.findByRole('button', { name: 'Try again' })
    cleanup()
    vi.setSystemTime(Date.now() + 2_000)
    render(<AdminDashboard />)
    await screen.findByRole('button', { name: 'Try again' })
    expect(refreshCalls).toBe(1)
  })
})
