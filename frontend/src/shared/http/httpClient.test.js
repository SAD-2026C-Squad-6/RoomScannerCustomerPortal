import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { server } from '../../mocks/server'
import { API_BASE_URL } from '../config/apiPaths'
import { useAuthStore } from '../state/authStore'
import { ApiError } from './ApiError'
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
})
