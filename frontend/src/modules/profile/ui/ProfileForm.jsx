import { Button, CountrySelect, ErrorBox, FormField, Panel, PhoneInput } from '../../../shared/ui'
import { byHand } from '../../../shared/http/session'
import { useProfile } from '../hooks/useProfile'

// UI layer (FE-L02), wireframe §04: only phone and country can be changed.

const ReadOnly = ({ label, value }) => (
  <FormField label={label}>{(field) => <input {...field} value={value} readOnly disabled />}</FormField>
)

export function ProfileForm() {
  const { profile, form, loadFailed, reload, change, hasChanges, save, cancel, dismiss, status, errors, errorMessage, isBlocked } = useProfile()

  return (
    <Panel aria-label="Personal details">
      <h2 className="mt-0 mb-1">Personal details</h2>
      <p className="mt-0 mb-6 text-sm text-gray-600">You can change your phone number and country. The rest comes from your account.</p>
      {loadFailed && <ErrorBox message="Can't load your profile." onRetry={reload} />}
      {!loadFailed && !form && <p role="status" className="m-0 text-gray-600">Loading your profile…</p>}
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
            <div role="status" className="flex items-center justify-between gap-3 rounded-xl bg-green-100 px-4 py-3 text-green-800">
              Profile saved
              <Button variant="secondary" size="sm" onClick={dismiss}>Dismiss</Button>
            </div>
          )}
          <ReadOnly label="Email" value={profile.email} />
          <PhoneInput value={form.phone} onChange={(phone) => change({ phone })} error={errors.phone} disabled={isBlocked} />
          <CountrySelect
            value={form.countryOfResidence}
            onChange={(countryOfResidence) => change({ countryOfResidence })}
            error={errors.countryOfResidence}
            disabled={isBlocked}
          />
          <ReadOnly label="Birthday" value={profile.birthday} />
          <ReadOnly label="Passport number" value={profile.passportNumberMasked ?? 'Not provided'} />
          {errorMessage && (
            <div role="alert" className="flex flex-wrap items-center gap-3 text-danger">
              {errorMessage}
              {['unknown', 'checking'].includes(status) && (
                <Button variant="secondary" size="sm" onClick={byHand(reload)} disabled={status === 'checking'}>
                  {status === 'checking' ? 'Reloading…' : 'Reload profile'}
                </Button>
              )}
            </div>
          )}
          <div className="flex flex-wrap gap-3 border-t border-slate-200 pt-5">
            <Button type="submit" disabled={!hasChanges || isBlocked}>{status === 'saving' ? 'Saving…' : 'Save changes'}</Button>
            <Button variant="secondary" disabled={!hasChanges || isBlocked} onClick={cancel}>Cancel</Button>
          </div>
        </form>
      )}
    </Panel>
  )
}
