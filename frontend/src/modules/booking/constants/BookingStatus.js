// How the API's booking codes are shown (wireframe labels). Shared by the booking row and the details modal.
// tone → the shared <Label> tone.

const STATUS = {
  DRAFT: { text: 'Not paid yet', tone: 'neutral' },
  AWAITING_PP: { text: 'Waiting for the hotel', tone: 'neutral' },
  PENDING_APPROVAL: { text: 'Waiting for receptionist approval', tone: 'warning' },
  CONFIRMED: { text: 'Confirmed', tone: 'success' },
  CANCELLED: { text: 'Cancelled', tone: 'danger' },
  REJECTED: { text: 'Rejected by the hotel', tone: 'danger' },
}

const PAYMENT = {
  NOT_STARTED: 'Not paid',
  PENDING: 'Pending',
  SUCCEEDED: 'Paid',
  FAILED: 'Failed',
}

const RETURN_PAYOUT = { PENDING: 'pending', SUCCEEDED: 'sent', FAILED: 'failed' }

export const statusLabel = (status) => STATUS[status] ?? { text: status, tone: 'neutral' }
export const paymentLabel = (paymentStatus) => PAYMENT[paymentStatus] ?? paymentStatus
export const returnPayoutLabel = (returnPayoutStatus) => RETURN_PAYOUT[returnPayoutStatus] ?? null

// Only a booking that PP accepted and that is still open can be cancelled (the backend checks the rest).
export const isCancellable = (booking) => ['PENDING_APPROVAL', 'CONFIRMED'].includes(booking.status)