import { CALLING_CODES } from '../../config/callingCodes'
import { FormField } from '../FormField/FormField'

// Common UI (FE-M01): country calling code + number. `value` is the contract's { callingCode, number }.
export function PhoneInput({ value, onChange, error }) {
  // A saved profile can have a code that is not in our list: keep it selectable.
  const isListed = CALLING_CODES.some(({ code }) => code === value.callingCode)
  return (
    <FormField label="Phone number" error={error}>
      {(field) => (
        <div className="flex gap-2">
          <select
            aria-label="Country calling code"
            className="min-h-11 rounded-lg border border-slate-300 bg-white px-2 text-gray-900"
            value={value.callingCode}
            onChange={(e) => onChange({ ...value, callingCode: e.target.value })}
          >
            {!isListed && <option value={value.callingCode}>{value.callingCode}</option>}
            {CALLING_CODES.map(({ code, label }) => <option key={code} value={code}>{label}</option>)}
          </select>
          <input
            {...field}
            type="tel"
            autoComplete="tel-national"
            value={value.number}
            onChange={(e) => onChange({ ...value, number: e.target.value.trim() })}
          />
        </div>
      )}
    </FormField>
  )
}
