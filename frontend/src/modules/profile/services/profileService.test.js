import { afterEach, describe, expect, it, vi } from 'vitest'
import { httpClient } from '../../../shared/http/httpClient'
import { profileService } from './profileService'

describe('profileService.uploadAvatar', () => {
  afterEach(() => vi.restoreAllMocks())

  it.each([
    ['me.JPEG', 'image/jpeg', 'me.JPEG'],
    ['photo.jfif', 'image/jpeg', 'avatar.jpg'],
    ['photo', 'image/png', 'avatar.png'],
  ])('sends %s as a name the backend accepts', async (name, type, sent) => {
    const post = vi.spyOn(httpClient, 'post').mockResolvedValue({})
    await profileService.uploadAvatar(new File(['x'], name, { type }))
    expect(post.mock.calls[0][1].get('file').name).toBe(sent)
  })
})
