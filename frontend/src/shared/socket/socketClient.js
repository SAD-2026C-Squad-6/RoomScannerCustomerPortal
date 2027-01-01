import { API_PATHS, WS_BASE_URL } from '../config/apiPaths'
import { refreshOnce } from '../http/session'
import { useAuthStore } from '../state/authStore'

// Socket client: the one WebSocket to WS /ws/notifications (Internal contract §9a.1). Only the Notification module
// uses it. The inbox (GET /notifications) is the source of truth: the caller loads it on every onReady.
//
//   onReady()                    the server accepted the token; again after every reconnect
//   onNotification(notification)  a new notice
//   onPause()                    no valid token, and the service for a new one is busy: waits for one, then onReady() again
// Gives back a function that closes the connection for good.

const LONGEST_WAIT_MS = 30_000
const STABLE_AFTER_MS = 60_000 // a connection that lived this long was a good one

const TOKEN_NOT_VALID = 4401 // also when the token expires, so this is normal after 15 minutes
const NO_USE_TO_RETRY = [4403, 1008, 1009] // wrong role, message against the rules, message too big

function socketUrl() {
  const base = WS_BASE_URL || `${window.location.protocol === 'https:' ? 'wss' : 'ws'}://${window.location.host}`
  return `${base}${API_PATHS.notifications.socket}`
}

// 1, 2, 4, 8, 16 and then 30 seconds. A bit less at random, so not all browsers come back in the same moment.
function waitBefore(attempt) {
  const longest = Math.min(1000 * 2 ** attempt, LONGEST_WAIT_MS)
  return longest * (0.8 + Math.random() * 0.2)
}

function readMessage(data) {
  try {
    return JSON.parse(data)
  } catch {
    return null // not JSON: ignored, the inbox still has every notice
  }
}

export function connectNotificationSocket({ onReady, onNotification, onPause }) {
  const { generation } = useAuthStore.getState() // the session this connection is for
  let socket = null
  let sentToken = null
  let attempt = 0 // failed connections in a row
  let hasRenewedToken = false // one new token per problem, so a token that never works can't cause a loop
  let isClosedByUs = false
  let retryTimer = null
  let stableTimer = null
  let stopWaitingForToken = () => {}

  const open = () => {
    socket = new WebSocket(socketUrl())
    socket.onopen = () => {
      // The token goes in the first message, never in the URL: a URL can end up in a log.
      sentToken = useAuthStore.getState().accessToken
      send({ type: 'auth', accessToken: sentToken })
    }
    socket.onmessage = ({ data }) => handleMessage(readMessage(data))
    socket.onclose = ({ code }) => handleClose(code)
  }

  const send = (message) => socket.send(JSON.stringify(message))

  const handleMessage = (message) => {
    if (isClosedByUs) return
    if (message?.type === 'ping') send({ type: 'pong' })
    if (message?.type === 'notification.created') onNotification(message.notification)
    if (message?.type === 'auth.ok') {
      stableTimer = setTimeout(() => {
        attempt = 0
        hasRenewedToken = false
      }, STABLE_AFTER_MS)
      onReady()
    }
  }

  const handleClose = (code) => {
    clearTimeout(stableTimer)
    if (isClosedByUs || NO_USE_TO_RETRY.includes(code)) return
    if (code === TOKEN_NOT_VALID) renewToken()
    else retryLater()
  }

  const retryLater = () => {
    if (!navigator.onLine) {
      window.addEventListener('online', open, { once: true }) // no internet: wait until it is back
      return
    }
    retryTimer = setTimeout(open, waitBefore(attempt))
    attempt += 1
  }

  const renewToken = async () => {
    const { accessToken, signOut } = useAuthStore.getState()
    if (hasRenewedToken || signOut !== null) return
    hasRenewedToken = true
    try {
      // Another request may have renewed the token already: then that one is used.
      if (accessToken === sentToken) await refreshOnce(generation)
      if (!isClosedByUs) open()
    } catch {
      // The session has ended: refreshOnce signed the customer out, and the caller closes this connection.
      // Or the service is busy (429, 503): the session is kept, but we never ask again by ourselves (contract §2).
      if (isClosedByUs) return
      openWithNextToken()
      onPause()
    }
  }

  // Waits until another request gets a new token for this session, e.g. when the customer opens a page.
  // subscribe() gives back the function that stops the waiting.
  const openWithNextToken = () => {
    stopWaitingForToken = useAuthStore.subscribe((state) => {
      if (state.generation !== generation || state.signOut !== null || state.accessToken === sentToken) return
      stopWaitingForToken()
      open()
    })
  }

  open()

  return () => {
    isClosedByUs = true
    clearTimeout(retryTimer)
    clearTimeout(stableTimer)
    stopWaitingForToken()
    window.removeEventListener('online', open)
    socket.close()
  }
}
