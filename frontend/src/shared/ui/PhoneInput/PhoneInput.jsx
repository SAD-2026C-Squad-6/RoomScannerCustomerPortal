import { CallingCodeSelect } from '../CallingCodeSelect/CallingCodeSelect'
import { FormField } from '../FormField/FormField'

// Common UI (FE-M01): country calling code + number. `value` is the contract's { callingCode, number }.
export function PhoneInput({ value, onChange, error, disabled = false }) {
  return (
    <FormField label="Phone number" error={error}>
      {(field) => (
        // Side by side only where the form is wide enough (24rem), else under each other: the number must stay readable on a phone.
        <div className="@container">
          <div className="flex flex-col gap-2 @sm:flex-row">
            <CallingCodeSelect
              aria-label="Country calling code"
              // A fixed width: a long name ("British Indian Ocean Territory +246") must not push the number field away.
              className="min-h-11 w-full shrink-0 truncate rounded-lg border border-slate-300 bg-white px-2 text-gray-900 @sm:w-56"
              value={value.callingCode}
              disabled={disabled}
              onChange={(callingCode) => onChange({ ...value, callingCode })}
            />
            <input
              {...field}
              type="tel"
              autoComplete="tel-national"
              value={value.number}
              disabled={disabled}
              onChange={(e) => onChange({ ...value, number: e.target.value.trim() })}
            />
          </div>
        </div>
      )}
    </FormField>
  )
}
