import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the Notification module's backend calls.
export const notificationService = {
  // `total` of the unread list is the number on the bell.
  countUnread: () => httpClient.get(API_PATHS.notifications.list, { params: { unreadOnly: true } }).then((page) => page.total ?? 0),
}
