import { useEffect, useState } from 'react'
import { roomService } from '../services/roomService'

// Hook layer (FE-L03): loads the provider's rooms for the search in the page's link (`searchQuery`) and picks the one
// with this id. `room` is null after loading when it is not in the list: it is not free for these dates.
// Without a search it loads nothing.

// The customer is waiting on screen, so the backend gives up on the Provider Portal after 5 s.
const MESSAGES = { PARTNER_TIMEOUT: 'Provider Portal is not responding. Please try again.' }

const INITIAL = { room: null, status: 'loading', errorMessage: null }

export function useRoomDetails(providerId, roomId, searchQuery) {
  const [state, setState] = useState(INITIAL)
  const [reloadKey, setReloadKey] = useState(0) // bump to ask again ("Try again")

  // `ignore` drops the answer when the customer has already left the page.
  useEffect(() => {
    if (!searchQuery) return undefined
    let ignore = false
    roomService
      .getRooms(providerId, searchQuery)
      .then((rooms) => {
        const room = rooms.find((item) => item.roomId === roomId) ?? null
        if (!ignore) setState({ room, status: 'success', errorMessage: null })
      })
      .catch((error) => !ignore && setState({ room: null, status: 'error', errorMessage: MESSAGES[error.code] ?? error.message }))
    return () => {
      ignore = true
    }
  }, [providerId, roomId, searchQuery, reloadKey])

  const reload = () => {
    setState(INITIAL)
    setReloadKey((key) => key + 1)
  }

  return { ...state, reload }
}
