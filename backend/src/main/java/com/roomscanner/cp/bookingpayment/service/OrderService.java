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
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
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

    /** How long a customer waits for the quote before seeing PARTNER_TIMEOUT (contract 7g; the same 5 s as search). */
    static final Duration PARTNER_WAIT = Duration.ofSeconds(5);

    private final PartnerClient partner;
    // ObjectProvider: Premium also calls this module, and before #84 there may be no PremiumApi at all (#33 §5.1).
    private final ObjectProvider<PremiumApi> premium;
    private final BookingOrderRepository orders;
    private final ObjectMapper json;
    private final Clock clock;
    private final Duration partnerWait;
    // The quote runs on its own light (virtual) thread, so this thread can stop waiting after partnerWait.
    private final ExecutorService partnerCalls = Executors.newVirtualThreadPerTaskExecutor();

    @Autowired
    public OrderService(PartnerClient partner, ObjectProvider<PremiumApi> premium, BookingOrderRepository orders,
            ObjectMapper json, Clock clock) {
        this(partner, premium, orders, json, clock, PARTNER_WAIT);
    }

    /** For tests: a shorter wait, so a "too slow" partner doesn't take 5 s. */
    OrderService(PartnerClient partner, ObjectProvider<PremiumApi> premium, BookingOrderRepository orders,
            ObjectMapper json, Clock clock, Duration partnerWait) {
        this.partner = partner;
        this.premium = premium;
        this.orders = orders;
        this.json = json;
        this.clock = clock;
        this.partnerWait = partnerWait;
    }

    /** When the app stops: stops quotes still running, so no thread is left behind (as in search, PR #110). */
    @PreDestroy
    void close() {
        partnerCalls.shutdownNow();
    }

    @Override
    public OrderResponse create(UUID customerId, CreateOrderRequest request) {
        checkRequest(request);
        Tier tier = tierOf(customerId);

        // No transaction around the partner call: the save below is the only write.
        Quote quote = askPartner(() -> partner.quote(new QuoteRequest(customerId, tier, request.providerId(),
                request.roomId(), request.quantity(), request.adults(), request.children(), request.checkIn(),
                request.checkOut())));
        checkQuote(quote, request, tier);

        Price price = quote.price();
        // As the database keeps it, so this answer and GET /orders/{orderId} show the same moment.
        Instant expiresAt = quote.expiresAt().truncatedTo(ChronoUnit.MICROS);
        BookingOrder order = save(BookingOrder.draft(customerId, quote.providerId(), quote.roomId(),
                quote.quoteId(), expiresAt, request.checkIn(), request.checkOut(), quote.timeZone(),
                request.quantity(), request.adults(), request.children(), tier.name(),
                quote.discountPolicy() == null ? null : quote.discountPolicy().packageId(),
                quote.discountPolicy() == null ? null : quote.discountPolicy().version(),
                price.subtotal().amount(), price.discount().amount(), price.total().amount(),
                price.total().currency(), snapshotOf(quote)));

        return new OrderResponse(order.getOrderId(), order.getStatus(), quote.providerId(), quote.providerName(),
                quote.roomId(), quote.roomName(), request.checkIn(), request.checkOut(), quote.nights(),
                request.quantity(), request.adults(), request.children(), quote.timeZone(), tier.name(),
                new PriceResponse(price.subtotal(), price.discount(), price.total()), expiresAt);
    }

    /**
     * Asks PP for the quote and waits at most {@code partnerWait} (contract 7g). Too slow: 504 PARTNER_TIMEOUT, and the
     * call is cancelled. PP refused our login (401), failed (5xx) or the client broke: 502 PARTNER_UNAVAILABLE. PP's
     * INVALID_REQUEST: 400 VALIDATION_FAILED with PP's field details (one code for "fix your input", as in search).
     * PP's other errors (404 NOT_FOUND, 409 INSUFFICIENT_AVAILABILITY) pass through unchanged.
     */
    private <T> T askPartner(Supplier<T> call) {
        Future<T> answer = partnerCalls.submit(call::get);
        try {
            return answer.get(partnerWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            answer.cancel(true);
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "PARTNER_TIMEOUT",
                    "The accommodation partner did not answer in time. Please try again.");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ApiException partnerError
                    && partnerError.status() != HttpStatus.UNAUTHORIZED
                    && !partnerError.status().is5xxServerError()) {
                if ("INVALID_REQUEST".equals(partnerError.code())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                            "Some fields are not valid.", partnerError.details());
                }
                throw partnerError;
            }
            log.warn("The Provider Portal failed while quoting", e.getCause());
            throw partnerDown();
        } catch (InterruptedException e) {
            answer.cancel(true); // nobody waits for the answer any more, so stop the call too
            Thread.currentThread().interrupt();
            throw partnerDown();
        }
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
        if (quote.availableQuantity() < request.quantity()) {
            return quote.availableQuantity() + " rooms left for " + request.quantity() + " asked";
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

    private static ApiException partnerDown() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "PARTNER_UNAVAILABLE",
                "The accommodation partner is not available. Please try again later.");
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
