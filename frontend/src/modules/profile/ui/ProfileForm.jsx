import { Button, CountrySelect, ErrorBox, FormField, PhoneInput } from '../../../shared/ui'
import { useProfile } from '../hooks/useProfile'

// UI layer (FE-L02), wireframe §04: only phone and country can be changed.

const ReadOnly = ({ label, value }) => (
  <FormField label={label}>{(field) => <input {...field} value={value} readOnly disabled />}</FormField>
)

export function ProfileForm() {
  const { profile, form, loadFailed, reload, change, hasChanges, save, cancel, dismiss, status, errors, errorMessage } = useProfile()

  return (
    <section className="rounded-lg border border-slate-300 bg-white p-5">
      <h1>My profile</h1>
      {loadFailed && <ErrorBox message="Can't load your profile." onRetry={reload} />}
      {!loadFailed && !form && <p role="status">Loading your profile…</p>}
      {form && (
        <form
          noValidate
          className="flex flex-col gap-4"
          onSubmit={(event) => {
            event.preventDefault()
            save()
          }}
        >
          {status === 'saved' && (
            <div role="status" className="flex items-center justify-between gap-3 rounded-md bg-green-100 p-3 text-green-800">
              Profile saved
              <Button variant="secondary" size="sm" onClick={dismiss}>Dismiss</Button>
            </div>
          )}
          <ReadOnly label="Email" value={profile.email} />
          <PhoneInput value={form.phone} onChange={(phone) => change({ phone })} error={errors.phone} />
          <CountrySelect
            value={form.countryOfResidence}
            onChange={(countryOfResidence) => change({ countryOfResidence })}
            error={errors.countryOfResidence}
          />
          <ReadOnly label="Birthday" value={profile.birthday} />
          <ReadOnly label="Passport number" value={profile.passportNumberMasked ?? 'Not provided'} />
          {errorMessage && <p role="alert" className="m-0 text-danger">{errorMessage}</p>}
          <div className="flex gap-3">
            <Button type="submit" disabled={!hasChanges || status === 'saving'}>{status === 'saving' ? 'Saving…' : 'Save changes'}</Button>
            <Button variant="secondary" disabled={!hasChanges || status === 'saving'} onClick={cancel}>Cancel</Button>
          </div>
        </form>
      )}
    </section>
  )
}
