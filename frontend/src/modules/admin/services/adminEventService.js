import { API_PATHS } from '../../../shared/config/apiPaths'
import { httpClient } from '../../../shared/http/httpClient'

// Service layer (FE-L04): the admin's event calls (Internal contract 5b). No React, no state.
export const adminEventService = {
  // GET /admin/events → { items: [event], nextCursor, total }: every event that hasn't ended, cancelled ones too
  list: ({ cursor = null } = {}) => httpClient.get(API_PATHS.admin.events, { params: cursor ? { cursor } : {} }),

  // POST /admin/events → 201 event (version 1)
  create: (event) => httpClient.post(API_PATHS.admin.events, event),

  // PUT /admin/events/{eventId} → 200 event (version + 1). `changes` has the version last read and only what changed;
  // { version, status: 'CANCELLED' } cancels the event.
  update: (eventId, changes) => httpClient.put(API_PATHS.admin.event(eventId), changes),
}
