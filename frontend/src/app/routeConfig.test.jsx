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

describe('events pages', () => {
  it.each(['/events', '/events/e-1'])('%s asks a guest to sign in first', async (url) => {
    render(<RouterProvider router={router} />)
    await act(() => router.navigate(url))
    await waitFor(() => expect(router.state.location.pathname).toBe('/login'))
    expect(router.state.location.state).toEqual({ from: url })
  })
})
