import { useRef } from 'react'
import { useProfileStore } from '../../../shared/state/profileStore'
import { Button } from '../../../shared/ui'
import { useAvatarUpload } from '../hooks/useAvatarUpload'

// UI layer (FE-L02), wireframe §04: the picture and "Upload photo".
export function AvatarUpload() {
  const { avatarUrl, avatarFailed, email, reportAvatarFailed } = useProfileStore()
  const { upload, isUploading, errorMessage } = useAvatarUpload()
  const fileInput = useRef(null)

  const handleFile = (event) => {
    const [file] = event.target.files
    event.target.value = '' // so the same file can be chosen again
    if (file) upload(file)
  }

  return (
    <section aria-label="Profile photo" className="flex flex-col items-center gap-3 rounded-lg border border-slate-300 bg-white p-5">
      {avatarUrl && !avatarFailed ? (
        <img src={avatarUrl} alt="Your profile" className="size-24 rounded-full object-cover" onError={reportAvatarFailed} />
      ) : (
        <span aria-hidden="true" className="flex size-24 items-center justify-center rounded-full bg-gray-200 text-3xl font-semibold">
          {(email ?? '?')[0].toUpperCase()}
        </span>
      )}
      <input ref={fileInput} type="file" accept="image/jpeg,image/png" aria-label="Choose a photo" className="hidden" onChange={handleFile} />
      <Button variant="secondary" size="sm" disabled={isUploading} onClick={() => fileInput.current.click()}>
        {isUploading ? 'Uploading…' : 'Upload photo'}
      </Button>
      <p className="m-0 text-center text-sm text-gray-600">JPEG or PNG, up to 5 MiB. Resized automatically.</p>
      {errorMessage && <p role="alert" className="m-0 text-sm text-danger">{errorMessage}</p>}
    </section>
  )
}
