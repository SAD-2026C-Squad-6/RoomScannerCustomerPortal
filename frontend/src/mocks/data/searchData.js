// Mock data for card #45: the cities and the accommodation providers.
// Search, the provider page and the booking mocks all use this one list.
//
// HOW A PROVIDER IS WRITTEN
//   name, type   shown on the card. type: HOTEL | RESORT | MOTEL_HOSTEL | HOMESTAY
//   rooms        one line per room:
//     type       BUNK | SINGLE_TWIN | DOUBLE
//     left       how many of this room are free
//     price      per night, in the currency of the country: 120 = A$120, 1800000 = 1,800,000 ₫
//     amenities  the services of this room (a filter such as "Kitchen" looks at the room, not at the provider)
//     id         only when another mock or a test needs a fixed room id; otherwise it is made from the name
//   rating       null = no ratings yet. Otherwise:
//     overall, service, friendliness, room   average stars out of 5. Customers give "overall" on its own:
//                                            it is not the average of the other three
//     reviews    number of reviews
//
// toProvider() at the bottom turns each one into the shape the API sends (GET /search in the contract).
// Ho Chi Minh City has 24 providers, so a search there has two pages (20 + 4). Brisbane has none: the empty state.

export const MOCK_CITIES = [
  { cityId: 'VN-HCM', name: 'Ho Chi Minh City', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-VTR', name: 'Viet Tri City', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-HAN', name: 'Hanoi', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'AU-SYD', name: 'Sydney', countryCode: 'AU', timeZone: 'Australia/Sydney' },
  { cityId: 'AU-MEL', name: 'Melbourne', countryCode: 'AU', timeZone: 'Australia/Melbourne' },
  { cityId: 'AU-BNE', name: 'Brisbane', countryCode: 'AU', timeZone: 'Australia/Brisbane' },
]

export const ROOM_NAMES = { BUNK: 'Bunk Bed', SINGLE_TWIN: 'Single/Twin Bed', DOUBLE: 'Double Bed' }

const WIFI = 'FREE_WIFI'
const KITCHEN = 'KITCHEN'
const WASHER = 'WASHING_MACHINE'
const PETS = 'PETS_ALLOWED'
const BATHROOM = 'PRIVATE_BATHROOM'
const AIRCON = 'AIR_CONDITIONING'
const ACCESSIBLE = 'DISABLED_FACILITIES'

