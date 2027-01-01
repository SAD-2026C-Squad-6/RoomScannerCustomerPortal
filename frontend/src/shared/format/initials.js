// "Harborview Hostel" -> "HH": the sign on the drawn hotel (HotelArt) when there is no picture.
export function initialsOf(name = '') {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((word) => word[0].toUpperCase())
    .join('')
}
