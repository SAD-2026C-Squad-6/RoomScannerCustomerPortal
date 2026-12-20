// Mock data for the room detail page (card #45): photos, Premium discounts and descriptions.
// The rooms themselves (type, price, services) are in searchData.js.

// [what the photo shows, its background colour]
const SCENES = [
  ['Bedroom', '#475569'],
  ['Bathroom', '#0f766e'],
  ['View', '#1d4ed8'],
]

// A plain coloured picture as a data URI: the mock needs no image files or network.
function photo([label, color]) {
  const svg =
    `<svg xmlns="http://www.w3.org/2000/svg" width="960" height="540"><rect width="960" height="540" fill="${color}"/>` +
    `<text x="480" y="290" font-family="sans-serif" font-size="64" font-weight="700" text-anchor="middle" fill="white">${label}</text></svg>`
  return `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`
}

// Rooms that don't have the usual 3 photos.
const PHOTO_COUNT = { 'mock-mai-house-1': 1, 'mock-mai-house-2': 0 }

export const roomPhotos = (roomId) => SCENES.slice(0, PHOTO_COUNT[roomId] ?? SCENES.length).map(photo)

// value: percent when PERCENT; money in the smallest unit (4000 = A$40) when FIXED. Every other room has no discount.
export const PREMIUM_DISCOUNTS = {
  'mock-hv-twin': {
    packageId: 'mock-disc-10', name: 'Premium 10%', type: 'PERCENT', value: 10, currency: null, effectiveUntil: null,
  },
  'mock-circular-quay-hotel-2': {
    packageId: 'mock-disc-40', name: 'Premium A$40', type: 'FIXED', value: 4000, currency: 'AUD', effectiveUntil: null,
  },
}

// NOT in the contract yet: the wireframe shows a description, but the API has no field for it (open question for Team 11).
export const ROOM_DESCRIPTIONS = {
  BUNK: 'Shared room with bunk beds, a reading light and a locker for each guest. Suitable for friends and solo travelers.',
  SINGLE_TWIN:
    'Bright private room with two twin beds or one single setup, and a workspace overlooking the courtyard. Suitable for solo travelers or pairs.',
  DOUBLE: 'Quiet private room with one double bed, a wardrobe and a small sitting area. Suitable for couples.',
}
