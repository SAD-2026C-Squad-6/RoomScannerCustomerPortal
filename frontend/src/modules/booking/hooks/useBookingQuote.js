import { useState } from 'react'
import { useBookingDraftStore } from '../../../shared/state/bookingDraftStore'
import { bookingQuoteService } from '../services/bookingQuoteService'

// Hook layer (FE-L03): asks for the exact price (POST /orders) and saves the booking draft for the Payment module.
// The draft keeps a copy of the stay for display (report §4.2); the backend order stays the source of truth.

const MESSAGES = {
  INSUFFICIENT_AVAILABILITY: 'These rooms are no longer available for your dates.',
  PARTNER_TIMEOUT: 'The hotel did not answer in time. Please try again.',
  PARTNER_UNAVAILABLE: 'The hotel cannot be reached right now. Please try again in a moment.',
}

const signatureOf = (values) => JSON.stringify(values)

// cityId: the city of the search. The backend looks up the names of the hotel and the room there first.
export function useBookingQuote({ providerId, roomId, cityId, roomLink, values }) {
  const setDraft = useBookingDraftStore((state) => state.setDraft)
  const [isRequesting, setIsRequesting] = useState(false)
  // The answer belongs to the form values it was asked for. If the customer changes the form afterwards,
  // the quote (and any error) no longer applies, so it simply stops being shown.
  const [answer, setAnswer] = useState(null) // { signature, order?, errorMessage? }

  const requestQuote = async () => {
    const signature = signatureOf(values)
    setIsRequesting(true)
    try {
      const order = await bookingQuoteService.createDraftOrder({
        providerId,
        roomId,
        checkIn: values.checkIn,
        checkOut: values.checkOut,
        quantity: values.rooms,
        adults: values.adults,
        children: values.children,
        guestName: values.guestName.trim(),
        cityId,
      })
      setDraft({
        orderId: order.orderId,
        subtotal: order.price.subtotal,
        discount: order.price.discount,
        total: order.price.total,
        expiresAt: order.expiresAt,
        // Copy of the stay, only for display on the payment page.
        providerId,
        roomId,
        providerName: order.providerName,
        roomName: order.roomName,
        checkIn: order.checkIn,
        checkOut: order.checkOut,
        nights: order.nights,
        quantity: order.quantity,
        adults: order.adults,
        children: order.children,
        roomLink, // "Back to room" on the payment page: the room page needs the city and dates in its link
      })
      setAnswer({ signature, order })
    } catch (error) {
      setAnswer({ signature, errorMessage: MESSAGES[error.code] ?? error.message })
    } finally {
      setIsRequesting(false)
    }
  }

  const current = answer?.signature === signatureOf(values) ? answer : null
  return {
    requestQuote,
    isRequesting,
    order: current?.order ?? null,
    errorMessage: current?.errorMessage ?? null,
  }
}