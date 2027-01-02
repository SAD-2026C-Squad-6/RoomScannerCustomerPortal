import { useCountries } from '../../hooks/useCountries'
import { FormField } from '../FormField/FormField'

// Common UI (FE-M01): country of residence (register, Google sign-up, profile).
export function CountrySelect({ value, onChange, error, disabled = false }) {
  const { countries, hasFailed } = useCountries()
  return (
    <FormField label="Country of residence" error={error ?? (hasFailed ? "Can't load the countries. Reload the page." : undefined)}>
      {(field) => (
        <select {...field} value={value} disabled={disabled} onChange={(e) => onChange(e.target.value)}>
          <option value="" disabled>Choose a country</option>
          {countries.map(({ code, name }) => <option key={code} value={code}>{name}</option>)}
        </select>
      )}
    </FormField>
  )
}
