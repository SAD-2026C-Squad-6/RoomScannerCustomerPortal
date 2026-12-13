// Search options in one place. The wireframe's labels and the contract's codes live here,
// so adding a room type or a service later is a one-line change that no component needs to know about.
// The codes are the ones fixed with Team 11 (External contract §4, squad meeting 11 Dec).

export const PROVIDER_TYPE_OPTIONS = [
  { value: 'RESORT', label: 'Resort' },
  { value: 'HOTEL', label: 'Hotel' },
  { value: 'MOTEL_HOSTEL', label: 'Motel/Hostel' },
  { value: 'HOMESTAY', label: 'Homestay' },
]

export const ROOM_TYPE_OPTIONS = [
  { value: 'BUNK', label: 'Bunk Bed' },
  { value: 'SINGLE_TWIN', label: 'Single/Twin Bed' },
  { value: 'DOUBLE', label: 'Double Bed' },
]

// The wireframe shows the first 4. Both portals agreed on all 7 (squad meeting 11 Dec).
export const AMENITY_OPTIONS = [
  { value: 'FREE_WIFI', label: 'Free WiFi' },
  { value: 'KITCHEN', label: 'Kitchen' },
  { value: 'WASHING_MACHINE', label: 'Washing machine' },
  { value: 'PETS_ALLOWED', label: 'Pets allowed' },
  { value: 'PRIVATE_BATHROOM', label: 'Private bathroom' },
  { value: 'AIR_CONDITIONING', label: 'Air conditioning' },
  { value: 'DISABLED_FACILITIES', label: 'Disabled facilities' },
]

// Filter groups shown in the sidebar. `key` is the field name inside `filters`.
// To add a group, add it here and to EMPTY_FILTERS: the sidebar renders it by itself.
export const FILTER_GROUPS = [
  { key: 'providerTypes', title: 'Provider type', options: PROVIDER_TYPE_OPTIONS },
  { key: 'roomTypes', title: 'Room type', options: ROOM_TYPE_OPTIONS },
  { key: 'amenities', title: 'Service', options: AMENITY_OPTIONS },
]

// We only operate in Vietnam and Australia.
export const COUNTRY_NAMES = { VN: 'Vietnam', AU: 'Australia' }
export const SUPPORTED_COUNTRY_CODES = Object.keys(COUNTRY_NAMES)

export const EMPTY_FILTERS = { providerTypes: [], roomTypes: [], amenities: [] }
export const MAX_NIGHTS = 30 // longest stay a search accepts (contract)
export const DEFAULT_CITY_ID = 'VN-HCM' // the wireframe opens on Ho Chi Minh City
