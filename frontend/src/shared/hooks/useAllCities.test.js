import { cleanup, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it } from 'vitest'
import { server } from '../../mocks/server'
import { useAllCities } from './useAllCities'

afterEach(cleanup)

describe('useAllCities', () => {
  it('gives a city with its name and time zone, and null when it is not known', async () => {
    const hook = renderHook(() => useAllCities())
    expect(hook.result.current.status).toBe('loading')
    await waitFor(() => expect(hook.result.current.status).toBe('success'))
    expect(hook.result.current.cityOf('AU-SYD')).toMatchObject({ name: 'Sydney', timeZone: 'Australia/Sydney' })
    expect(hook.result.current.cityOf('XX')).toBeNull()
  })

  it('keeps an empty list when the cities cannot be loaded', async () => {
    server.use(http.get('*/api/cities', () => HttpResponse.error()))
    const hook = renderHook(() => useAllCities())
    await waitFor(() => expect(hook.result.current.status).toBe('error'))
    expect(hook.result.current.cities).toEqual([])
    expect(hook.result.current.cityOf('AU-SYD')).toBeNull()
  })
})
