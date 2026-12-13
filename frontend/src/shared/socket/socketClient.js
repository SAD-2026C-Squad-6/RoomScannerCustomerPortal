import { API_PATHS, WS_BASE_URL } from '../config/apiPaths'

// Socket client: the one WebSocket to WS /ws/notifications.
// Only the Notification module uses it. The inbox (GET /notifications) is the source of
// truth, so after every reconnect the caller reloads the inbox (onReconnect).
//
// How the socket authenticates is decided in card #42 (WebSocket connection and auth plan).
// Until then, buildUrl() has no token in it and the socket is not opened by the app.

const RETRY_DELAYS_MS = [1000, 3000, 9000, 15000]

function buildUrl() {
  const base = WS_BASE_URL || `${window.location.protocol === 'https:' ? 'wss' : 'ws'}://${window.location.host}`
  return `${base}${API_PATHS.notifications.socket}`
}

export function connectNotificationSocket({ onMessage, onReconnect }) {
  let socket = null
  let attempt = 0
  let closedByUs = false
  let retryTimer = null

  const open = () => {
    socket = new WebSocket(buildUrl())

    socket.onopen = () => {
      if (attempt > 0) onReconnect?.()
      attempt = 0
    }

    socket.onmessage = (event) => {
      try {
        onMessage(JSON.parse(event.data))
      } catch {
        // Ignore a message that is not JSON; the inbox reload will still show it.
      }
    }

    socket.onclose = () => {
      if (closedByUs) return
      const delay = RETRY_DELAYS_MS[Math.min(attempt, RETRY_DELAYS_MS.length - 1)]
      attempt += 1
      retryTimer = setTimeout(open, delay)
    }
  }

  open()

  return () => {
    closedByUs = true
    clearTimeout(retryTimer)
    socket?.close()
  }
}
