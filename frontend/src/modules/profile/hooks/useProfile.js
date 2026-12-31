import { useEffect, useRef, useState } from 'react'
import { useAuthStore } from '../../../shared/state/authStore'
import { profileService } from '../services/profileService'

// Hook layer (FE-L03): loads the profile, keeps the form values and saves only what changed (#44 §5).
// The profile stays in memory only.

const formOf = ({ phone, countryOfResidence }) => ({ phone, countryOfResidence })
const isSamePhone = (a, b) => a.callingCode === b.callingCode && a.number === b.number
// Is every field that was sent already saved like that?
const isApplied = (sent, current) =>
  (!sent.phone || isSamePhone(sent.phone, current.phone)) &&
  (sent.countryOfResidence === undefined || sent.countryOfResidence === current.countryOfResidence)

// No answer, or the server could not finish: the change may already be saved (contract: read before trying again).
// Not when the write was refused before anything changed (its token had expired and the refresh failed).
const mayHaveSaved = (error) => !error.notApplied && (error.status === 0 || error.status >= 500)

const MESSAGES = {
  phone: 'Use digits only, up to 12.',
  countryOfResidence: 'Required.',
}

export function useProfile() {
  const [profile, setProfile] = useState(null)
  const [form, setForm] = useState(null)
  const [loadFailed, setLoadFailed] = useState(false)
  const [reloadKey, setReloadKey] = useState(0)
  // idle | saving | saved | unknown (a save may have happened) | checking (reading the profile after unknown)
  const [saving, setSaving] = useState({ status: 'idle', errors: {}, errorMessage: null })
  const unsure = useRef(null) // the changes of a save whose answer was lost, until a read tells what happened
  const isBlocked = ['saving', 'unknown', 'checking'].includes(saving.status)
  // A late answer is used only while this page is open for the session that sent the save.
  const isOpen = useRef(true)
  useEffect(() => {
    isOpen.current = true
    return () => {
      isOpen.current = false
    }
  }, [])
  const stillFor = (generation) => isOpen.current && useAuthStore.getState().generation === generation

  useEffect(() => {
    let ignore = false
    profileService
      .getMe()
      .then((loaded) => {
        if (ignore) return
        setProfile(loaded)
        setForm(formOf(loaded))
      })
      .catch(() => !ignore && setLoadFailed(true))
    return () => {
      ignore = true
    }
  }, [reloadKey])

  const changes = {}
  if (form && !isSamePhone(form.phone, profile.phone)) changes.phone = form.phone
  if (form && form.countryOfResidence !== profile.countryOfResidence) changes.countryOfResidence = form.countryOfResidence

  const save = async () => {
    if (isBlocked || unsure.current) return // never a second PUT before the first one is known
    if (changes.phone && !/^\d{1,12}$/.test(changes.phone.number)) {
      setSaving({ status: 'idle', errors: { phone: MESSAGES.phone }, errorMessage: null })
      return
    }
    setSaving({ status: 'saving', errors: {}, errorMessage: null })
    const generation = useAuthStore.getState().generation
    try {
      const saved = await profileService.updateMe(changes)
      if (!stillFor(generation)) return
      setProfile(saved)
      setForm(formOf(saved))
      setSaving({ status: 'saved', errors: {}, errorMessage: null })
    } catch (error) {
      if (!stillFor(generation)) return // left, or another account: no read, nothing shown
      if (mayHaveSaved(error)) {
        unsure.current = changes
        await readAfterUnknownSave(generation)
        return
      }
      // The form keeps what the customer typed.
      const errors = {}
      if (error.code === 'DUPLICATE_PHONE') errors.phone = 'This phone number is already registered.'
      if (error.code === 'VALIDATION_FAILED') {
        error.details.map(({ field }) => field.split('.')[0]).forEach((field) => (errors[field] = MESSAGES[field]))
      }
      const isShown = Object.values(errors).some(Boolean)
      setSaving({ status: 'idle', errors, errorMessage: isShown ? null : "Can't save right now. Try again." })
    }
  }

  // After a 503 or a lost answer, GET the profile before anything is sent again (PR #97 review). Only the fields that
  // were sent are compared: the others may have been changed elsewhere and are taken from this read, so a new Save
  // can't put an old value back. Sent and there: saved. Sent and not there: the form keeps what was typed for them.
  async function readAfterUnknownSave(generation) {
    const sent = unsure.current
    try {
      const current = await profileService.getMe()
      if (!stillFor(generation)) return
      unsure.current = null
      setProfile(current)
      if (isApplied(sent, current)) {
        setForm(formOf(current))
        setSaving({ status: 'saved', errors: {}, errorMessage: null })
      } else {
        setForm({ ...formOf(current), ...sent })
        setSaving({ status: 'idle', errors: {}, errorMessage: "Can't save right now. Try again." })
      }
    } catch {
      if (!stillFor(generation)) return
      // Not known whether it was saved: the button stays off until the profile can be read again.
      setSaving({ status: 'unknown', errors: {}, errorMessage: "We can't tell if your change was saved. Reload your profile to check." })
    }
  }

  const resetSaving = () => setSaving({ status: 'idle', errors: {}, errorMessage: null })
  return {
    profile,
    form,
    loadFailed,
    reload: () => {
      if (unsure.current) {
        // Only a read that works leaves the unknown state; Save stays off while it runs and after it fails.
        if (saving.status === 'checking') return
        setSaving((current) => ({ ...current, status: 'checking' }))
        readAfterUnknownSave(useAuthStore.getState().generation)
        return
      }
      setLoadFailed(false)
      resetSaving()
      setReloadKey((key) => key + 1)
    },
    // No typing while a save is open: a read after it would replace what was typed (the fields are off as well).
    change: (fields) => !isBlocked && setForm((current) => ({ ...current, ...fields })),
    hasChanges: Object.keys(changes).length > 0,
    save,
    cancel: () => {
      if (isBlocked) return
      setForm(formOf(profile))
      resetSaving()
    },
    dismiss: resetSaving,
    ...saving,
    isBlocked,
  }
}
