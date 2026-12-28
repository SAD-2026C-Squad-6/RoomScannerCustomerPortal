import { act, cleanup, renderHook } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { server } from '../../../mocks/server'
import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useReloadMembership } from './useReloadMembership'

const signIn = (accessToken) => act(() => useAuthStore.getState().setSession({ accessToken, role: 'CUSTOMER' }))
const isPremium = () => useMembershipStore.getState().isPremium

// Each request waits until the test answers it: answers[0]('PREMIUM'), or answers[0](null) to let it fail.
let answers
beforeEach(() => {
  answers = []
  server.use(
    http.get('*/api/subscriptions/me', async () => {
      const membershipTier = await new Promise((resolve) => answers.push(resolve))
      return membershipTier ? HttpResponse.json({ membershipTier, activeTo: null }) : HttpResponse.error()
    }),
  )
  signIn('mock-access-token')
})
afterEach(() => {
  cleanup()
  act(() => useAuthStore.getState().clearSession())
})

async function ask(reload, signal) {
  const count = answers.length
  const result = reload(signal)
  await vi.waitFor(() => expect(answers).toHaveLength(count + 1))
  return { result }
}

describe('useReloadMembership', () => {
  it('saves the membership and says that the check worked', async () => {
    const { result: hook } = renderHook(() => useReloadMembership())
    const { result } = await ask(hook.current)
    answers[0]('PREMIUM')
    expect(await result).toBe(true)
    expect(isPremium()).toBe(true)
  })

  it('never lets an older answer replace a newer one', async () => {
    const { result: hook } = renderHook(() => useReloadMembership())
    const older = await ask(hook.current)
    const newer = await ask(hook.current)
    answers[1]('STANDARD')
    await newer.result
    answers[0]('PREMIUM')
    await older.result
    expect(isPremium()).toBe(false)
  })

  it('says when the check failed, and keeps what the header showed', async () => {
    const { result: hook } = renderHook(() => useReloadMembership())
    act(() => useMembershipStore.getState().setMembership({ isPremium: true }))
    const { result } = await ask(hook.current)
    answers[0](null)
    expect(await result).toBe(false)
    expect(isPremium()).toBe(true)
  })

  it('does not save the answer of a check that was stopped, but does save a newer one', async () => {
    const { result: hook } = renderHook(() => useReloadMembership())
    const check = new AbortController()
    const stopped = await ask(hook.current, check.signal)
    const newer = await ask(hook.current, new AbortController().signal)
    check.abort()
    answers[0]('PREMIUM')
    await stopped.result
    expect(isPremium()).toBe(false)
    answers[1]('PREMIUM')
    await newer.result
    expect(isPremium()).toBe(true)
  })

  it('drops an answer for the customer who was signed in before', async () => {
    const { result: hook } = renderHook(() => useReloadMembership())
    const { result } = await ask(hook.current)
    signIn('another-customer')
    answers[0]('PREMIUM')
    await result
    expect(isPremium()).toBe(false)
  })
})
