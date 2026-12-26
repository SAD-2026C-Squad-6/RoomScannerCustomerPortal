import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Notification module's backend calls. No React, no state.
export const notificationService = {
  // GET /notifications → { items: [notification], nextCursor, total }: 20 per page, newest first.
  // Only the filled fields are sent.
  getNotifications: ({ unreadOnly = false } = {}, { cursor = null } = {}) =>
    httpClient.get(API_PATHS.notifications.list, {
      params: { ...(unreadOnly && { unreadOnly }), ...(cursor && { cursor }) },
    }),

  // `total` of the unread list is the number on the bell.
  countUnread: () => notificationService.getNotifications({ unreadOnly: true }).then((page) => page.total ?? 0),

  // POST /notifications/{notificationId}/read → 204, also when it was read before.
  markRead: (notificationId) => httpClient.post(API_PATHS.notifications.read(notificationId)),
}
