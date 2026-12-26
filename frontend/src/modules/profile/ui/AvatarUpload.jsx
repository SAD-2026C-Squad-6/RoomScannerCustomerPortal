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
    <section aria-label="Profile photo" className="flex flex-col items-center gap-3 rounded-2xl border border-slate-200 bg-white p-6 shadow-[0_1px_3px_rgb(0_0_0/0.05)]">
      {avatarUrl && !avatarFailed ? (
        <img src={avatarUrl} alt="Your profile" className="size-28 rounded-full object-cover ring-2 ring-gold/70 ring-offset-4 ring-offset-white" onError={reportAvatarFailed} />
      ) : (
        <span aria-hidden="true" className="flex size-28 items-center justify-center rounded-full bg-premium font-heading text-5xl font-semibold text-gold ring-2 ring-gold/70 ring-offset-4 ring-offset-white">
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
