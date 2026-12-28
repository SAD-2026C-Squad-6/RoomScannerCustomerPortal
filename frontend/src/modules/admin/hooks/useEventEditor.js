import { useState } from 'react'
import { adminEventService } from '../services/adminEventService'
import { cityTimeToUtc, utcToCityTime } from '../utils/zonedTime'

// Hook layer (FE-L03): the form that creates or edits one event (POST / PUT /admin/events, contract 5b).
// The admin types the times as they are in the event's city; they are sent in UTC. An edit sends the version it read
// and only the fields that changed. The limits are the backend's (EventLimits): checked here first, and the
// backend's own answer is shown under the field too.
//   event     null for a new event
//   cityOf    cityId → { name, timeZone }, from GET /cities
//   onSaved   (savedEvent, isNew) after a 200 / 201
//   onStale   after 409 VERSION_CONFLICT or 404: the list must be read again

export const LIMITS = { name: 200, location: 300, description: 4000 }
const FIELDS = ['name', 'cityId', 'location', 'startsAt', 'endsAt', 'description']

const ISSUES = {
  required: 'Required.',
  unknown_city: 'Choose a city from the list.',
  must_be_after_startsAt: 'Must be after the start.',
}
const tooLong = (field) => `At most ${LIMITS[field]} characters.`

function formOf(event, cityOf) {
  if (!event) return { name: '', cityId: '', location: '', startsAt: '', endsAt: '', description: '' }
  const zone = cityOf(event.cityId)?.timeZone ?? event.timeZone
  return {
    name: event.name, cityId: event.cityId, location: event.location, description: event.description ?? '',
    startsAt: utcToCityTime(event.startsAt, zone), endsAt: utcToCityTime(event.endsAt, zone),
  }
}

export function problemsOf(form, toUtc) {
  const problems = {}
  for (const field of ['name', 'cityId', 'location', 'startsAt', 'endsAt']) {
    if (!String(form[field]).trim()) problems[field] = ISSUES.required
  }
  for (const field of Object.keys(LIMITS)) {
    if (form[field].length > LIMITS[field]) problems[field] = tooLong(field)
  }
  if (!problems.startsAt && !problems.endsAt && form.cityId && Date.parse(toUtc(form.endsAt)) <= Date.parse(toUtc(form.startsAt))) {
    problems.endsAt = ISSUES.must_be_after_startsAt
  }
  return problems
}

export function useEventEditor({ event, cityOf, onSaved, onStale }) {
  const [form, setForm] = useState(() => formOf(event, cityOf))
  const [errors, setErrors] = useState({})
  const [errorMessage, setErrorMessage] = useState(null)
  const [isSaving, setIsSaving] = useState(false)

  const timeZone = cityOf(form.cityId)?.timeZone ?? event?.timeZone ?? null
  const toUtc = (local) => cityTimeToUtc(local, timeZone)
  const change = (field, value) => setForm((current) => ({ ...current, [field]: value }))

  // What the API gets: the whole event for a new one; for an edit, only what differs from what was read.
  function body() {
    const full = { ...form, name: form.name.trim(), location: form.location.trim(), startsAt: toUtc(form.startsAt), endsAt: toUtc(form.endsAt) }
    if (!event) return { ...full, description: form.description || null }
    const changes = { version: event.version }
    for (const field of FIELDS) {
      if (full[field] !== (event[field] ?? '')) changes[field] = full[field]
    }
    return changes
  }

  const save = async () => {
    const problems = problemsOf(form, toUtc)
    setErrors(problems)
    setErrorMessage(null)
    if (Object.keys(problems).length) return
    const request = body()
    if (event && Object.keys(request).length === 1) {
      setErrorMessage('Nothing has changed.')
      return
    }
    setIsSaving(true)
    try {
      const saved = event ? await adminEventService.update(event.eventId, request) : await adminEventService.create(request)
      onSaved(saved, !event)
    } catch (error) {
      if (error.code === 'VALIDATION_FAILED' && error.details.length) {
        setErrors(Object.fromEntries(error.details.map(({ field, issue }) => [field, issue === 'too_long' ? tooLong(field) : ISSUES[issue] ?? 'Not valid.'])))
      } else if (error.code === 'VERSION_CONFLICT' || error.code === 'EVENT_NOT_FOUND') {
        onStale('This event was changed meanwhile. The list shows it as it is now: open it again to edit.')
      } else {
        setErrorMessage(error.message)
      }
    } finally {
      setIsSaving(false)
    }
  }

  return { form, change, errors, errorMessage, isSaving, save, timeZone }
}
