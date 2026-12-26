// The services a room can have: the codes agreed with Team 11 (External contract §4) and their labels.
// Used by the search filter and the room page. Team 11 supports only these four.

export const AMENITY_OPTIONS = [
  { value: 'FREE_WIFI', label: 'Free WiFi' },
  { value: 'KITCHEN', label: 'Kitchen' },
  { value: 'WASHING_MACHINE', label: 'Washing machine' },
  { value: 'PETS_ALLOWED', label: 'Pets allowed' },
]

// 'FREE_WIFI' → "Free WiFi". Team 11 may add codes later, so an unknown one is shown as it is.
export const amenityLabel = (code) => AMENITY_OPTIONS.find((option) => option.value === code)?.label ?? code
