import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { resetProfileMocks } from '../../../mocks/handlers/profile'
import { server } from '../../../mocks/server'
import { API_BASE_URL, API_PATHS } from '../../../shared/config/apiPaths'
import { ProfileForm } from './ProfileForm'

// The profile form (#87, wireframe §04) through UI → useProfile → profileService → the MSW mocks.
// After a 503 or a lost answer the change may already be saved, so the profile is read before anything is sent again
// (PR #97 review).

const ME = `${API_BASE_URL}${API_PATHS.customers.me}`
const phoneNumber = () => screen.getByLabelText('Phone number')

async function changePhoneTo(number) {
  render(<ProfileForm />)
  await screen.findByDisplayValue('912345678')
  fireEvent.change(phoneNumber(), { target: { value: number } })
  fireEvent.click(screen.getByRole('button', { name: 'Save changes' }))
}

describe('ProfileForm', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', 'http://localhost:3000/')
    resetProfileMocks()
  })
  afterEach(cleanup)

  it('saves only what changed', async () => {
    let sent
    server.events.on('request:start', async ({ request }) => {
      if (request.method === 'PUT') sent = await request.clone().json()
    })
    await changePhoneTo('912345699')
    expect(await screen.findByText('Profile saved')).toBeTruthy()
    expect(sent).toEqual({ phone: { callingCode: '+84', number: '912345699' } })
    server.events.removeAllListeners()
  })

  it('after a 503 that saved the change anyway, reads the profile and says it is saved', async () => {
    let gets = 0
    server.use(
      http.put(ME, () => HttpResponse.json({ code: 'SERVICE_UNAVAILABLE', message: 'Try later.' }, { status: 503 })),
      http.get(ME, () => {
        gets += 1
        const number = gets === 1 ? '912345678' : '912345699' // the second read finds the change saved
        return HttpResponse.json({ email: 'liv.parker@example.com', phone: { callingCode: '+84', number }, countryOfResidence: 'VN', birthday: '1990-01-01' })
      }),
    )
    await changePhoneTo('912345699')
    expect(await screen.findByText('Profile saved')).toBeTruthy()
    expect(gets).toBe(2)
    expect(screen.getByRole('button', { name: 'Save changes' }).disabled).toBe(true) // nothing left to send
  })

  it('after a lost answer that saved nothing, keeps what was typed and lets the customer try again', async () => {
    let puts = 0
    server.use(http.put(ME, () => {
      puts += 1
      return HttpResponse.error()
    }))
    await changePhoneTo('912345699')
    expect((await screen.findByRole('alert')).textContent).toContain("Can't save right now. Try again.")
    expect(phoneNumber().value).toBe('912345699')
    expect(screen.getByRole('button', { name: 'Save changes' }).disabled).toBe(false)
    expect(puts).toBe(1)
  })

  it('when the profile cannot be read either, asks for a reload before saving again', async () => {
    let gets = 0
    server.use(
      http.put(ME, () => HttpResponse.json({ code: 'SERVICE_UNAVAILABLE', message: 'Try later.' }, { status: 503 })),
      http.get(ME, () => {
        gets += 1
        if (gets === 2) return HttpResponse.error()
        return HttpResponse.json({ email: 'liv.parker@example.com', phone: { callingCode: '+84', number: '912345678' }, countryOfResidence: 'VN', birthday: '1990-01-01' })
      }),
    )
    await changePhoneTo('912345699')
    expect((await screen.findByRole('alert')).textContent).toContain("We can't tell if your change was saved.")
    expect(screen.getByRole('button', { name: 'Save changes' }).disabled).toBe(true)
    fireEvent.click(screen.getByRole('button', { name: 'Reload profile' }))
    expect(await screen.findByDisplayValue('912345678')).toBeTruthy()
    expect(screen.queryByRole('alert')).toBeNull()
  })
})
