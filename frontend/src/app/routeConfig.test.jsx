import { act, cleanup, render, waitFor } from '@testing-library/react'
import { RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { useAuthStore } from '../shared/state/authStore'
import { router } from './routeConfig'

// The real routes of the app: which pages ask a guest to sign in.

beforeEach(() => {
  useAuthStore.getState().clearSession()
  useAuthStore.getState().setRestoring('done')
})
afterEach(cleanup)

describe('events and review pages', () => {
  it.each(['/events', '/events/e-1', '/reviews/new?bookingRef=b-1', '/reviews/r-1/edit'])('%s asks a guest to sign in first', async (url) => {
    render(<RouterProvider router={router} />)
    await act(() => router.navigate(url))
    await waitFor(() => expect(router.state.location.pathname).toBe('/login'))
    expect(router.state.location.state).toEqual({ from: url })
  })
})

describe('the admin page (#134)', () => {
  it('an admin who opens the home page goes to the admin page', async () => {
    useAuthStore.setState({ accessToken: 'token', role: 'ADMIN' })
    render(<RouterProvider router={router} />)
    await act(() => router.navigate('/'))
    await waitFor(() => expect(router.state.location.pathname).toBe('/admin'))
  })

  it('a customer cannot open it', async () => {
    useAuthStore.setState({ accessToken: 'token', role: 'CUSTOMER' })
    render(<RouterProvider router={router} />)
    await act(() => router.navigate('/admin'))
    await waitFor(() => expect(router.state.location.pathname).toBe('/'))
  })
})
