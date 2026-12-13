// Mock data for card #45 (search), shaped like the API contract (§4: GET /search and GET /cities).
// The first six providers are the ones on the wireframe's search screen; the booking mocks use their ids.
// Ho Chi Minh City has 44 providers, so a search there has three pages. Brisbane has none: the empty state.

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

const WIFI = 'FREE_WIFI'
const KITCHEN = 'KITCHEN'
const WASHER = 'WASHING_MACHINE'
const PETS = 'PETS_ALLOWED'

// One line per provider: name, type, rating (null = no ratings yet), room types, amenities, price of its cheapest room.
const MORE_PROVIDERS = {
  'VN-HCM': [
    ['Sheraton Hotel', 'HOTEL', 4.7, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 3200000],
    ['Henry Suites', 'HOTEL', 4.4, ['DOUBLE'], [WIFI, KITCHEN, WASHER], 2100000],
    ['Pho Hue Homestay', 'HOMESTAY', 4.6, ['SINGLE_TWIN'], [WIFI, KITCHEN], 650000],
    ['Mai House', 'HOMESTAY', 4.9, ['SINGLE_TWIN', 'DOUBLE'], [WIFI, KITCHEN, PETS], 780000],
    ['Lotus Lane Homestay', 'HOMESTAY', 4.2, ['DOUBLE'], [KITCHEN, WASHER], 700000],
    ['District One Backpackers', 'MOTEL_HOSTEL', 4.1, ['BUNK'], [WIFI, WASHER], 220000],
    ['Pham Ngu Lao Hostel', 'MOTEL_HOSTEL', 3.8, ['BUNK', 'SINGLE_TWIN'], [WIFI], 190000],
    ['Dragonfruit Dorms', 'MOTEL_HOSTEL', null, ['BUNK'], [KITCHEN, WASHER], 180000],
    ['Bach Dang Riverside Hotel', 'HOTEL', 4.3, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 1650000],
    ['Opera View Hotel', 'HOTEL', 4.5, ['DOUBLE'], [WIFI], 2600000],
    ['Nguyen Hue Central Hotel', 'HOTEL', 4.0, ['SINGLE_TWIN', 'DOUBLE'], [WIFI, WASHER], 1400000],
    ['Le Loi Boutique Hotel', 'HOTEL', 4.2, ['DOUBLE'], [WIFI], 1250000],
    ['Thao Dien Garden Resort', 'RESORT', 4.8, ['DOUBLE'], [WIFI, KITCHEN, PETS], 3900000],
    ['Can Gio Mangrove Resort', 'RESORT', 4.1, ['SINGLE_TWIN', 'DOUBLE'], [WIFI, PETS], 2800000],
    ['Saigon Pearl Residence', 'HOTEL', 4.6, ['DOUBLE'], [WIFI, KITCHEN, WASHER], 2300000],
    ['Cholon Heritage Inn', 'HOTEL', 4.3, ['SINGLE_TWIN'], [WIFI], 900000],
    ['Binh Tay Market Inn', 'MOTEL_HOSTEL', 3.9, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 520000],
    ['Tan Dinh Pink House', 'HOMESTAY', 4.7, ['DOUBLE'], [WIFI, KITCHEN], 850000],
    ['Banana Leaf Homestay', 'HOMESTAY', null, ['SINGLE_TWIN'], [PETS], 480000],
    ['Phu My Hung Apartments', 'HOTEL', 4.4, ['DOUBLE'], [WIFI, KITCHEN, WASHER, PETS], 1750000],
    ['Crescent Lake Hotel', 'HOTEL', 4.2, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 1550000],
    ['Turtle Lake Hostel', 'MOTEL_HOSTEL', 4.5, ['BUNK', 'SINGLE_TWIN'], [WIFI, KITCHEN], 240000],
    ['Cafe Corner Hostel', 'MOTEL_HOSTEL', 4.0, ['BUNK'], [WIFI], 210000],
    ['Airport Express Motel', 'MOTEL_HOSTEL', 3.6, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 590000],
    ['Tan Binh Transit Hotel', 'HOTEL', 3.9, ['SINGLE_TWIN'], [WIFI], 820000],
    ['Jade Emperor Hotel', 'HOTEL', 4.1, ['DOUBLE'], [WIFI], 1350000],
    ['Rooftop Saigon Hotel', 'HOTEL', 4.6, ['DOUBLE'], [WIFI], 1950000],
    ['Bamboo Courtyard Homestay', 'HOMESTAY', 4.8, ['SINGLE_TWIN', 'DOUBLE'], [WIFI, KITCHEN, WASHER], 760000],
    ['Ba Son Harbour Hotel', 'HOTEL', 4.5, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 2450000],
    ['Silk Road Suites', 'HOTEL', null, ['DOUBLE'], [WIFI, KITCHEN], 1850000],
    ['Little Tokyo Capsule Hostel', 'MOTEL_HOSTEL', 4.3, ['BUNK'], [WIFI, WASHER], 320000],
    ['Go Vap Family House', 'HOMESTAY', 4.4, ['DOUBLE'], [KITCHEN, WASHER, PETS], 540000],
    ['Van Thanh Park Resort', 'RESORT', 4.2, ['DOUBLE'], [WIFI], 2700000],
    ['Starlight Riverside Resort', 'RESORT', 4.6, ['SINGLE_TWIN', 'DOUBLE'], [WIFI, PETS], 3400000],
    ['Independence Hotel', 'HOTEL', 4.0, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 1600000],
    ['Orchid Alley Homestay', 'HOMESTAY', 4.5, ['SINGLE_TWIN'], [WIFI], 560000],
    ['Cu Chi Countryside Homestay', 'HOMESTAY', 4.7, ['BUNK', 'DOUBLE'], [KITCHEN, PETS], 350000],
    ['Landmark Sky Hotel', 'HOTEL', 4.9, ['DOUBLE'], [WIFI, KITCHEN, WASHER], 4200000],
    ['Old Post Office Inn', 'HOTEL', 4.1, ['SINGLE_TWIN'], [WIFI], 1100000],
    ['Tet Blossom Hotel', 'HOTEL', 4.3, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 1300000],
    ['Nha Be Garden Motel', 'MOTEL_HOSTEL', 3.7, ['DOUBLE'], [PETS], 430000],
    ['Vespa Hostel', 'MOTEL_HOSTEL', 4.4, ['BUNK', 'SINGLE_TWIN'], [WIFI, WASHER], 260000],
  ],
  'VN-HAN': [
    ['Old Quarter Lantern Hotel', 'HOTEL', 4.5, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 1200000],
    ['Hoan Kiem Lakeside Hotel', 'HOTEL', 4.7, ['DOUBLE'], [WIFI, WASHER], 2200000],
    ['Train Street Hostel', 'MOTEL_HOSTEL', 4.2, ['BUNK'], [WIFI, KITCHEN], 200000],
    ['West Lake Homestay', 'HOMESTAY', 4.6, ['SINGLE_TWIN', 'DOUBLE'], [WIFI, KITCHEN, PETS], 690000],
    ['Egg Coffee Homestay', 'HOMESTAY', null, ['SINGLE_TWIN'], [WIFI], 510000],
    ['Ba Vi Mountain Resort', 'RESORT', 4.4, ['DOUBLE'], [WIFI, PETS], 2900000],
  ],
  'VN-VTR': [
    ['Hung Temple Hotel', 'HOTEL', 4.3, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 750000],
    ['Red River Homestay', 'HOMESTAY', 4.5, ['SINGLE_TWIN'], [WIFI, KITCHEN], 450000],
    ['Phu Tho Tea Hill Resort', 'RESORT', null, ['DOUBLE'], [WIFI, PETS], 1900000],
  ],
  'AU-SYD': [
    ['Circular Quay Hotel', 'HOTEL', 4.6, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 310],
    ['Manly Surf Hostel', 'MOTEL_HOSTEL', 4.3, ['BUNK', 'SINGLE_TWIN'], [WIFI, KITCHEN, WASHER], 48],
    ['Newtown Terrace Homestay', 'HOMESTAY', 4.7, ['DOUBLE'], [WIFI, KITCHEN, PETS], 135],
    ['Blue Mountains Gateway Resort', 'RESORT', 4.5, ['DOUBLE'], [WIFI], 360],
    ['Central Station Motel', 'MOTEL_HOSTEL', null, ['SINGLE_TWIN'], [WIFI], 110],
  ],
  'AU-MEL': [
    ['Flinders Street Hotel', 'HOTEL', 4.4, ['SINGLE_TWIN', 'DOUBLE'], [WIFI], 230],
    ['St Kilda Beach Hostel', 'MOTEL_HOSTEL', 4.1, ['BUNK'], [WIFI, KITCHEN, WASHER], 42],
    ['Carlton Garden Homestay', 'HOMESTAY', 4.8, ['SINGLE_TWIN', 'DOUBLE'], [WIFI, KITCHEN], 125],
    ['Yarra Valley Resort', 'RESORT', 4.6, ['DOUBLE'], [WIFI, PETS], 390],
  ],
}

// The first room type is the cheapest; each next one costs 40% more.
function toProvider(cityId, [name, type, overallRating, roomTypes, amenities, price]) {
  const slug = name.toLowerCase().replaceAll(' ', '-')
  const money = cityId.startsWith('VN') ? vnd : aud
  return {
    providerId: `mock-${slug}`, name, logoUrl: logo(name[0], '#334155'), type, overallRating, cityId, amenities, roomTypes,
    roomSummaries: roomTypes.map((roomType, index) => ({
      roomId: `mock-${slug}-${index + 1}`, roomType, quantityAvailable: 1 + (name.length % 6), pricePerNight: money(Math.round(price * (1 + 0.4 * index))),
    })),
  }
}

// `cityId` is only for the mock's own filtering. The contract's response has no such field, so the handler removes it.
export const MOCK_PROVIDERS = [
  ...WIREFRAME_PROVIDERS,
  ...Object.entries(MORE_PROVIDERS).flatMap(([cityId, rows]) => rows.map((row) => toProvider(cityId, row))),
]
