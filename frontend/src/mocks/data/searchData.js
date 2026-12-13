// Mock data for card #45 (search), shaped like the API contract (§4: GET /search and GET /cities).
// The first six providers are the ones on the wireframe's search screen; the rest fill Ho Chi Minh City up to
// 24, so a search there has a second page. Hanoi, Viet Tri City and Brisbane have none: the empty state.

// Small coloured square with the provider's initials, as a data URI: the mock needs no image files or network.
const logo = (initials, color) =>
  `data:image/svg+xml;utf8,${encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" width="320" height="200"><rect width="320" height="200" fill="${color}"/>` +
      `<text x="160" y="118" font-family="sans-serif" font-size="64" font-weight="700" text-anchor="middle" fill="white">${initials}</text></svg>`,
  )}`

const FOUR_AMENITIES = ['FREE_WIFI', 'KITCHEN', 'WASHING_MACHINE', 'PETS_ALLOWED']
const aud = (dollars) => ({ amount: dollars * 100, currency: 'AUD'}) // minor units: cents
const vnd = (dong) => ({ amount: dong, currency: 'VND'}) // minor units: whole dong

export const MOCK_CITIES = [
  { cityId: 'VN-HCM', name: 'Ho Chi Minh City', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-VTR', name: 'Viet Tri City', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-HAN', name: 'Hanoi', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' }, 
  { cityId: 'AU-SYD', name: 'Sydney', countryCode: 'AU', timeZone: 'Australia/Sydney' },
  { cityId: 'AU-MEL', name: 'Melbourne', countryCode: 'AU', timeZone: 'Australia/Melbourne' },
  { cityId: 'AU-BNE', name: 'Brisbane', countryCode: 'AU', timeZone: 'Australia/Brisbane' }, 
]

const WIREFRAME_PROVIDERS = [
  {
    providerId: 'mock-harborview-hostel', name: 'Harborview Hostel', logoUrl: logo('HH', '#475569'),
    type: 'MOTEL_HOSTEL', overallRating: 4.6, cityId: 'AU-SYD',
    amenities: FOUR_AMENITIES, roomTypes: ['SINGLE_TWIN', 'DOUBLE'],
    roomSummaries: [
      { roomId: 'mock-hv-twin', roomType: 'SINGLE_TWIN', quantityAvailable: 5, pricePerNight: aud(120) },
      { roomId: 'mock-hv-double', roomType: 'DOUBLE', quantityAvailable: 2, pricePerNight: aud(189) },
    ],
  },
  {
    providerId: 'mock-saigon-river-boutique', name: 'Saigon River Boutique', logoUrl: logo('SR', '#0f766e'),
    type: 'HOTEL', overallRating: 4.5, cityId: 'VN-HCM',
    amenities: ['FREE_WIFI', 'KITCHEN'], roomTypes: ['SINGLE_TWIN', 'DOUBLE'],
    roomSummaries: [
      { roomId: 'mock-sr-twin', roomType: 'SINGLE_TWIN', quantityAvailable: 3, pricePerNight: vnd(1800000) },
      { roomId: 'mock-sr-double', roomType: 'DOUBLE', quantityAvailable: 4, pricePerNight: vnd(2400000) },
    ],
  },
  {
    providerId: 'mock-yarra-laneway-inn', name: 'Yarra Laneway Inn', logoUrl: logo('YL', '#b45309'),
    type: 'HOTEL', overallRating: 4.4, cityId: 'AU-MEL',
    amenities: ['FREE_WIFI', 'WASHING_MACHINE'], roomTypes: ['DOUBLE'],
    roomSummaries: [{ roomId: 'mock-yl-double', roomType: 'DOUBLE', quantityAvailable: 6, pricePerNight: aud(189) }],
  },
  {
    providerId: 'mock-ben-thanh-guesthouse', name: 'Ben Thanh Guesthouse', logoUrl: logo('BT', '#be123c'),
    type: 'HOMESTAY', overallRating: 4.8, cityId: 'VN-HCM',
    amenities: ['FREE_WIFI', 'KITCHEN', 'PETS_ALLOWED'], roomTypes: ['BUNK', 'SINGLE_TWIN'],
    roomSummaries: [
      { roomId: 'mock-bt-bunk', roomType: 'BUNK', quantityAvailable: 8, pricePerNight: vnd(950000) },
      { roomId: 'mock-bt-twin', roomType: 'SINGLE_TWIN', quantityAvailable: 2, pricePerNight: vnd(1300000) },
    ],
  },
  {
    providerId: 'mock-bondi-coast-suites', name: 'Bondi Coast Suites', logoUrl: logo('BC', '#1d4ed8'),
    type: 'RESORT', overallRating: 4.5, cityId: 'AU-SYD',
    amenities: ['FREE_WIFI', 'KITCHEN', 'WASHING_MACHINE'], roomTypes: ['DOUBLE'],
    roomSummaries: [{ roomId: 'mock-bc-double', roomType: 'DOUBLE', quantityAvailable: 3, pricePerNight: aud(245) }],
  },
  {
    providerId: 'mock-fitzroy-courtyard-lodge', name: 'Fitzroy Courtyard Lodge', logoUrl: logo('FC', '#6d28d9'),
    type: 'MOTEL_HOSTEL', overallRating: 4.3, cityId: 'AU-MEL',
    amenities: ['FREE_WIFI', 'PETS_ALLOWED'], roomTypes: ['BUNK', 'SINGLE_TWIN'],
    roomSummaries: [
      { roomId: 'mock-fc-bunk', roomType: 'BUNK', quantityAvailable: 10, pricePerNight: aud(155) },
      { roomId: 'mock-fc-twin', roomType: 'SINGLE_TWIN', quantityAvailable: 4, pricePerNight: aud(210) },
    ],
  },
]

// "Saigon Stay 01" … "Saigon Stay 22": types, rooms and amenities rotate so every filter finds some of them.
const FILLER_TYPES = ['HOTEL', 'HOMESTAY', 'MOTEL_HOSTEL', 'RESORT']
const FILLER_ROOM_TYPES = ['DOUBLE', 'SINGLE_TWIN', 'BUNK']
const FILLER_PROVIDERS = Array.from({ length: 22 }, (_, index) => {
  const number = String(index + 1).padStart(2, '0')
  const roomType = FILLER_ROOM_TYPES[index % FILLER_ROOM_TYPES.length]
  return {
    providerId: `mock-saigon-stay-${number}`, name: `Saigon Stay ${number}`, logoUrl: logo(`S${index + 1}`, '#334155'),
    type: FILLER_TYPES[index % FILLER_TYPES.length],
    overallRating: index % 5 === 4 ? null : 4, // some have no ratings yet
    cityId: 'VN-HCM',
    amenities: [FOUR_AMENITIES[index % FOUR_AMENITIES.length]], roomTypes: [roomType],
    roomSummaries: [
      { roomId: `mock-ss-${number}`, roomType, quantityAvailable: 1 + (index % 5), pricePerNight: vnd(800000 + index * 50000) },
    ],
  }
})

// `cityId` is only for the mock's own filtering. The contract's response has no such field, so the handler removes it.
export const MOCK_PROVIDERS = [...WIREFRAME_PROVIDERS, ...FILLER_PROVIDERS]
