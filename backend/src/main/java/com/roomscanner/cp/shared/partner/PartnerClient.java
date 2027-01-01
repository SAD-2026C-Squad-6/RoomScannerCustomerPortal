package com.roomscanner.cp.shared.partner;

import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.BookingOutcomes.ReturnPayout;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Everything CP asks the Provider Portal (M1 BE design: the "Partner client", the only part that will talk to
 * Kafka). Business modules call this; they never know whether a stub or the real partner answers. Call it outside a
 * transaction: an answer can take 5 s.
 *
 * <p>Record fields follow {@code Team12_API_Contract_External.md} §4, 7a, 7c and 7d. Review eligibility and
 * event suggestions are added later in Sprint 4.
 *
 * <p>Every question reports a partner error as an {@code ApiException} with the contract's code, for example 404
 * {@code NOT_FOUND} or 409 {@code INSUFFICIENT_AVAILABILITY}.
 */
public interface PartnerClient {

    List<City> cities();

    /** An in-process booking stub cannot certify a stay. The Kafka adapter implements External §6. */
    default Eligibility reviewEligibility(UUID customerId, String bookingRef) {
        throw new com.roomscanner.cp.shared.error.ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY,
                "REVIEW_ELIGIBILITY_UNAVAILABLE", "Cannot confirm eligibility.");
    }

    record Eligibility(String bookingRef, UUID customerId, UUID providerId, Boolean eligible,
                       LocalDate eligibleFrom, String timeZone, String reason, Instant checkedAt) {}

    SearchResult search(SearchQuery query);

    /** The rooms of one provider that fit the same filters as the search. */
    RoomList providerRooms(String providerId, SearchQuery query);

    Quote quote(QuoteRequest request);

    /**
     * Hands a paid booking over, inside the caller's transaction: it is saved with the payment or not at all, and leaves
     * only after the commit. PP's answer comes later, to {@link BookingReplies}.
     *
     * @return the id of the saved message ({@code kafka_request}); empty with the stub, which saves none
     */
    Optional<UUID> sendBooking(BookingRequest request);

    /** Asks PP to cancel a booking, with the same rules as {@link #sendBooking}. */
    Optional<UUID> sendCancel(CancelRequest request);

    record City(String cityId, String name, String countryCode, String timeZone) {
    }

    /** {@code cursor} is the previous reply's {@code nextCursor}; lists may be empty but not null. */
    record SearchQuery(String cityId, String keyword, List<String> providerTypes, List<String> roomTypes,
            List<String> amenities, LocalDate checkIn, LocalDate checkOut, String cursor, int pageSize) {
    }

    record SearchResult(List<ProviderSummary> providers, String nextCursor) {
    }

    record ProviderSummary(String providerId, String name, String logoUrl, String type, Double overallRating,
            List<String> amenities, List<String> roomTypes, List<RoomSummary> roomSummaries) {
    }

    record RoomSummary(String roomId, String roomType, int quantityAvailable, Money pricePerNight) {
    }

    record RoomList(List<Room> rooms, String nextCursor) {
    }

    record Room(String roomId, String branchId, String name, int quantityAvailable, Money pricePerNight,
            List<String> images, List<String> amenities, PremiumDiscount premiumDiscount) {
    }

    /** {@code value} is a percentage, which may have decimals, or whole minor units when the type is FIXED. */
    record PremiumDiscount(String packageId, String name, String type, BigDecimal value, String currency,
            LocalDate effectiveUntil) {
    }

    enum Tier { STANDARD, PREMIUM }

    record QuoteRequest(UUID customerId, Tier membershipTier, String providerId, String roomId, int quantity,
            int adults, int children, LocalDate checkIn, LocalDate checkOut) {
    }

    /**
     * {@code providerName}, {@code roomName}, {@code roomType} and {@code images} are a contract change of 21 Dec
     * (asked of Team 11 at contract lock 2): the order keeps a copy of them, and nothing else in the quote has them.
     */
    record Quote(String quoteId, String roomId, String providerId, String providerName, String roomName,
            String roomType, List<String> images, String timeZone, int nights, int quantityAvailable, Price price,
            DiscountPolicy discountPolicy, Instant expiresAt) {
    }

    record Price(Money subtotal, Money discount, Money total) {
    }

    record DiscountPolicy(String packageId, int version) {
    }

    record BookingRequest(UUID cpOrderId, String quoteId, UUID customerId, Tier membershipTier, String roomId,
            int quantity, int adults, int children, LocalDate checkIn, LocalDate checkOut, PaymentProof payment) {
    }

    record PaymentProof(String paymentRef, Money amount, Instant paidAt) {
    }

    record BookingConfirmation(String bookingRef, UUID cpOrderId, String bookingStatus, String paymentRef,
            long version, Inventory inventory) {
    }

    /** The rooms PP holds for the booking. */
    record Inventory(int reserved) {
    }

    /** {@code reason} is what the customer typed, or null. It goes to PP only, never into our log. */
    record CancelRequest(String bookingRef, UUID cpOrderId, UUID customerId, String reason) {
    }

    /** {@code returnPayout} is the first news about the money; more comes to {@link BookingOutcomes#payout}. */
    record CancelConfirmation(String bookingRef, String bookingStatus, String cancelledBy, Instant cancelledAt,
            String originalPaymentRef, long version, ReturnPayout returnPayout) {
    }
}
