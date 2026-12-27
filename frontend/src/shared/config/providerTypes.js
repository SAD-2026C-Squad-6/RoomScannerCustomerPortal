// The types a provider can have: the codes agreed with Team 11 (External contract §4) and their labels.
// Used by the search filter, the provider cards and the event notifications.

export const PROVIDER_TYPE_OPTIONS = [
  { value: 'RESORT', label: 'Resort' },
  { value: 'HOTEL', label: 'Hotel' },
  { value: 'MOTEL_HOSTEL', label: 'Motel/Hostel' },
  { value: 'HOMESTAY', label: 'Homestay' },
]

// 'MOTEL_HOSTEL' → "Motel/Hostel". Team 11 may add codes later, so an unknown one is shown as it is.
export const providerTypeLabel = (type) => PROVIDER_TYPE_OPTIONS.find((option) => option.value === type)?.label ?? type
