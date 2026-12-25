import { CountrySelect, FormField, PhoneInput } from '../../../shared/ui'

// Phone, country and birthday: the part that the create-account form and the Google form share.
export function PersonalFields({ form, errors, onChange }) {
  return (
    <>
      <PhoneInput value={form.phone} onChange={(phone) => onChange({ phone })} error={errors.phone} />
      <CountrySelect value={form.countryOfResidence} onChange={(countryOfResidence) => onChange({ countryOfResidence })} error={errors.countryOfResidence} />
      <FormField label="Birthday" error={errors.birthday}>
        {(field) => <input {...field} type="date" autoComplete="bday" value={form.birthday} onChange={(e) => onChange({ birthday: e.target.value })} />}
      </FormField>
    </>
  )
}
