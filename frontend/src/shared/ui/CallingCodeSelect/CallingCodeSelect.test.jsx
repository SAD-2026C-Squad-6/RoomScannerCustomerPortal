import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { useState } from 'react'
import { afterEach, describe, expect, it } from 'vitest'
import { CALLING_CODES, callingCodeOf, mainRegionOf } from '../../config/callingCodes'
import { PhoneInput } from '../PhoneInput/PhoneInput'

// The calling code picker (PhoneInput, sign-in form): every region with a code, not only a few.

function Phone({ initial }) {
  const [phone, setPhone] = useState(initial)
  return (
    <>
      <PhoneInput value={phone} onChange={setPhone} />
      <output>{phone.callingCode}</output>
    </>
  )
}
const picker = () => screen.getByLabelText('Country calling code')
const sent = () => screen.getByRole('status').textContent

describe('CallingCodeSelect', () => {
  afterEach(cleanup)

  it('offers every region with a calling code, each once', () => {
    expect(CALLING_CODES).toHaveLength(245)
    expect(new Set(CALLING_CODES.map(({ region }) => region)).size).toBe(245)
    expect(callingCodeOf('VN')).toBe('+84')
    expect(callingCodeOf('BR')).toBe('+55')
    expect(callingCodeOf('ZA')).toBe('+27')
    expect(callingCodeOf('AQ')).toBeUndefined() // Antarctica has none
  })

  it('shows the country names in order, so typing the first letters finds the country', () => {
    const labels = CALLING_CODES.map(({ label }) => label)
    expect(labels).toEqual([...labels].sort((a, b) => a.localeCompare(b, 'en')))
    expect(labels).toContain('Vietnam +84')
    expect(labels).toContain('Germany +49')
    expect(labels).toContain('United Kingdom +44')
    expect(labels[0]).toBe('Afghanistan +93')
  })

  it('reads a shared code back as its main region', () => {
    expect(mainRegionOf('+1')).toBe('US')
    expect(mainRegionOf('+44')).toBe('GB')
    expect(mainRegionOf('+7')).toBe('RU')
    expect(mainRegionOf('+999')).toBeUndefined()
  })

  it('sends the code of the region picked, and keeps Canada picked although it shares +1', () => {
    render(<Phone initial={{ callingCode: '+61', number: '' }} />)
    expect(picker().options).toHaveLength(245)
    expect(picker().value).toBe('AU')

    fireEvent.change(picker(), { target: { value: 'BR' } })
    expect(sent()).toBe('+55')

    fireEvent.change(picker(), { target: { value: 'CA' } })
    expect(sent()).toBe('+1')
    expect(picker().value).toBe('CA')
    expect(picker().selectedOptions[0].textContent).toBe('Canada +1')
  })

  it('shows a saved +1 as US, and keeps a saved code that is not listed', () => {
    render(<Phone initial={{ callingCode: '+1', number: '' }} />)
    expect(picker().value).toBe('US')
    cleanup()

    render(<Phone initial={{ callingCode: '+999', number: '' }} />)
    expect(picker().selectedOptions[0].textContent).toBe('+999')
    expect(picker().options).toHaveLength(246)
  })
})
