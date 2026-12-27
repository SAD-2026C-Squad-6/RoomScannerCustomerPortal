import { useState } from 'react'
import { useProfileStore } from '../../../shared/state/profileStore'
import { profileService } from '../services/profileService'

// Hook layer (FE-L03): uploads a new picture. Type and size are checked here first only to help; the backend decides.
// A failed upload keeps the old picture.

const MAX_BYTES = 5 * 1024 * 1024
const TYPES = ['image/jpeg', 'image/png'] // WebP comes later
const MESSAGES = {
  UNSUPPORTED_FILE_TYPE: 'Use a JPEG or PNG image.',
  FILE_TOO_LARGE: 'The image must be 5 MiB or smaller.',
  INVALID_IMAGE: "This image can't be used. Try another one.",
}

export function useAvatarUpload() {
  const [isUploading, setIsUploading] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)

  const upload = async (file) => {
    if (!TYPES.includes(file.type)) return setErrorMessage(MESSAGES.UNSUPPORTED_FILE_TYPE)
    if (file.size > MAX_BYTES) return setErrorMessage(MESSAGES.FILE_TOO_LARGE)
    setIsUploading(true)
    setErrorMessage(null)
    try {
      const { avatarUrl } = await profileService.uploadAvatar(file)
      useProfileStore.getState().setAvatarUrl(avatarUrl)
    } catch (error) {
      setErrorMessage(MESSAGES[error.code] ?? "Can't save right now. Try again.")
    } finally {
      setIsUploading(false)
    }
  }

  return { upload, isUploading, errorMessage }
}
