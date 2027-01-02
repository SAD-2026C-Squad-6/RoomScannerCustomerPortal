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
import com.roomscanner.cp.shared.partner.PartnerClient.Price;
import com.roomscanner.cp.shared.partner.PartnerClient.Quote;
import com.roomscanner.cp.shared.partner.PartnerClient.QuoteRequest;
import com.roomscanner.cp.shared.partner.PartnerClient.Tier;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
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
class OrderService implements OrderInternalApi {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final int MAX_QUOTE_ID = 64; // booking_order.quote_id is varchar(64)
    private static final Pattern A_NAME = Pattern.compile("\\P{Cntrl}*\\p{L}\\P{Cntrl}*"); // a letter in any language

    private final PartnerClient partner;
    // ObjectProvider: Premium also calls this module, and before #84 there may be no PremiumApi at all (#33 §5.1).
    private final ObjectProvider<PremiumApi> premium;
    private final BookingOrderRepository orders;
    private final RoomNames names;
    private final ObjectMapper json;
    private final Clock clock;

    public OrderService(PartnerClient partner, ObjectProvider<PremiumApi> premium, BookingOrderRepository orders,
            RoomNames names, ObjectMapper json, Clock clock) {
        this.partner = partner;
        this.premium = premium;
        this.orders = orders;
        this.names = names;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public OrderResponse create(UUID customerId, CreateOrderRequest request) {
        checkRequest(request);
        Tier tier = tierOf(customerId);

        // No transaction around the partner call: the save below is the only write.
        Quote quote = askPartner(new QuoteRequest(customerId, tier, request.providerId(), request.roomId(),
                request.quantity(), request.adults(), request.children(), request.checkIn(), request.checkOut()));
        refuseIf(brokenRule(quote, request, tier), quote);
        // After the checks: a quote we refuse anyway isn't worth more questions to PP.
        quote = names.complete(quote, request.cityId(), request.checkIn(), request.checkOut());
        refuseIf(RoomNames.missingIn(quote) ? "the provider or room names are missing" : null, quote);

        Price price = quote.price();
        // As the database keeps it, so this answer and GET /orders/{orderId} show the same moment.
        Instant expiresAt = quote.expiresAt().truncatedTo(ChronoUnit.MICROS);
        BookingOrder draft = BookingOrder.draft(customerId, quote.providerId(), quote.roomId(),
                quote.quoteId(), expiresAt, request.checkIn(), request.checkOut(), quote.timeZone(),
                request.quantity(), request.adults(), request.children(), request.guestName().strip(), tier.name(),
                quote.discountPolicy() == null ? null : quote.discountPolicy().packageId(),
                quote.discountPolicy() == null ? null : quote.discountPolicy().version(),
                price.subtotal().amount(), price.discount().amount(), price.total().amount(),
                price.total().currency(), snapshotOf(quote));
        // Checked again right before the save: looking up the names can take seconds.
        refuseIf(expiresAt.isAfter(clock.instant()) ? null : "it expired at " + expiresAt, quote);
        BookingOrder order = save(draft);

        return new OrderResponse(order.getOrderId(), order.getStatus(), quote.providerId(), quote.providerName(),
                quote.roomId(), quote.roomName(), request.checkIn(), request.checkOut(), quote.nights(),
                request.quantity(), request.adults(), request.children(), quote.timeZone(), tier.name(),
                new PriceResponse(price.subtotal(), price.discount(), price.total()), expiresAt);
    }

    /**
     * Asks PP for the quote. The Kafka client waits at most 5 s: its 504 PARTNER_TIMEOUT passes through, as do PP's
     * 404 NOT_FOUND and 409 INSUFFICIENT_AVAILABILITY. PP's INVALID_REQUEST is 400 VALIDATION_FAILED with PP's field
     * details (one code for "fix your input", as in search). Anything else means PP is broken: 502 PARTNER_UNAVAILABLE.
     */
    private Quote askPartner(QuoteRequest request) {
        try {
            return partner.quote(request);
        } catch (ApiException e) {
            if ("INVALID_REQUEST".equals(e.code())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                        "Some fields are not valid.", e.details());
            }
            if (CommonErrorCodes.PARTNER_TIMEOUT.equals(e.code())
                    || e.status() != HttpStatus.UNAUTHORIZED && !e.status().is5xxServerError()) {
                throw e;
            }
            log.warn("The Provider Portal failed while quoting", e);
        } catch (RuntimeException e) {
            log.warn("The Provider Portal failed while quoting", e);
        }
        throw new ApiException(HttpStatus.BAD_GATEWAY, "PARTNER_UNAVAILABLE",
                "The accommodation partner is not available. Please try again later.");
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

    /** The rules that need more than one field or a closer look; the others are on {@link CreateOrderRequest}. */
    private static void checkRequest(CreateOrderRequest request) {
        if (!request.checkOut().isAfter(request.checkIn())) {
            throw invalid("checkOut", "must be after checkIn");
        }
        if (request.quantity() > request.adults() + request.children()) {
            throw invalid("quantity", "must be at most adults + children");
        }
        // Also keeps out the zero character, which PostgreSQL can't save.
        if (!A_NAME.matcher(request.guestName()).matches()) {
            throw invalid("guestName", "must have a letter and be on one line");
        }
    }

    private Tier tierOf(UUID customerId) {
        PremiumApi api = premium.getIfAvailable();
        // No Premium module (before #84, outside dev): nobody can be Premium, so nobody gets a Premium price.
        MembershipTier tier = api == null ? MembershipTier.STANDARD : api.tierOf(customerId);
        return Tier.valueOf(tier.name());
    }

    /** Minh's PR #103 review: never save a quote that breaks the order table's rules or the customer's tier. */
    private static void refuseIf(String broken, Quote quote) {
        if (broken != null) {
            log.warn("Refused quote {} from the partner: {}", quote == null ? null : quote.quoteId(), broken);
            throw partnerUnavailable();
        }
    }

    private String brokenRule(Quote quote, CreateOrderRequest request, Tier tier) {
        if (quote == null) {
            return "no quote at all";
        }
        if (!request.providerId().equals(quote.providerId()) || !request.roomId().equals(quote.roomId())) {
            return "it is for another provider or room";
        }
        // Minh's #114 review: a quote for other dates or with too few rooms left must never become a draft.
        if (quote.nights() != ChronoUnit.DAYS.between(request.checkIn(), request.checkOut())) {
            return quote.nights() + " nights for " + request.checkIn() + " to " + request.checkOut();
        }
        if (quote.quantityAvailable() < request.quantity()) {
            return quote.quantityAvailable() + " rooms left for " + request.quantity() + " asked";
        }
        if (isBlank(quote.quoteId()) || quote.quoteId().length() > MAX_QUOTE_ID || quote.expiresAt() == null) {
            return "no usable quote id or expiry";
        }
        if (!quote.expiresAt().isAfter(clock.instant())) {
            return "it expired at " + quote.expiresAt();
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
        if (currency == null) {
            return "no currency";
        }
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
