import { useState } from 'react'
import { CALLING_CODES, callingCodeOf, mainRegionOf } from '../../config/callingCodes'

// Common UI (FE-M01): the country calling code picker of PhoneInput and the sign-in form. One entry per region, so
// "Canada +1" can be picked although it sends the same '+1' as "United States +1". `value` and `onChange` use the code ('+84');
// the region picked is remembered here, since the code alone can't tell CA from US.
//   placeholder  text of an empty first entry (the sign-in form: no code chosen yet)
//   …props       passed on to the <select> (id, aria-label, className, aria-invalid…)

const UNLISTED = 'unlisted'

export function CallingCodeSelect({ value, onChange, placeholder, ...props }) {
  const [picked, setPicked] = useState(null)
  const isListed = mainRegionOf(value) !== undefined
  let selected = ''
  if (picked && callingCodeOf(picked) === value) selected = picked
  else if (isListed) selected = mainRegionOf(value)
  else if (value) selected = UNLISTED

  const choose = (region) => {
    if (region === UNLISTED) return
    setPicked(region || null)
    onChange(region ? callingCodeOf(region) : '')
  }

  return (
    <select {...props} value={selected} onChange={(event) => choose(event.target.value)}>
      {placeholder !== undefined && <option value="">{placeholder}</option>}
      {/* A saved profile can have a code that is not listed: keep it selectable. */}
      {value && !isListed && <option value={UNLISTED}>{value}</option>}
      {CALLING_CODES.map(({ region, label }) => <option key={region} value={region}>{label}</option>)}
    </select>
  )
}
