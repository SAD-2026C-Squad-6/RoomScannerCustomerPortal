// Mock reviews for the provider page (card #45).

// The 18 feedback options of the contract (§6): two for each star group (LOW 1–2★, MID 3★, HIGH 4–5★).
// [label, share]: share = how many of the customers chose it, 0.6 = 60%.
export const FEEDBACK = {
  service: {
    SERVICE_LOW_1: ['Service was slow', 0.05],
    SERVICE_LOW_2: ['Services were unreliable', 0],
    SERVICE_MID_1: ['Service was adequate', 0.12],
    SERVICE_MID_2: ['Service could be more consistent', 0.08],
    SERVICE_HIGH_1: ['The food is delicious', 0.6],
    SERVICE_HIGH_2: ['The services are highly convenient and efficient', 0.74],
  },
  friendliness: {
    FRIENDLINESS_LOW_1: ['Staff were unwelcoming', 0],
    FRIENDLINESS_LOW_2: ['Staff were unhelpful', 0.03],
    FRIENDLINESS_MID_1: ['Staff were polite', 0.1],
    FRIENDLINESS_MID_2: ['Help was available when requested', 0.07],
    FRIENDLINESS_HIGH_1: ['Staff were welcoming', 0.79],
    FRIENDLINESS_HIGH_2: ['Staff went out of their way to help', 0.85],
  },
  room: {
    ROOM_LOW_1: ['Room cleanliness needs improvement', 0.04],
    ROOM_LOW_2: ['Room facilities were poorly maintained', 0.02],
    ROOM_MID_1: ['Room met basic needs', 0.14],
    ROOM_MID_2: ['Room comfort was adequate', 0.11],
    ROOM_HIGH_1: ['Room was clean and comfortable', 0.64],
    ROOM_HIGH_2: ['Room facilities were well maintained', 0.52],
  },
}

// Every provider uses these reviews, in this order, again and again until it has enough.
// The first four are the wireframe's.
export const REVIEWS = [
  { overallStars: 5, comment: 'Clean rooms, straightforward check-in, and helpful staff at the front desk. Walkable location near the centre.' },
  { overallStars: 4, comment: 'Comfortable beds and reliable WiFi throughout the building. The shared areas were clean and well stocked.' },
  { overallStars: 5, comment: 'Quiet courtyard room and smooth late-night arrival with 24-hour reception.' },
  { overallStars: 4, comment: 'Good value for a short weekend stay. The lounge was clean and well lit.' },
  { overallStars: 3, comment: 'Fine for one night. The street was noisy until late and the lift was slow.' },
  { overallStars: 5, comment: 'The staff remembered our names and helped us book a day trip. We would come back.' },
  { overallStars: 4, comment: 'Great breakfast and a good shower. The room was a little smaller than in the photos.' },
]
