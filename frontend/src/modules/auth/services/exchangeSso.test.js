import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { inSessionQueue, StaleSessionError } from '../../../shared/http/session'
import { useAuthStore } from '../../../shared/state/authStore'
import { authService } from './authService'
import { exchangeSso } from './exchangeSso'

const getAuth = useAuthStore.getState
const session = { accessToken: 'signed-in', role: 'CUSTOMER' }

beforeEach(() => {
  getAuth().clearSession()
  getAuth().setRestoring('done')
})
afterEach(() => {
  vi.restoreAllMocks()
  getAuth().clearSession()
})

it.each(['LOGIN', 'REGISTER'])('shares one %s call and commits the new session just once', async (purpose) => {
  const form = purpose === 'REGISTER' ? { phone: '123456789' } : undefined
  const request = vi.spyOn(authService, form ? 'ssoRegister' : 'ssoSession').mockResolvedValue(session)
  const { generation } = getAuth()
  const first = exchangeSso('one', form)
  expect(exchangeSso('one', form)).toBe(first)
  await first
  expect(request).toHaveBeenCalledTimes(1)
  expect(getAuth()).toMatchObject({ ...session, generation: generation + 1 })
})

it('does not give an in-flight result to another ticket or purpose', async () => {
  vi.spyOn(authService, 'ssoSession').mockResolvedValue(session)
  const first = exchangeSso('one')
  await expect(exchangeSso('two')).rejects.toBeInstanceOf(StaleSessionError)
  await expect(exchangeSso('one', {})).rejects.toBeInstanceOf(StaleSessionError)
  await first
})

it('does not spend a queued ticket after the signed-out session changes', async () => {
  const request = vi.spyOn(authService, 'ssoSession')
  const change = inSessionQueue(() => getAuth().setSession(session))
  await expect(exchangeSso('one')).rejects.toBeInstanceOf(StaleSessionError)
  await change
  expect(request).not.toHaveBeenCalled()
  expect(getAuth().accessToken).toBe('signed-in')
})

it('drops a late response after a different session won', async () => {
  vi.spyOn(authService, 'ssoSession').mockImplementation(async () => {
    getAuth().setSession({ ...session, accessToken: 'other' })
    return session
  })
  await expect(exchangeSso('one')).rejects.toBeInstanceOf(StaleSessionError)
  expect(getAuth().accessToken).toBe('other')
})
