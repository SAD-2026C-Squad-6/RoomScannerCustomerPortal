import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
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
const profileWith = ({ number = '912345678', country = 'VN' } = {}) => ({
  email: 'liv.parker@example.com',
  phone: { callingCode: '+84', number },
  countryOfResidence: country,
  birthday: '1990-01-01',
})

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
    // The read works and the phone is not saved: what was typed stays, and Save can be pressed again.
    expect(await screen.findByText("Can't save right now. Try again.")).toBeTruthy()
    expect(phoneNumber().value).toBe('912345699')
    expect(screen.getByRole('button', { name: 'Save changes' }).disabled).toBe(false)
  })

  it('keeps Save off while the reload runs and after it fails, and sends no second PUT', async () => {
    let gets = 0
    let puts = 0
    let release
    server.use(
      http.put(ME, () => {
        puts += 1
        return HttpResponse.error()
      }),
      http.get(ME, async () => {
        gets += 1
        if (gets === 2) return HttpResponse.error() // the read right after the lost answer
        if (gets === 3) {
          await new Promise((resolve) => (release = resolve)) // the reload is held, then fails
          return HttpResponse.error()
        }
        return HttpResponse.json(profileWith({ number: gets === 1 ? '912345678' : '912345699' }))
      }),
    )
    await changePhoneTo('912345699')
    expect((await screen.findByRole('alert')).textContent).toContain("We can't tell if your change was saved.")

    fireEvent.click(screen.getByRole('button', { name: 'Reload profile' }))
    expect(screen.getByRole('button', { name: 'Reloading…' }).disabled).toBe(true)
    expect(screen.getByRole('button', { name: 'Save changes' }).disabled).toBe(true)
    fireEvent.submit(phoneNumber().closest('form')) // the submit handler refuses too, not only the button
    await waitFor(() => expect(release).toBeTypeOf('function'))
    release()

    expect(await screen.findByRole('button', { name: 'Reload profile' })).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Save changes' }).disabled).toBe(true)
    fireEvent.submit(phoneNumber().closest('form'))
    expect(puts).toBe(1)

    fireEvent.click(screen.getByRole('button', { name: 'Reload profile' }))
    expect(await screen.findByText('Profile saved')).toBeTruthy() // only a read that works ends it
    expect(puts).toBe(1)
  })

  it('compares only what was sent: a phone already saved, and a country changed elsewhere, stay', async () => {
    let reads = 0
    server.use(
      http.put(ME, () => HttpResponse.error()),
      http.get(ME, () => HttpResponse.json(profileWith(reads++ === 0 ? {} : { number: '912345699', country: 'AU' }))),
    )
    await changePhoneTo('912345699')
    expect(await screen.findByText('Profile saved')).toBeTruthy()
    expect(screen.getByLabelText('Country of residence').value).toBe('AU')
    expect(screen.getByRole('button', { name: 'Save changes' }).disabled).toBe(true)
  })

  it('compares only what was sent: a phone not saved yet is sent alone, the new country is not undone', async () => {
    let reads = 0
    const sent = []
    server.use(
      http.put(ME, async ({ request }) => {
        sent.push(await request.json())
        return sent.length === 1 ? HttpResponse.error() : HttpResponse.json(profileWith({ number: '912345699', country: 'AU' }))
      }),
      http.get(ME, () => HttpResponse.json(profileWith(reads++ === 0 ? {} : { country: 'AU' }))),
    )
    await changePhoneTo('912345699')
    expect((await screen.findByRole('alert')).textContent).toContain("Can't save right now. Try again.")
    expect(phoneNumber().value).toBe('912345699')
    expect(screen.getByLabelText('Country of residence').value).toBe('AU')

    fireEvent.click(screen.getByRole('button', { name: 'Save changes' }))
    expect(await screen.findByText('Profile saved')).toBeTruthy()
    expect(sent[1]).toEqual({ phone: { callingCode: '+84', number: '912345699' } })
  })
})
