// The services a room can have: the codes agreed with Team 11 (External contract §4) and their labels.
// Used by the search filter and the room page. The wireframe shows the first 4; both portals agreed on all 7.

export const AMENITY_OPTIONS = [
  { value: 'FREE_WIFI', label: 'Free WiFi' },
  { value: 'KITCHEN', label: 'Kitchen' },
  { value: 'WASHING_MACHINE', label: 'Washing machine' },
  { value: 'PETS_ALLOWED', label: 'Pets allowed' },
  { value: 'PRIVATE_BATHROOM', label: 'Private bathroom' },
  { value: 'AIR_CONDITIONING', label: 'Air conditioning' },
  { value: 'DISABLED_FACILITIES', label: 'Disabled facilities' },
]

// 'FREE_WIFI' → "Free WiFi". Team 11 may add codes later, so an unknown one is shown as it is.
export const amenityLabel = (code) => AMENITY_OPTIONS.find((option) => option.value === code)?.label ?? code
