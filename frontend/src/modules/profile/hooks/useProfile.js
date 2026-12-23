import { useEffect, useState } from 'react'
import { profileService } from '../services/profileService'

// Hook layer (FE-L03): loads the profile, keeps the form values and saves only what changed (#44 §5).
// The profile stays in memory only.

const formOf = ({ phone, countryOfResidence }) => ({ phone, countryOfResidence })
const isSamePhone = (a, b) => a.callingCode === b.callingCode && a.number === b.number

const MESSAGES = {
  phone: 'Use digits only, up to 12.',
  countryOfResidence: 'Required.',
}

export function useProfile() {
  const [profile, setProfile] = useState(null)
  const [form, setForm] = useState(null)
  const [loadFailed, setLoadFailed] = useState(false)
  const [reloadKey, setReloadKey] = useState(0)
  const [saving, setSaving] = useState({ status: 'idle', errors: {}, errorMessage: null }) // idle | saving | saved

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
    if (changes.phone && !/^\d{1,12}$/.test(changes.phone.number)) {
      setSaving({ status: 'idle', errors: { phone: MESSAGES.phone }, errorMessage: null })
      return
    }
    setSaving({ status: 'saving', errors: {}, errorMessage: null })
    try {
      const saved = await profileService.updateMe(changes)
      setProfile(saved)
      setForm(formOf(saved))
      setSaving({ status: 'saved', errors: {}, errorMessage: null })
    } catch (error) {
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

  const resetSaving = () => setSaving({ status: 'idle', errors: {}, errorMessage: null })
  return {
    profile,
    form,
    loadFailed,
    reload: () => {
      setLoadFailed(false)
      setReloadKey((key) => key + 1)
    },
    change: (fields) => setForm((current) => ({ ...current, ...fields })),
    hasChanges: Object.keys(changes).length > 0,
    save,
    cancel: () => {
      setForm(formOf(profile))
      resetSaving()
    },
    dismiss: resetSaving,
    ...saving,
  }
}
