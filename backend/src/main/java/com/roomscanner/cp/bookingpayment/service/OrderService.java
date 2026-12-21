package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.dto.CreateOrderRequest;
import com.roomscanner.cp.bookingpayment.dto.OrderResponse;
import com.roomscanner.cp.bookingpayment.dto.PriceResponse;
import com.roomscanner.cp.bookingpayment.repository.BookingOrder;
import com.roomscanner.cp.bookingpayment.repository.BookingOrderRepository;
import com.roomscanner.cp.premium.api.MembershipTier;
import com.roomscanner.cp.premium.api.PremiumApi;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.money.Money;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.Price;
import com.roomscanner.cp.shared.partner.PartnerClient.Quote;
import com.roomscanner.cp.shared.partner.PartnerClient.QuoteRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code POST /orders} (contract 7g): asks PP for a quote, checks it, and saves a DRAFT order holding it. A draft
 * reserves no rooms, so a second call simply makes a second draft. Rules: docs/backend/79-orders-and-bookings.md §4.
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final int MAX_QUOTE_ID = 64; // booking_order.quote_id is varchar(64)

    private final PartnerClient partner;
    // ObjectProvider: Premium also calls this module, and before #84 there may be no PremiumApi at all (#33 §5.1).
    private final ObjectProvider<PremiumApi> premium;
    private final BookingOrderRepository orders;
    private final ObjectMapper json;

    public OrderService(PartnerClient partner, ObjectProvider<PremiumApi> premium, BookingOrderRepository orders,
            ObjectMapper json) {
        this.partner = partner;
        this.premium = premium;
        this.orders = orders;
        this.json = json;
    }

    public OrderResponse create(UUID customerId, CreateOrderRequest request) {
        checkRequest(request);
        Tier tier = tierOf(customerId);

        // No transaction around the partner call: the save below is the only write.
        Quote quote = partner.quote(new QuoteRequest(customerId, tier, request.providerId(), request.roomId(),
                request.quantity(), request.adults(), request.children(), request.checkIn(), request.checkOut()));
        checkQuote(quote, request, tier);

        Price price = quote.price();
        BookingOrder order = save(BookingOrder.draft(customerId, quote.providerId(), quote.roomId(),
                quote.quoteId(), quote.expiresAt(), request.checkIn(), request.checkOut(), quote.timeZone(),
                request.quantity(), request.adults(), request.children(), tier.name(),
                quote.discountPolicy() == null ? null : quote.discountPolicy().packageId(),
                quote.discountPolicy() == null ? null : quote.discountPolicy().version(),
                price.subtotal().amount(), price.discount().amount(), price.total().amount(),
                price.total().currency(), snapshotOf(quote)));

        return new OrderResponse(order.getOrderId(), order.getStatus(), quote.providerId(), quote.providerName(),
                quote.roomId(), quote.roomName(), request.checkIn(), request.checkOut(), quote.nights(),
                request.quantity(), request.adults(), request.children(), quote.timeZone(), tier.name(),
                new PriceResponse(price.subtotal(), price.discount(), price.total()), quote.expiresAt());
    }

    private BookingOrder save(BookingOrder draft) {
        try {
            return orders.save(draft);
        } catch (DataIntegrityViolationException e) {
            // Only the quote can break the table's rules here: in practice a quote id PP already gave us.
            log.warn("Refused quote {} from the partner: the order table rejected it", draft.getQuoteId(), e);
            throw partnerUnavailable();
        }
    }

    /** The two rules that compare fields; the single-field ones are on {@link CreateOrderRequest}. */
    private static void checkRequest(CreateOrderRequest request) {
        if (!request.checkOut().isAfter(request.checkIn())) {
            throw invalid("checkOut", "must be after checkIn");
        }
        if (request.quantity() > request.adults() + request.children()) {
            throw invalid("quantity", "must be at most adults + children");
        }
    }

    private Tier tierOf(UUID customerId) {
        PremiumApi api = premium.getIfAvailable();
        // No Premium module (before #84, outside dev): nobody can be Premium, so nobody gets a Premium price.
        MembershipTier tier = api == null ? MembershipTier.STANDARD : api.tierOf(customerId);
        return Tier.valueOf(tier.name());
    }

    /** Minh's PR #103 review: never save a quote that breaks the order table's rules or the customer's tier. */
    private void checkQuote(Quote quote, CreateOrderRequest request, Tier tier) {
        String broken = brokenRule(quote, request, tier);
        if (broken != null) {
            log.warn("Refused quote {} from the partner: {}", quote.quoteId(), broken);
            throw partnerUnavailable();
        }
    }

    private String brokenRule(Quote quote, CreateOrderRequest request, Tier tier) {
        if (!request.providerId().equals(quote.providerId()) || !request.roomId().equals(quote.roomId())) {
            return "it is for another provider or room";
        }
        if (isBlank(quote.quoteId()) || quote.quoteId().length() > MAX_QUOTE_ID || quote.expiresAt() == null) {
            return "no usable quote id or expiry";
        }
        if (!isTimeZone(quote.timeZone())) {
            return "unknown time zone " + quote.timeZone();
        }
        Price price = quote.price();
        if (price == null || price.subtotal() == null || price.discount() == null || price.total() == null) {
            return "the price is incomplete";
        }
        Money subtotal = price.subtotal();
        Money discount = price.discount();
        Money total = price.total();
        String currency = total.currency();
        if (!currency.equals(subtotal.currency()) || !currency.equals(discount.currency())) {
            return "the amounts have different currencies";
        }
        if (!orders.currencyExists(currency)) {
            return "currency " + currency + " is not one of ours";
        }
        if (discount.amount() < 0 || total.amount() != subtotal.amount() - discount.amount()
                || total.amount() <= 0) {
            return "total is not subtotal - discount, or not positive";
        }
        if (discount.amount() > 0 && quote.discountPolicy() == null) {
            return "a discount without a package";
        }
        if (tier == Tier.STANDARD && (discount.amount() > 0 || quote.discountPolicy() != null)) {
            return "a Premium package for a Standard customer";
        }
        if (isBlank(quote.providerName()) || isBlank(quote.roomName()) || isBlank(quote.roomType())
                || quote.images() == null) {
            return "the provider or room names are missing";
        }
        return null;
    }

    private String snapshotOf(Quote quote) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("providerName", quote.providerName());
        snapshot.put("roomName", quote.roomName());
        snapshot.put("roomType", quote.roomType());
        snapshot.put("images", quote.images());
        return json.writeValueAsString(snapshot);
    }

    private static ApiException partnerUnavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "PARTNER_UNAVAILABLE",
                "The partner sent a quote we can't use. Please try again later.");
    }

    private static boolean isTimeZone(String zone) {
        if (zone == null) {
            return false;
        }
        try {
            ZoneId.of(zone);
            return true;
        } catch (DateTimeException e) {
            return false;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static ApiException invalid(String field, String issue) {
        return new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                "Some fields are not valid.", List.of(new FieldIssue(field, issue)));
    }
}
