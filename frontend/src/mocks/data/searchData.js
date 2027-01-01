// Mock data for card #45: the cities and the accommodation providers.
// Search, the provider page and the booking mocks all use this one list.
//
// HOW A PROVIDER IS WRITTEN
//   name, type   shown on the card. type: HOTEL | RESORT | MOTEL_HOSTEL | HOMESTAY
//   rooms        one line per room:
//     type       BUNK | SINGLE_TWIN | DOUBLE
//     left       how many of this room are free
//     price      per night in US dollars: 78 = $78, 82.5 = $82.50
//     amenities  the services of this room (a filter such as "Kitchen" looks at the room, not at the provider)
//     id         only when another mock or a test needs a fixed room id; otherwise it is made from the name
//   rating       null = no ratings yet. Otherwise:
//     overall, service, friendliness, room   average stars out of 5. Customers give "overall" on its own:
//                                            it is not the average of the other three
//     reviews    number of reviews
//
// toProvider() at the bottom turns each one into the shape the API sends (GET /search in the contract).
// Ho Chi Minh City has 24 providers, so a search there has two pages (20 + 4). A city without providers
// below, such as Brisbane, shows the empty state. The city list is the same 20 cities as the backend's.

export const MOCK_CITIES = [
  { cityId: 'VN-HCM', name: 'Ho Chi Minh City', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-VTR', name: 'Viet Tri', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-HAN', name: 'Hanoi', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'AU-SYD', name: 'Sydney', countryCode: 'AU', timeZone: 'Australia/Sydney' },
  { cityId: 'AU-MEL', name: 'Melbourne', countryCode: 'AU', timeZone: 'Australia/Melbourne' },
  { cityId: 'AU-BNE', name: 'Brisbane', countryCode: 'AU', timeZone: 'Australia/Brisbane' },
  { cityId: 'VN-DAD', name: 'Da Nang', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-HOI', name: 'Hoi An', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-HUE', name: 'Hue', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-NHA', name: 'Nha Trang', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-HLG', name: 'Ha Long', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-DLI', name: 'Da Lat', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'VN-PQC', name: 'Phu Quoc', countryCode: 'VN', timeZone: 'Asia/Ho_Chi_Minh' },
  { cityId: 'AU-OOL', name: 'Gold Coast', countryCode: 'AU', timeZone: 'Australia/Brisbane' },
  { cityId: 'AU-CNS', name: 'Cairns', countryCode: 'AU', timeZone: 'Australia/Brisbane' },
  { cityId: 'AU-PER', name: 'Perth', countryCode: 'AU', timeZone: 'Australia/Perth' },
  { cityId: 'AU-ADL', name: 'Adelaide', countryCode: 'AU', timeZone: 'Australia/Adelaide' },
  { cityId: 'AU-CBR', name: 'Canberra', countryCode: 'AU', timeZone: 'Australia/Sydney' },
  { cityId: 'AU-HBA', name: 'Hobart', countryCode: 'AU', timeZone: 'Australia/Hobart' },
  { cityId: 'AU-DRW', name: 'Darwin', countryCode: 'AU', timeZone: 'Australia/Darwin' },
]

export const ROOM_NAMES = { BUNK: 'Bunk Bed', SINGLE_TWIN: 'Single/Twin Bed', DOUBLE: 'Double Bed' }

const WIFI = 'FREE_WIFI'
const KITCHEN = 'KITCHEN'
const WASHER = 'WASHING_MACHINE'
const PETS = 'PETS_ALLOWED'

// The providers of each city.
const PROVIDERS = {
  // Ho Chi Minh City
  'VN-HCM': [
    {
      name: 'Saigon River Boutique', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 3, price: 70, amenities: [WIFI] },
        { type: 'DOUBLE', left: 4, price: 93, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.5, service: 4.4, friendliness: 4.5, room: 4.6, reviews: 69 },
    },
    {
      name: 'Ben Thanh Guesthouse', type: 'HOMESTAY',
      rooms: [
        { type: 'BUNK', left: 8, price: 37, amenities: [WIFI, PETS] },
        { type: 'SINGLE_TWIN', left: 2, price: 51, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.8, service: 4.6, friendliness: 4.7, room: 4.7, reviews: 32 },
    },
    {
      name: 'Sheraton Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 3, price: 125, amenities: [WIFI] },
        { type: 'DOUBLE', left: 3, price: 174, amenities: [WIFI] },
      ],
      rating: { overall: 4.7, service: 4.9, friendliness: 4.8, room: 4.6, reviews: 170 },
    },
    {
      name: 'Henry Suites', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 1, price: 82.5, amenities: [WIFI, KITCHEN, WASHER] },
      ],
      rating: { overall: 4.4, service: 4.4, friendliness: 4.3, room: 4.5, reviews: 96 },
    },
    {
      name: 'Pho Hue Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 5, price: 25, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.6, service: 4.5, friendliness: 4.5, room: 4.6, reviews: 64 },
    },
    {
      name: 'Mai House', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 4, price: 30, amenities: [WIFI, PETS] },
        { type: 'DOUBLE', left: 3, price: 42, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.9, service: 5.0, friendliness: 4.9, room: 5.0, reviews: 165 },
    },
    {
      name: 'Lotus Lane Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'DOUBLE', left: 2, price: 27, amenities: [KITCHEN, WASHER] },
      ],
      rating: { overall: 4.2, service: 4.4, friendliness: 4.4, room: 4.2, reviews: 175 },
    },
    {
      name: 'District One Backpackers', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 1, price: 9, amenities: [WIFI, WASHER] },
      ],
      rating: { overall: 4.1, service: 4.3, friendliness: 4.0, room: 4.2, reviews: 180 },
    },
    {
      name: 'Dragonfruit Dorms', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 6, price: 7, amenities: [KITCHEN, WASHER] },
      ],
      rating: null,
    },
    {
      name: 'Bach Dang Riverside Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 64, amenities: [WIFI] },
        { type: 'DOUBLE', left: 1, price: 90, amenities: [WIFI] },
      ],
      rating: { overall: 4.3, service: 4.1, friendliness: 4.3, room: 4.3, reviews: 37 },
    },
    {
      name: 'Opera View Hotel', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 5, price: 101, amenities: [WIFI] },
      ],
      rating: { overall: 4.5, service: 4.4, friendliness: 4.4, room: 4.5, reviews: 64 },
    },
    {
      name: 'Thao Dien Garden Resort', type: 'RESORT',
      rooms: [
        { type: 'DOUBLE', left: 6, price: 152, amenities: [WIFI, KITCHEN, PETS] },
      ],
      rating: { overall: 4.8, service: 4.9, friendliness: 5.0, room: 4.7, reviews: 143 },
    },
    {
      name: 'Can Gio Mangrove Resort', type: 'RESORT',
      rooms: [
        { type: 'SINGLE_TWIN', left: 6, price: 109, amenities: [WIFI, PETS] },
        { type: 'DOUBLE', left: 5, price: 153, amenities: [WIFI] },
      ],
      rating: { overall: 4.1, service: 4.2, friendliness: 4.3, room: 4.0, reviews: 143 },
    },
    {
      name: 'Saigon Pearl Residence', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 5, price: 89, amenities: [WIFI, KITCHEN, WASHER] },
      ],
      rating: { overall: 4.6, service: 4.6, friendliness: 4.7, room: 4.6, reviews: 106 },
    },
    {
      name: 'Cholon Heritage Inn', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 35, amenities: [WIFI] },
      ],
      rating: { overall: 4.3, service: 4.5, friendliness: 4.5, room: 4.3, reviews: 175 },
    },
    {
      name: 'Tan Dinh Pink House', type: 'HOMESTAY',
      rooms: [
        { type: 'DOUBLE', left: 2, price: 33, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.7, service: 4.9, friendliness: 4.9, room: 4.7, reviews: 175 },
    },
    {
      name: 'Banana Leaf Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 3, price: 19, amenities: [PETS] },
      ],
      rating: null,
    },
    {
      name: 'Phu My Hung Apartments', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 5, price: 68, amenities: [WIFI, KITCHEN, WASHER, PETS] },
      ],
      rating: { overall: 4.4, service: 4.4, friendliness: 4.5, room: 4.4, reviews: 106 },
    },
    {
      name: 'Turtle Lake Hostel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 1, price: 9, amenities: [WIFI] },
        { type: 'SINGLE_TWIN', left: 5, price: 13, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.5, service: 4.6, friendliness: 4.6, room: 4.6, reviews: 138 },
    },
    {
      name: 'Airport Express Motel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 4, price: 23, amenities: [WIFI] },
        { type: 'DOUBLE', left: 4, price: 32, amenities: [WIFI] },
      ],
      rating: { overall: 3.6, service: 3.5, friendliness: 3.6, room: 3.7, reviews: 69 },
    },
    {
      name: 'Orchid Alley Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 4, price: 22, amenities: [WIFI] },
      ],
      rating: { overall: 4.5, service: 4.4, friendliness: 4.5, room: 4.6, reviews: 3 },
    },
    {
      name: 'Cu Chi Countryside Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'BUNK', left: 4, price: 14, amenities: [PETS] },
        { type: 'DOUBLE', left: 2, price: 19, amenities: [KITCHEN] },
      ],
      rating: { overall: 4.7, service: 4.7, friendliness: 4.9, room: 4.8, reviews: 4 },
    },
    {
      name: 'Landmark Sky Hotel', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 1, price: 163, amenities: [WIFI, KITCHEN, WASHER] },
      ],
      rating: { overall: 4.9, service: 5.0, friendliness: 5.0, room: 5.0, reviews: 138 },
    },
    {
      name: 'Nha Be Garden Motel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'DOUBLE', left: 2, price: 17, amenities: [PETS] },
      ],
      rating: { overall: 3.7, service: 3.9, friendliness: 3.9, room: 3.7, reviews: 2 },
    },
  ],

  // Viet Tri
  'VN-VTR': [
    {
      name: 'Hung Temple Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 6, price: 29, amenities: [WIFI] },
        { type: 'DOUBLE', left: 2, price: 41, amenities: [WIFI] },
      ],
      rating: { overall: 4.3, service: 4.3, friendliness: 4.3, room: 4.2, reviews: 101 },
    },
  ],

  // Hanoi
  'VN-HAN': [
    {
      name: 'Old Quarter Lantern Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 47, amenities: [WIFI] },
        { type: 'DOUBLE', left: 1, price: 65, amenities: [WIFI] },
      ],
      rating: { overall: 4.5, service: 4.3, friendliness: 4.5, room: 4.5, reviews: 37 },
    },
    {
      name: 'Train Street Hostel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 2, price: 8, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.2, service: 4.4, friendliness: 4.4, room: 4.2, reviews: 175 },
    },
    {
      name: 'Egg Coffee Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 20, amenities: [WIFI] },
      ],
      rating: null,
    },
  ],

  // Sydney
  'AU-SYD': [
    {
      name: 'Harborview Hostel', type: 'MOTEL_HOSTEL',
      rooms: [
        { id: 'mock-hv-twin', type: 'SINGLE_TWIN', left: 5, price: 78, amenities: [WIFI, WASHER, PETS] },
        { type: 'DOUBLE', left: 2, price: 123, amenities: [WIFI, KITCHEN, WASHER] },
      ],
      rating: { overall: 4.6, service: 4.5, friendliness: 4.8, room: 4.4, reviews: 128 },
    },
    {
      name: 'Bondi Coast Suites', type: 'RESORT',
      rooms: [
        { id: 'mock-bc-double', type: 'DOUBLE', left: 3, price: 160, amenities: [WIFI, KITCHEN, WASHER] },
      ],
      rating: { overall: 4.5, service: 4.6, friendliness: 4.6, room: 4.6, reviews: 138 },
    },
    {
      name: 'Circular Quay Hotel', type: 'HOTEL',
      rooms: [
        { type: 'SINGLE_TWIN', left: 2, price: 202, amenities: [WIFI] },
        { type: 'DOUBLE', left: 3, price: 282, amenities: [WIFI] },
      ],
      rating: { overall: 4.6, service: 4.8, friendliness: 4.8, room: 4.6, reviews: 175 },
    },
    {
      name: 'Manly Surf Hostel', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 6, price: 31, amenities: [WIFI, WASHER] },
        { type: 'SINGLE_TWIN', left: 2, price: 44, amenities: [WIFI, KITCHEN, WASHER] },
      ],
      rating: { overall: 4.3, service: 4.3, friendliness: 4.3, room: 4.2, reviews: 101 },
    },
  ],

  // Melbourne
  'AU-MEL': [
    {
      name: 'Yarra Laneway Inn', type: 'HOTEL',
      rooms: [
        { type: 'DOUBLE', left: 6, price: 123, amenities: [WIFI, WASHER] },
      ],
      rating: { overall: 4.4, service: 4.4, friendliness: 4.4, room: 4.3, reviews: 101 },
    },
    {
      name: 'Fitzroy Courtyard Lodge', type: 'MOTEL_HOSTEL',
      rooms: [
        { type: 'BUNK', left: 10, price: 101, amenities: [WIFI, PETS] },
        { type: 'SINGLE_TWIN', left: 4, price: 136, amenities: [WIFI] },
      ],
      rating: { overall: 4.3, service: 4.4, friendliness: 4.5, room: 4.2, reviews: 143 },
    },
    {
      name: 'Carlton Garden Homestay', type: 'HOMESTAY',
      rooms: [
        { type: 'SINGLE_TWIN', left: 6, price: 81, amenities: [WIFI] },
        { type: 'DOUBLE', left: 5, price: 114, amenities: [WIFI, KITCHEN] },
      ],
      rating: { overall: 4.8, service: 4.9, friendliness: 5.0, room: 4.7, reviews: 143 },
    },
  ],
}

// Small square with the provider's initials, as a data URI: the mock needs no image files or network.
function logo(name) {
  const initials = name.split(' ').slice(0, 2).map((word) => word[0]).join('')
  const svg =
    '<svg xmlns="http://www.w3.org/2000/svg" width="320" height="200"><rect width="320" height="200" fill="#1a2c25"/><path d="M40 200V70l120-40 120 40v130" fill="none" stroke="#c7a653" stroke-width="2" opacity=".6"/>' +
    `<text x="160" y="118" font-family="Georgia, serif" font-size="60" font-weight="700" letter-spacing="6" text-anchor="middle" fill="#e3c260">${initials}</text></svg>`
  return `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`
}

// The API sends money in the smallest unit: 78 dollars = 7800 cents. Team 11 prices every room in USD.
const toMoney = (dollars) => ({ amount: dollars * 100, currency: 'USD' })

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
      pricePerNight: toMoney(room.price),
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
