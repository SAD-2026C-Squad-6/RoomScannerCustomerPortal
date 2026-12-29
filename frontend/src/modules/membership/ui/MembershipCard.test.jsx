import { cleanup, render, screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { server } from '../../../mocks/server'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { useAuthStore } from '../../../shared/state/authStore'
import { MembershipCard } from './MembershipCard'

// The membership box on the profile page: for a Standard member, "Upgrade to Premium" is the gold button.

const answer = (membership) => server.use(http.get(`${API_BASE_URL}${API_PATHS.subscriptions.mine}`, () => HttpResponse.json(membership)))
const show = () => render(<MemoryRouter><MembershipCard /></MemoryRouter>)

describe('MembershipCard', () => {
  beforeEach(() => useAuthStore.getState().setSession({ accessToken: 'mock-access-token', role: 'CUSTOMER' }))
  afterEach(() => {
    cleanup()
    useAuthStore.getState().clearSession() // also empties the membership store
  })

  it('offers Premium to a Standard member as the gold button, with what it adds', async () => {
    answer({ membershipTier: 'STANDARD', activeFrom: null, activeTo: null, pricePaid: null, paymentRef: null })
    show()
    const upgrade = await screen.findByRole('link', { name: 'Upgrade to Premium' })
    expect(upgrade.getAttribute('href')).toBe('/premium')
    expect(upgrade.className).toContain('bg-gold')
    expect(screen.getByText(/Premium adds regional events/)).toBeTruthy()
  })

  it('shows a Premium member the end of the period, and no upgrade', async () => {
    answer({ membershipTier: 'PREMIUM', activeFrom: '2026-12-01', activeTo: '2027-12-01', pricePaid: null, paymentRef: 'pi_1' })
    show()
    expect(await screen.findByText(/Valid until/)).toBeTruthy()
    expect(screen.queryByRole('link', { name: 'Upgrade to Premium' })).toBeNull()
  })
})