// The providers of each city.
const PROVIDERS = {
  // Ho Chi Minh City
  'VN-HCM': [
    {
      name: 'Saigon River Boutique', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 3, price: 1800000, amenities: [WIFI, BATHROOM, AIRCON] },
        { type: 'DOUBLE', left: 4, price: 2400000, amenities: [WIFI, KITCHEN, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.5, service: 4.4, friendliness: 4.5, room: 4.6, reviews: 69 },
    },
    {
      name: 'Ben Thanh Guesthouse', type: 'HOMESTAY',
      rooms: [
        { type: 'BUNK', left: 8, price: 950000, amenities: [WIFI, PETS, AIRCON] },
        { type: 'SINGLE_TWIN', left: 2, price: 1300000, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.8, service: 4.6, friendliness: 4.7, room: 4.7, reviews: 32 },
    },
    {
      name: 'Sheraton Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 3, price: 3200000, amenities: [WIFI, BATHROOM, AIRCON] },
        { type: 'DOUBLE', left: 3, price: 4480000, amenities: [WIFI, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.7, service: 4.9, friendliness: 4.8, room: 4.6, reviews: 170 },
    },
    {
      name: 'Henry Suites', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 1, price: 2100000, amenities: [WIFI, KITCHEN, WASHER, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.4, service: 4.4, friendliness: 4.3, room: 4.5, reviews: 96 },
    },
    {
      name: 'Pho Hue Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 5, price: 650000, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.6, service: 4.5, friendliness: 4.5, room: 4.6, reviews: 64 },
    },
    {
      name: 'Mai House', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 4, price: 780000, amenities: [WIFI, PETS, AIRCON] },
        { type: 'DOUBLE', left: 3, price: 1092000, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.9, service: 5.0, friendliness: 4.9, room: 5.0, reviews: 165 },
    },
    {
      name: 'Lotus Lane Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'DOUBLE', left: 2, price: 700000, amenities: [KITCHEN, WASHER, BATHROOM] },
      ],
      rating: { overall: 4.2, service: 4.4, friendliness: 4.4, room: 4.2, reviews: 175 },
    },
    {
      name: 'District One Backpackers', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 1, price: 220000, amenities: [WIFI, WASHER, AIRCON] },
      ],
      rating: { overall: 4.1, service: 4.3, friendliness: 4.0, room: 4.2, reviews: 180 },
    },
    {
      name: 'Dragonfruit Dorms', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 6, price: 180000, amenities: [KITCHEN, WASHER] },
      ],
      rating: null,
    },
    {
      name: 'Bach Dang Riverside Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 1650000, amenities: [WIFI, BATHROOM, AIRCON] },
        { type: 'DOUBLE', left: 1, price: 2310000, amenities: [WIFI, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.3, service: 4.1, friendliness: 4.3, room: 4.3, reviews: 37 },
    },
    {
      name: 'Opera View Hotel', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 5, price: 2600000, amenities: [WIFI, BATHROOM, AIRCON, ACCESSIBLE] },
      ],
      rating: { overall: 4.5, service: 4.4, friendliness: 4.4, room: 4.5, reviews: 64 },
    },
    {
      name: 'Thao Dien Garden Resort', type: 'RESORT',
      rooms: [
        { type: 'DOUBLE', left: 6, price: 3900000, amenities: [WIFI, KITCHEN, PETS, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.8, service: 4.9, friendliness: 5.0, room: 4.7, reviews: 143 },
    },
    {
      name: 'Can Gio Mangrove Resort', type: 'RESORT',
      rooms: [
        { type: 'SINGLE_TWIN', left: 6, price: 2800000, amenities: [WIFI, PETS, BATHROOM, AIRCON] },
        { type: 'DOUBLE', left: 5, price: 3920000, amenities: [WIFI, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.1, service: 4.2, friendliness: 4.3, room: 4.0, reviews: 143 },
    },
    {
      name: 'Saigon Pearl Residence', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 5, price: 2300000, amenities: [WIFI, KITCHEN, WASHER, BATHROOM, AIRCON, ACCESSIBLE] },
      ],
      rating: { overall: 4.6, service: 4.6, friendliness: 4.7, room: 4.6, reviews: 106 },
    },
    {
      name: 'Cholon Heritage Inn', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 900000, amenities: [WIFI, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.3, service: 4.5, friendliness: 4.5, room: 4.3, reviews: 175 },
    },
    {
      name: 'Tan Dinh Pink House', type: 'HOMESTAY',
      rooms: [
        { type: 'DOUBLE', left: 2, price: 850000, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.7, service: 4.9, friendliness: 4.9, room: 4.7, reviews: 175 },
    },
    {
      name: 'Banana Leaf Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 3, price: 480000, amenities: [PETS] },
      ],
      rating: null,
    },
    {
      name: 'Phu My Hung Apartments', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 5, price: 1750000, amenities: [WIFI, KITCHEN, WASHER, PETS, BATHROOM, AIRCON, ACCESSIBLE] },
      ],
      rating: { overall: 4.4, service: 4.4, friendliness: 4.5, room: 4.4, reviews: 106 },
    },
    {
      name: 'Turtle Lake Hostel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 1, price: 240000, amenities: [WIFI] },
        { type: 'SINGLE_TWIN', left: 5, price: 336000, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.5, service: 4.6, friendliness: 4.6, room: 4.6, reviews: 138 },
    },
    {
      name: 'Airport Express Motel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 4, price: 590000, amenities: [WIFI, AIRCON] },
        { type: 'DOUBLE', left: 4, price: 826000, amenities: [WIFI] },
      ],
      rating: { overall: 3.6, service: 3.5, friendliness: 3.6, room: 3.7, reviews: 69 },
    },
    {
      name: 'Orchid Alley Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 4, price: 560000, amenities: [WIFI] },
      ],
      rating: { overall: 4.5, service: 4.4, friendliness: 4.5, room: 4.6, reviews: 3 },
    },
    {
      name: 'Cu Chi Countryside Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'BUNK', left: 4, price: 350000, amenities: [PETS, AIRCON] },
        { type: 'DOUBLE', left: 2, price: 490000, amenities: [KITCHEN, BATHROOM] },
      ],
      rating: { overall: 4.7, service: 4.7, friendliness: 4.9, room: 4.8, reviews: 4 },
    },
    {
      name: 'Landmark Sky Hotel', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 1, price: 4200000, amenities: [WIFI, KITCHEN, WASHER, BATHROOM, AIRCON, ACCESSIBLE] },
      ],
      rating: { overall: 4.9, service: 5.0, friendliness: 5.0, room: 5.0, reviews: 138 },
    },
    {
      name: 'Nha Be Garden Motel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'DOUBLE', left: 2, price: 430000, amenities: [PETS, BATHROOM, AIRCON] },
      ],
      rating: { overall: 3.7, service: 3.9, friendliness: 3.9, room: 3.7, reviews: 2 },
    },
  ],

  // Viet Tri City
  'VN-VTR': [
    {
      name: 'Hung Temple Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 6, price: 750000, amenities: [WIFI, BATHROOM, AIRCON] },
        { type: 'DOUBLE', left: 2, price: 1050000, amenities: [WIFI, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.3, service: 4.3, friendliness: 4.3, room: 4.2, reviews: 101 },
    },
  ],

  // Hanoi
  'VN-HAN': [
    {
      name: 'Old Quarter Lantern Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 1200000, amenities: [WIFI, BATHROOM, AIRCON] },
        { type: 'DOUBLE', left: 1, price: 1680000, amenities: [WIFI, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.5, service: 4.3, friendliness: 4.5, room: 4.5, reviews: 37 },
    },
    {
      name: 'Train Street Hostel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 2, price: 200000, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.2, service: 4.4, friendliness: 4.4, room: 4.2, reviews: 175 },
    },
    {
      name: 'Egg Coffee Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 510000, amenities: [WIFI, AIRCON] },
      ],
      rating: null,
    },
  ],

  // Sydney
  'AU-SYD': [
    {
      name: 'Harborview Hostel', type: 'MOTEL_HOSTEL',
      rooms: [
        { id: 'mock-hv-twin', type: 'SINGLE_TWIN', left: 5, price: 120, amenities: [WIFI, WASHER, PETS] },
        { type: 'DOUBLE', left: 2, price: 189, amenities: [WIFI, KITCHEN, WASHER] },
      ],
      rating: { overall: 4.6, service: 4.5, friendliness: 4.8, room: 4.4, reviews: 128 },
    },
    {
      name: 'Bondi Coast Suites', type: 'RESORT',
      rooms: [
        { id: 'mock-bc-double', type: 'DOUBLE', left: 3, price: 245, amenities: [WIFI, KITCHEN, WASHER] },
      ],
      rating: { overall: 4.5, service: 4.6, friendliness: 4.6, room: 4.6, reviews: 138 },
    },
    {
      name: 'Circular Quay Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 310, amenities: [WIFI, BATHROOM, AIRCON] },
        { type: 'DOUBLE', left: 3, price: 434, amenities: [WIFI, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.6, service: 4.8, friendliness: 4.8, room: 4.6, reviews: 175 },
    },
    {
      name: 'Manly Surf Hostel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 6, price: 48, amenities: [WIFI, WASHER] },
        { type: 'SINGLE_TWIN', left: 2, price: 67, amenities: [WIFI, KITCHEN, WASHER] },
      ],
      rating: { overall: 4.3, service: 4.3, friendliness: 4.3, room: 4.2, reviews: 101 },
    },
  ],

  // Melbourne
  'AU-MEL': [
    {
      name: 'Yarra Laneway Inn', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 6, price: 189, amenities: [WIFI, WASHER, BATHROOM, AIRCON] },
      ],
      rating: { overall: 4.4, service: 4.4, friendliness: 4.4, room: 4.3, reviews: 101 },
    },
    {
      name: 'Fitzroy Courtyard Lodge', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 10, price: 155, amenities: [WIFI, PETS] },
        { type: 'SINGLE_TWIN', left: 4, price: 210, amenities: [WIFI] },
      ],
      rating: { overall: 4.3, service: 4.4, friendliness: 4.5, room: 4.2, reviews: 143 },
    },
    {
      name: 'Carlton Garden Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 6, price: 125, amenities: [WIFI, AIRCON] },
        { type: 'DOUBLE', left: 5, price: 175, amenities: [WIFI, KITCHEN, BATHROOM] },
      ],
      rating: { overall: 4.8, service: 4.9, friendliness: 5.0, room: 4.7, reviews: 143 },
    },
  ],
}

