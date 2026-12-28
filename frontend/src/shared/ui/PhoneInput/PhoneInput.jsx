import { CallingCodeSelect } from '../CallingCodeSelect/CallingCodeSelect'
import { FormField } from '../FormField/FormField'

// Common UI (FE-M01): country calling code + number. `value` is the contract's { callingCode, number }.
export function PhoneInput({ value, onChange, error }) {
  return (
    <FormField label="Phone number" error={error}>
      {(field) => (
        <div className="flex gap-2">
          <CallingCodeSelect
            aria-label="Country calling code"
            // A fixed width: a long name ("British Indian Ocean Territory +246") must not push the number field away.
            className="min-h-11 w-44 shrink-0 truncate rounded-lg border border-slate-300 bg-white px-2 text-gray-900"
            value={value.callingCode}
            onChange={(callingCode) => onChange({ ...value, callingCode })}
          />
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
