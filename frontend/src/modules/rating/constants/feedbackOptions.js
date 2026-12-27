// The three categories of a review and the options to tick, as agreed with Team 11 (External contract §6, 18 options).
// The options depend on the category's stars: 1-2 LOW, 3 MID, 4-5 HIGH. Overall has no options.
// `key` is the field name in the API, `label` is what the customer reads.

export const CATEGORIES = [
  {
    key: 'service',
    label: 'Service',
    options: {
      LOW: [
        { code: 'SERVICE_LOW_1', label: 'Service was slow' },
        { code: 'SERVICE_LOW_2', label: 'Services were unreliable' },
      ],
      MID: [
        { code: 'SERVICE_MID_1', label: 'Service was adequate' },
        { code: 'SERVICE_MID_2', label: 'Service could be more consistent' },
      ],
      HIGH: [
        { code: 'SERVICE_HIGH_1', label: 'The food is delicious' },
        { code: 'SERVICE_HIGH_2', label: 'The services are highly convenient and efficient' },
      ],
    },
  },
  {
    key: 'friendliness',
    label: 'Friendliness',
    options: {
      LOW: [
        { code: 'FRIENDLINESS_LOW_1', label: 'Staff were unwelcoming' },
        { code: 'FRIENDLINESS_LOW_2', label: 'Staff were unhelpful' },
      ],
      MID: [
        { code: 'FRIENDLINESS_MID_1', label: 'Staff were polite' },
        { code: 'FRIENDLINESS_MID_2', label: 'Help was available when requested' },
      ],
      HIGH: [
        { code: 'FRIENDLINESS_HIGH_1', label: 'Staff were welcoming' },
        { code: 'FRIENDLINESS_HIGH_2', label: 'Staff went out of their way to help' },
      ],
    },
  },
  {
    key: 'room',
    label: 'Room',
    options: {
      LOW: [
        { code: 'ROOM_LOW_1', label: 'Room cleanliness needs improvement' },
        { code: 'ROOM_LOW_2', label: 'Room facilities were poorly maintained' },
      ],
      MID: [
        { code: 'ROOM_MID_1', label: 'Room met basic needs' },
        { code: 'ROOM_MID_2', label: 'Room comfort was adequate' },
      ],
      HIGH: [
        { code: 'ROOM_HIGH_1', label: 'Room was clean and comfortable' },
        { code: 'ROOM_HIGH_2', label: 'Room facilities were well maintained' },
      ],
    },
  },
]
