import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { server } from '../../mocks/server'
import { API_BASE_URL } from '../config/apiPaths'
import { connectNotificationSocket } from '../socket/socketClient'
import { useAuthStore } from '../state/authStore'
import { ApiError, parseRetryAfter } from './ApiError'
import { httpClient } from './httpClient'
import { byHand, restoreSession } from './session'

const ORIGIN = 'http://localhost:3000'
const url = (path) => `${ORIGIN}${API_BASE_URL}${path}`

describe('httpClient', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', ORIGIN)
    useAuthStore.getState().setSession({ accessToken: 'old', role: 'CUSTOMER' })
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
          : HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 }),
      ),
      http.post(url('/auth/refresh'), () =>
        HttpResponse.json({ accessToken: 'new', expiresIn: 900 }),
      ),
    )

    await expect(httpClient.get('/private')).resolves.toEqual({ ok: true })
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'new', role: 'CUSTOMER' })
  })

  it('clears the session when the refresh is rejected', async () => {
    server.use(
      http.get(url('/private'), () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })),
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
        return HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })
      }),
      http.post(url('/auth/refresh'), async () => {
        await refreshGate
        return HttpResponse.json({ accessToken: 'A-new', expiresIn: 900 })
      }),
    )

    const request = httpClient.get('/private').catch((e) => e)
    await new Promise((resolve) => setTimeout(resolve, 20)) // the first account's refresh is now waiting
    useAuthStore.getState().clearSession() // that account signs out
    useAuthStore.getState().setSession({ accessToken: 'B-current', role: 'CUSTOMER' }) // B signs in
    releaseRefresh()

    const error = await request
    expect(error).toMatchObject({ status: 401 })
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'B-current' })
    expect(seen).toEqual(['Bearer old']) // never replayed under B
  })

  it('keeps the session and reports the refresh error when the refresh service is down', async () => {
    server.use(
      http.get(url('/private'), () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })),
      http.post(url('/auth/refresh'), () =>
        HttpResponse.json({ code: 'AUTH_DEPENDENCY_UNAVAILABLE', message: 'try later' }, { status: 503 }),
      ),
    )

    await expect(httpClient.get('/private')).rejects.toMatchObject({ status: 503, code: 'AUTH_DEPENDENCY_UNAVAILABLE' })
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'old' })
  })

  it('marks the request as not applied when its 401 was followed by a failed refresh', async () => {
    server.use(
      http.put(url('/private'), () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })),
      http.post(url('/auth/refresh'), () =>
        HttpResponse.json({ code: 'AUTH_DEPENDENCY_UNAVAILABLE', message: 'try later' }, { status: 503 }),
      ),
    )

    // A 503 from the refresh, but the write itself was refused before it changed anything.
    await expect(httpClient.put('/private', {})).rejects.toMatchObject({ status: 503, notApplied: true })
  })

  it('does not refresh for a 401 from an /auth/ call (e.g. a used Google sign-in ticket)', async () => {
    let refreshCalls = 0
    server.use(
      http.post(url('/auth/sso/session'), () =>
        HttpResponse.json({ code: 'SSO_TICKET_INVALID', message: 'expired' }, { status: 401 }),
      ),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.json({ accessToken: 'new' })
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
          : HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 }),
      ),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.json({ accessToken: 'new', expiresIn: 900 })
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

