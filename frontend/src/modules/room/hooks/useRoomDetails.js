// Hook layer: loads one room for RoomDetails.
// Placeholder until card #45 adds the service call (GET /providers/{providerId}/rooms).

export function useRoomDetails(providerId, roomId) {
  return { room: providerId && roomId ? { providerId, roomId } : null, isLoading: false, error: null }
}
