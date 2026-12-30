import { Button, FormField, Panel } from '../../../../shared/ui'
import { LIMITS, useEventEditor } from '../../hooks/useEventEditor'

// UI layer (FE-L02): the form for a new event, or for editing one. Times are typed as they are in the event's city.
export function EventEditor({ event, cities, citiesFailed, cityOf, nameRef, onSaved, onStale, onClose }) {
  const { form, change, errors, errorMessage, isSaving, save, timeZone } = useEventEditor({ event, cityOf, onSaved, onStale })
  const input = (field) => ({ value: form[field], onChange: (e) => change(field, e.target.value) })
  const cityTime = timeZone ? `Time in ${cityOf(form.cityId)?.name ?? 'the city'} (${timeZone}).` : 'Choose the city first.'

  const handleSubmit = (e) => {
    e.preventDefault()
    save()
  }

  return (
    <Panel>
      <form aria-label={event ? `Edit ${event.name}` : 'New event'} onSubmit={handleSubmit} noValidate className="flex flex-col gap-4">
        <h2 className="m-0">{event ? 'Edit event' : 'New event'}</h2>
        {errorMessage && <p role="alert" className="m-0 text-danger">{errorMessage}</p>}
        {/* The form opens above the list: the focus brings it into view after Edit on a lower row. */}
        <FormField label="Name" error={errors.name} hint={`At most ${LIMITS.name} characters.`}>
          {(field) => <input {...field} {...input('name')} ref={nameRef} autoFocus />}
        </FormField>
        <div className="grid gap-4 sm:grid-cols-2">
          <FormField label="City" error={errors.cityId ?? (citiesFailed ? "The cities can't be loaded. Reload the page." : undefined)}>
            {(field) => (
              <select {...field} {...input('cityId')}>
                <option value="">Choose a city</option>
                {cities.map((city) => <option key={city.cityId} value={city.cityId}>{city.name}</option>)}
              </select>
            )}
          </FormField>
          <FormField label="Location" error={errors.location} hint="The venue or address in the city.">
            {(field) => <input {...field} {...input('location')} />}
          </FormField>
          <FormField label="Starts" error={errors.startsAt} hint={cityTime}>
            {(field) => <input {...field} type="datetime-local" {...input('startsAt')} />}
          </FormField>
          <FormField label="Ends" error={errors.endsAt} hint={cityTime}>
            {(field) => <input {...field} type="datetime-local" {...input('endsAt')} />}
          </FormField>
        </div>
        <FormField label="Description (optional)" error={errors.description} hint={`At most ${LIMITS.description} characters.`}>
          {(field) => <textarea {...field} rows={4} {...input('description')} />}
        </FormField>
        <div className="flex flex-wrap gap-3">
          <Button type="submit" disabled={isSaving}>{isSaving ? 'Saving…' : event ? 'Save changes' : 'Create event'}</Button>
          <Button type="button" variant="secondary" onClick={onClose} disabled={isSaving}>Close</Button>
        </div>
      </form>
    </Panel>
  )
}
