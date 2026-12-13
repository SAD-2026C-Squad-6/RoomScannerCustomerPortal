// Search options in one place. The wireframe's labels and the contract's codes live here,
// so adding a room type or a service later is a one-line change that no component needs to know about.
// Codes follow the API contract (GET /search): roomType BUNK|SINGLE_TWIN|DOUBLE, services FREE_WIFI|KITCHEN|…

export const ROOM_TYPE_OPTIONS = [
  { value: 'BUNK', label: 'Bunk Bed' },
  { value: 'SINGLE_TWIN', label: 'Single/Twin Bed' },
  { value: 'DOUBLE', label: 'Double Bed' },
]

export const SERVICE_OPTIONS = [
  { value: 'FREE_WIFI', label: 'Free WiFi' },
  { value: 'KITCHEN', label: 'Kitchen' },
  { value: 'WASHING_MACHINE', label: 'Washing machine' },
  { value: 'PETS_ALLOWED', label: 'Pets allowed' },
]

// Filter groups shown in the sidebar. `key` is the field name inside `filters`.
// To add a group (e.g. provider type), add it here and to EMPTY_FILTERS: the sidebar renders it by itself.
export const FILTER_GROUPS = [
  { key: 'roomTypes', title: 'Room type', options: ROOM_TYPE_OPTIONS },
  { key: 'services', title: 'Service', options: SERVICE_OPTIONS },
]

// We only operate in Vietnam and Australia.
export const COUNTRY_NAMES = { VN: 'Vietnam', AU: 'Australia' }
export const SUPPORTED_COUNTRY_CODES = Object.keys(COUNTRY_NAMES)

export const EMPTY_FILTERS = { roomTypes: [], services: [] }
export const DEFAULT_CITY_ID = 'VN-HCM' // the wireframe opens on Ho Chi Minh City
export const DEFAULT_CRITERIA = { cityId: DEFAULT_CITY_ID, term: '', ...EMPTY_FILTERS }