// Small square with the provider's initials, as a data URI: the mock needs no image files or network.
function logo(name) {
  const initials = name.split(' ').slice(0, 2).map((word) => word[0]).join('')
  const svg =
    '<svg xmlns="http://www.w3.org/2000/svg" width="320" height="200"><rect width="320" height="200" fill="#334155"/>' +
    `<text x="160" y="118" font-family="sans-serif" font-size="64" font-weight="700" text-anchor="middle" fill="white">${initials}</text></svg>`
  return `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`
}

// The API sends money in the smallest unit: cents for AUD, whole dong for VND.
const toMoney = (cityId, price) =>
  cityId.startsWith('AU') ? { amount: price * 100, currency: 'AUD' } : { amount: price, currency: 'VND' }

// One entry of the list above → the provider as the API sends it.
function toProvider(cityId, { name, type, rooms, rating }) {
  const providerId = `mock-${name.toLowerCase().replaceAll(' ', '-')}`
  return {
    providerId,
    name,
    logoUrl: logo(name),
    type,
    overallRating: rating?.overall ?? null,
    amenities: [...new Set(rooms.flatMap((room) => room.amenities))], // every service that at least one room has
    roomTypes: rooms.map((room) => room.type),
    roomSummaries: rooms.map((room, index) => ({
      roomId: room.id ?? `${providerId}-${index + 1}`,
      roomType: room.type,
      quantityAvailable: room.left,
      pricePerNight: toMoney(cityId, room.price),
      amenities: room.amenities, // only for the mocks, see below
    })),
    // Only for the mocks: GET /search has no city, rating or room amenities, so its handler removes them.
    cityId,
    rating,
  }
}

export const MOCK_PROVIDERS = Object.entries(PROVIDERS).flatMap(([cityId, providers]) =>
  providers.map((provider) => toProvider(cityId, provider)),
)
