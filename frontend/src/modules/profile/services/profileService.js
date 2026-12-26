import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Profile module's backend calls.
export const profileService = {
  getMe: () => httpClient.get(API_PATHS.customers.me),
  // Only the changed fields: phone and countryOfResidence are the two that can change.
  updateMe: (changes) => httpClient.put(API_PATHS.customers.me, changes),
  // The header replaces the JSON default; with form data the browser adds the boundary itself.
  uploadAvatar: (file) => {
    const form = new FormData()
    // The backend needs a name that fits the picture, and some have another one, such as photo.jfif.
    const hasGoodName = /\.(jpe?g|png)$/i.test(file.name)
    form.append('file', file, hasGoodName ? file.name : file.type === 'image/png' ? 'avatar.png' : 'avatar.jpg')
    return httpClient.post(API_PATHS.customers.avatar, form, { headers: { 'Content-Type': 'multipart/form-data' } })
  },
}