describe('cookie session (#40)', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', ORIGIN)
    useAuthStore.getState().clearSession()
  })
  const expired = () => HttpResponse.json({ code: 'ACCESS_TOKEN_EXPIRED', message: 'expired' }, { status: 401 })

  it('ends the session when the refresh gets no clear answer, and never sends that refresh again', async () => {
    useAuthStore.getState().setSession({ accessToken: 'old', role: 'CUSTOMER' })
    let refreshCalls = 0
    server.use(
      http.get(url('/private'), expired),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.error()
      }),
    )
    await expect(httpClient.get('/private')).rejects.toMatchObject({ status: 0 })
    expect(refreshCalls).toBe(1)
    expect(useAuthStore.getState().accessToken).toBeNull()
  })

  it('keeps the session after a refresh refused with 429 AUTH_RATE_LIMITED, and does not send it again by itself', async () => {
    useAuthStore.getState().setSession({ accessToken: 'old', role: 'CUSTOMER' })
    let refreshCalls = 0
    server.use(
      http.get(url('/private'), expired),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.json({ code: 'AUTH_RATE_LIMITED', message: 'Too many attempts.' }, {
          status: 429,
          headers: { 'Retry-After': '30' },
        })
      }),
    )
    await expect(httpClient.get('/private')).rejects.toMatchObject({ status: 429, retryAfterSeconds: 30 })
    expect(refreshCalls).toBe(1)
    expect(useAuthStore.getState().accessToken).toBe('old') // the cookie was not used: still signed in
  })

  describe.each([
    [429, 'AUTH_RATE_LIMITED', { 'Retry-After': '60' }],
    [503, 'AUTH_DEPENDENCY_UNAVAILABLE', {}],
  ])('after the service for a new token was busy (%i)', (status, code, headers) => {
    const signIn = (accessToken) => useAuthStore.getState().setSession({ accessToken, role: 'CUSTOMER' })
    const ask = () => httpClient.get('/private')
    const isBusy = { status, code }
    let refreshCalls
    let button

    beforeEach(async () => {
      vi.useFakeTimers({ toFake: ['Date'] }) // only the clock: answers still come in real time
      button = document.body.appendChild(document.createElement('button'))
      refreshCalls = 0
      server.use(
        http.get(url('/private'), ({ request }) =>
          request.headers.get('Authorization') === 'Bearer new' ? HttpResponse.json({ ok: true }) : expired(),
        ),
        http.post(url('/auth/refresh'), () => {
          refreshCalls += 1
          return HttpResponse.json({ code, message: 'Busy' }, { status, headers })
        }),
      )
      signIn('old')
      await expect(ask()).rejects.toMatchObject(isBusy)
      expect(refreshCalls).toBe(1)
    })
    afterEach(() => {
      button.remove()
      useAuthStore.getState().clearSession()
      vi.useRealTimers()
      vi.unstubAllGlobals()
    })
    const waitOver = () => vi.setSystemTime(Date.now() + 60_000)

    it('gives every later request the same error, without asking again by itself', async () => {
      await expect(ask()).rejects.toMatchObject(isBusy)
      waitOver()
      document.dispatchEvent(new Event('visibilitychange'))
      await expect(ask()).rejects.toMatchObject(isBusy)
      expect(refreshCalls).toBe(1)
      expect(useAuthStore.getState().accessToken).toBe('old')
    })

    // What a button does when the customer clicks it. Gives back the answers of the requests it sent.
    const clickThatSends = async (requests, wrap = (action) => action) => {
      let answers
      button.onclick = wrap(() => {
        answers = Promise.allSettled(requests.map((request) => request()))
      })
      button.click()
      return answers
    }
    const tryAgain = (...requests) => clickThatSends(requests, byHand)
    const save = () => httpClient.post('/private', {})

    it('asks once more for "Try again"', async () => {
      waitOver()
      const [answer] = await tryAgain(ask)
      expect(answer.reason).toMatchObject(isBusy)
      await expect(ask()).rejects.toMatchObject(isBusy)
      expect(refreshCalls).toBe(2)
    })

    it('asks once more when the customer saves something', async () => {
      server.use(http.post(url('/private'), expired))
      waitOver()
      const [answer] = await clickThatSends([save])
      expect(answer.reason).toMatchObject(isBusy)
      expect(refreshCalls).toBe(2)
    })

    it('does not ask again for what a page reads after any other click', async () => {
      waitOver()
      const [answer] = await clickThatSends([ask])
      expect(answer.reason).toMatchObject(isBusy)
      expect(refreshCalls).toBe(1)
    })

    it('asks only once for one click, also when it sends two requests and the second answer comes late', async () => {
      server.use(http.get(url('/slow'), async () => {
        await new Promise((resolve) => setTimeout(resolve, 50))
        return expired()
      }))
      waitOver()
      await tryAgain(ask, () => httpClient.get('/slow'))
      expect(refreshCalls).toBe(2)
    })

    it('still counts as by hand when the request first needs a new CSRF cookie', async () => {
      let writes = 0
      server.use(http.post(url('/private'), () => {
        writes += 1
        return writes === 1 ? HttpResponse.json({ code: 'CSRF_INVALID', message: 'csrf' }, { status: 403 }) : expired()
      }))
      waitOver()
      await clickThatSends([save])
      expect(refreshCalls).toBe(2)
    })

    it.each([
      ['a click that sends nothing', () => button.click()],
      ['the back button of the browser', () => window.dispatchEvent(new PopStateEvent('popstate'))],
    ])('does not ask again in the background after %s', async (_, act) => {
      waitOver()
      act()
      await new Promise((resolve) => setTimeout(resolve, 20))
      await expect(ask()).rejects.toMatchObject(isBusy)
      expect(refreshCalls).toBe(1)
    })

    it('goes on with a new token', async () => {
      useAuthStore.setState({ accessToken: 'new' })
      await expect(ask()).resolves.toEqual({ ok: true })
      useAuthStore.setState({ accessToken: 'new, but expired' })
      await expect(ask()).rejects.toMatchObject(isBusy)
      expect(refreshCalls).toBe(2)
    })

    it('does not hold back the next session', async () => {
      signIn('old')
      await expect(ask()).rejects.toMatchObject(isBusy)
      expect(refreshCalls).toBe(2)
    })

    it('makes the live connection wait for a new token, also after a click that is about something else', async () => {
      const sockets = []
      vi.stubGlobal('WebSocket', class {
        constructor() {
          sockets.push(this)
        }
        send() {}
        close() {}
      })
      const close = connectNotificationSocket({ onReady: vi.fn(), onNotification: vi.fn(), onPause: vi.fn() })
      sockets[0].onopen()
      waitOver()
      const closeToast = document.body.appendChild(document.createElement('button'))
      closeToast.onclick = () => closeToast.remove()
      closeToast.click()
      await new Promise((resolve) => setTimeout(resolve, 20))
      sockets[0].onclose({ code: 4401 })
      await new Promise((resolve) => setTimeout(resolve, 50))
      expect(refreshCalls).toBe(1)
      expect(sockets).toHaveLength(1)

      // "Try again" on the page, and the service works again: the live connection comes back by itself.
      server.use(http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.json({ accessToken: 'new' })
      }))
      const [answer] = await tryAgain(ask)
      expect(answer.value).toEqual({ ok: true })
      expect(refreshCalls).toBe(2)
      expect(sockets).toHaveLength(2)
      close()
    })
  })

  it('after 429, trying again or saving before Retry-After is over does not ask again', async () => {
    useAuthStore.getState().setSession({ accessToken: 'old', role: 'CUSTOMER' })
    let refreshCalls = 0
    server.use(
      http.get(url('/private'), expired),
      http.post(url('/private'), expired),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.json({ code: 'AUTH_RATE_LIMITED', message: 'Busy' }, { status: 429, headers: { 'Retry-After': '60' } })
      }),
    )
    await expect(httpClient.get('/private')).rejects.toMatchObject({ status: 429 })
    await expect(byHand(() => httpClient.get('/private'))()).rejects.toMatchObject({ status: 429 })
    await expect(httpClient.post('/private', {})).rejects.toMatchObject({ status: 429 })
    expect(refreshCalls).toBe(1)
  })

  it('after 429, later requests get the time that is left, not the whole wait', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    useAuthStore.getState().setSession({ accessToken: 'old', role: 'CUSTOMER' })
    server.use(
      http.get(url('/private'), expired),
      http.post(url('/auth/refresh'), () =>
        HttpResponse.json({ code: 'AUTH_RATE_LIMITED', message: 'Busy' }, { status: 429, headers: { 'Retry-After': '60' } }),
      ),
    )
    await expect(httpClient.get('/private')).rejects.toMatchObject({ retryAfterSeconds: 60 })
    vi.setSystemTime(Date.now() + 20_000)
    await expect(httpClient.get('/private')).rejects.toMatchObject({ code: 'AUTH_RATE_LIMITED', retryAfterSeconds: 40 })
    vi.useRealTimers()
  })

  it('does not refresh for a 401 that is not about an expired token', async () => {
    useAuthStore.getState().setSession({ accessToken: 'old', role: 'CUSTOMER' })
    let refreshCalls = 0
    server.use(
      http.get(url('/private'), () => HttpResponse.json({ code: 'ACCESS_TOKEN_INVALID', message: 'no' }, { status: 401 })),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return expired()
      }),
    )
    await expect(httpClient.get('/private')).rejects.toMatchObject({ code: 'ACCESS_TOKEN_INVALID' })
    expect(refreshCalls).toBe(0)
  })

  it('restore: can try again when even the CSRF cookie cannot be fetched', async () => {
    server.use(http.get(url('/auth/csrf'), () => HttpResponse.error()))
    await restoreSession()
    expect(useAuthStore.getState().restoring).toBe('failed')
  })

  it.each(['/auth/sso/session', '/auth/sso/register'])('never replays a one-use ticket on %s', async (path) => {
    let attempts = 0
    server.use(
      http.post(url(path), () => {
        attempts++
        return HttpResponse.json({ code: 'CSRF_INVALID', message: 'csrf' }, { status: 403 })
      }),
    )
    await expect(httpClient.post(path, { ticket: 'one-use' })).rejects.toMatchObject({ code: 'CSRF_INVALID' })
    expect(attempts).toBe(1)
  })

  it('sends a write once more with a new CSRF cookie after 403 CSRF_INVALID', async () => {
    let writes = 0
    server.use(
      http.post(url('/private'), () => {
        writes += 1
        return writes === 1
          ? HttpResponse.json({ code: 'CSRF_INVALID', message: 'csrf' }, { status: 403 })
          : HttpResponse.json({ ok: true })
      }),
    )
    await expect(httpClient.post('/private', {})).resolves.toEqual({ ok: true })
  })

  it('refreshes once more with a new CSRF cookie after 403 CSRF_INVALID, and stays signed in', async () => {
    useAuthStore.getState().setSession({ accessToken: 'old', role: 'CUSTOMER' })
    let refreshCalls = 0
    let csrfCalls = 0
    server.use(
      http.get(url('/private'), ({ request }) =>
        request.headers.get('Authorization') === 'Bearer new' ? HttpResponse.json({ ok: true }) : expired(),
      ),
      http.get(url('/auth/csrf'), () => {
        csrfCalls += 1
        return new HttpResponse(null, { status: 204 })
      }),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return refreshCalls === 1
          ? HttpResponse.json({ code: 'CSRF_INVALID', message: 'csrf' }, { status: 403 })
          : HttpResponse.json({ accessToken: 'new', role: 'CUSTOMER' })
      }),
    )
    await expect(httpClient.get('/private')).resolves.toEqual({ ok: true })
    expect({ refreshCalls, csrfCalls }).toEqual({ refreshCalls: 2, csrfCalls: 1 })
    expect(useAuthStore.getState().accessToken).toBe('new')
  })

  it('tries a CSRF_INVALID refresh only once', async () => {
    useAuthStore.getState().setSession({ accessToken: 'old', role: 'CUSTOMER' })
    let refreshCalls = 0
    server.use(
      http.get(url('/private'), expired),
      http.post(url('/auth/refresh'), () => {
        refreshCalls += 1
        return HttpResponse.json({ code: 'CSRF_INVALID', message: 'csrf' }, { status: 403 })
      }),
    )
    await expect(httpClient.get('/private')).rejects.toMatchObject({ status: 403, code: 'CSRF_INVALID' })
    expect(refreshCalls).toBe(2)
  })

  it('restores the session after a reload without starting a new one, so the booking draft stays', async () => {
    const { generation } = useAuthStore.getState()
    server.use(http.post(url('/auth/refresh'), () => HttpResponse.json({ accessToken: 'restored', role: 'ADMIN' })))
    const restoring = restoreSession()
    expect(useAuthStore.getState().restoring).toBe('pending')
    await restoring
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'restored', role: 'ADMIN', restoring: 'done', generation })
  })

  it.each([
    [401, 'REFRESH_TOKEN_INVALID', 'done'], // nobody is signed in
    [503, 'AUTH_DEPENDENCY_UNAVAILABLE', 'failed'], // nothing changed: can try again
    [503, 'SERVICE_UNAVAILABLE', 'done'], // not sure: sign in again
  ])('restore: %s %s ends as "%s"', async (status, code, restoring) => {
    server.use(http.post(url('/auth/refresh'), () => HttpResponse.json({ code, message: 'no' }, { status })))
    await restoreSession()
    expect(useAuthStore.getState()).toMatchObject({ accessToken: null, restoring })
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
