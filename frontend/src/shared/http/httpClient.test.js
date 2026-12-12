import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { server } from '../../mocks/server'
import { API_BASE_URL } from '../config/apiPaths'
import { useAuthStore } from '../state/authStore'
import { ApiError, parseRetryAfter } from './ApiError'
import { httpClient } from './httpClient'

const ORIGIN = 'http://localhost:3000'
const url = (path) => `${ORIGIN}${API_BASE_URL}${path}`

describe('httpClient', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', ORIGIN)
    useAuthStore.getState().setSession({ accessToken: 'old', refreshToken: 'rt-1', role: 'CUSTOMER' })
  })

  it('sends the access token as a Bearer header', async () => {
    server.use(
      http.get(url('/echo'), ({ request }) => HttpResponse.json({ auth: request.headers.get('Authorization') })),
    )
    await expect(httpClient.get('/echo')).resolves.toEqual({ auth: 'Bearer old' })
  })

  it('refreshes once on 401 and retries with the new token', async () => {
    server.use(
      http.get(url('/private'), ({ request }) =>
        request.headers.get('Authorization') === 'Bearer new'
          ? HttpResponse.json({ ok: true })
          : HttpResponse.json({ code: 'TOKEN_EXPIRED', message: 'expired' }, { status: 401 }),
      ),
      http.post(url('/auth/refresh'), () =>
        HttpResponse.json({ accessToken: 'new', refreshToken: 'rt-2', expiresIn: 900 }),
      ),
    )

    await expect(httpClient.get('/private')).resolves.toEqual({ ok: true })
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'new', refreshToken: 'rt-2', role: 'CUSTOMER' })
  })

  it('clears the session when the refresh is rejected', async () => {
    server.use(
      http.get(url('/private'), () => HttpResponse.json({ code: 'TOKEN_EXPIRED', message: 'expired' }, { status: 401 })),
      http.post(url('/auth/refresh'), () =>
        HttpResponse.json({ code: 'REFRESH_TOKEN_INVALID', message: 'invalid' }, { status: 401 }),
      ),
    )

    await expect(httpClient.get('/private')).rejects.toMatchObject({ status: 401 })
    expect(useAuthStore.getState().accessToken).toBeNull()
  })

  it('turns an error body into one ApiError shape', async () => {
    server.use(
      http.post(url('/orders'), () =>
        HttpResponse.json(
          { code: 'INSUFFICIENT_AVAILABILITY', message: 'Requested quantity is unavailable.', details: [] },
          { status: 409 },
        ),
      ),
    )

    const error = await httpClient.post('/orders', {}).catch((e) => e)
    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 409, code: 'INSUFFICIENT_AVAILABILITY' })
  })

  // Review of PR #47 (Kiếm Minh): the cases below reproduce the reported problems.

  it('drops an old refresh that finishes after another account signed in', async () => {
    let releaseRefresh
    const refreshGate = new Promise((resolve) => (releaseRefresh = resolve))
    const seen = []
    server.use(
      http.get(url('/private'), ({ request }) => {
        seen.push(request.headers.get('Authorization'))
        return HttpResponse.json({ code: 'TOKEN_EXPIRED', message: 'expired' }, { status: 401 })
      }),
      http.post(url('/auth/refresh'), async () => {
        await refreshGate
        return HttpResponse.json({ accessToken: 'A-new', refreshToken: 'rt-A2', expiresIn: 900 })
      }),
    )

    const request = httpClient.get('/private').catch((e) => e)
    await new Promise((resolve) => setTimeout(resolve, 20)) // the first account's refresh is now waiting
    useAuthStore.getState().clearSession() // that account signs out
    useAuthStore.getState().setSession({ accessToken: 'B-current', refreshToken: 'rt-B', role: 'CUSTOMER' }) // B signs in
    releaseRefresh()

    const error = await request
    expect(error).toMatchObject({ status: 401 })
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'B-current', refreshToken: 'rt-B' })
    expect(seen).toEqual(['Bearer old']) // never replayed under B
  })

  it('keeps the session and reports the refresh error when the refresh service is down', async () => {
    server.use(
      http.get(url('/private'), () => HttpResponse.json({ code: 'TOKEN_EXPIRED', message: 'expired' }, { status: 401 })),
      http.post(url('/auth/refresh'), () =>
        HttpResponse.json({ code: 'AUTH_DEPENDENCY_UNAVAILABLE', message: 'try later' }, { status: 503 }),
      ),
    )

    await expect(httpClient.get('/private')).rejects.toMatchObject({ status: 503, code: 'AUTH_DEPENDENCY_UNAVAILABLE' })
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'old', refreshToken: 'rt-1' })
  })

  it('does not refresh for a 401 from an /auth/ call (e.g. a used Google sign-in ticket)', async () => {
    let refreshCalls = 0
    server.use(
      http.post(url('/auth/sso/session'), () =>
        HttpResponse.json({ code: 'SSO_TICKET_INVALID', message: 'expired' }, { status: 401 }),
      ),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.json({ accessToken: 'new', refreshToken: 'rt-2' })
      }),
    )

    await expect(httpClient.post('/auth/sso/session', { ticket: 't' })).rejects.toMatchObject({ code: 'SSO_TICKET_INVALID' })
    expect(refreshCalls).toBe(0)
  })

  it('shares one refresh between requests that fail at the same time', async () => {
    let refreshCalls = 0
    server.use(
      http.get(url('/private/:n'), ({ request }) =>
        request.headers.get('Authorization') === 'Bearer new'
          ? HttpResponse.json({ ok: true })
          : HttpResponse.json({ code: 'TOKEN_EXPIRED', message: 'expired' }, { status: 401 }),
      ),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.json({ accessToken: 'new', refreshToken: 'rt-2', expiresIn: 900 })
      }),
    )

    await expect(Promise.all([httpClient.get('/private/1'), httpClient.get('/private/2')])).resolves.toHaveLength(2)
    expect(refreshCalls).toBe(1)
  })

  it('passes Retry-After on to the error as seconds', async () => {
    server.use(
      http.post(url('/auth/login'), () =>
        HttpResponse.json({ code: 'ACCOUNT_LOCKED', message: 'locked' }, { status: 423, headers: { 'Retry-After': '300' } }),
      ),
    )
    await expect(httpClient.post('/auth/login', {})).rejects.toMatchObject({ status: 423, retryAfterSeconds: 300 })
  })
})

describe('parseRetryAfter', () => {
  it('reads seconds or an HTTP date, and gives null when missing or malformed', () => {
    const now = Date.parse('2026-12-12T09:00:00Z')
    expect(parseRetryAfter('60', now)).toBe(60)
    expect(parseRetryAfter('Sat, 12 Dec 2026 09:05:00 GMT', now)).toBe(300)
    expect(parseRetryAfter(undefined, now)).toBeNull()
    expect(parseRetryAfter('', now)).toBeNull()
    expect(parseRetryAfter('soon', now)).toBeNull()
  })
})
