package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.bookingpayment.api.PaySubscriptionRequest;
import com.roomscanner.cp.bookingpayment.api.PremiumCheckout;
import com.roomscanner.cp.bookingpayment.dto.PaymentResponse;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttempt;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository;
import com.roomscanner.cp.bookingpayment.repository.PaymentAttemptRepository.OrderToPay;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.GatewayUnavailable;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.Page;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.PageRequest;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.PageState;
import com.roomscanner.cp.bookingpayment.service.PaymentGateway.Status;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.error.ErrorResponse.FieldIssue;
import com.roomscanner.cp.shared.money.Money;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Opens Stripe's payment page for a booking (contract 7b) or a Premium purchase (#33 §4). The attempt is committed
 * before Stripe is called and the page is saved before the customer gets the link, so an attempt without a page can
 * never be paid. The result comes later, through {@link PaymentResults}.
 * Rules and times: docs/backend/79-pr2-stripe-plan.md §3.
 */
@Service
class PaymentService implements PaymentInternalApi {

    private static final String CURRENCY = "USD"; // the only one we charge in (contract 7b)
    static final Money PREMIUM_PRICE = new Money(10_000, CURRENCY); // USD 100 a year, never from the caller
    static final Duration PREMIUM_PAGE_OPEN_FOR = Duration.ofMinutes(30);
    /**
     * When Stripe closes the page by itself, counted from the attempt so a retry sends the same value. Stripe wants at
     * least 30 minutes, so a first page can be asked for during {@link #OPEN_WITHIN}. Before the 35-minute sweep.
     */
    static final Duration STRIPE_KEEPS_PAGE_FOR = Duration.ofMinutes(34);
    static final Duration OPEN_WITHIN = Duration.ofMinutes(3);

    /** Both teams use one Stripe account, so each labels its own payments: {@code cp} or {@code pp}. */
    static final String SYSTEM_LABEL = "system";
    static final String OUR_SYSTEM = "cp";

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    /** The page to send the browser to; no url when the payment already has a result. */
    private record Checkout(PaymentAttempt attempt, String url) {}

    /** {@code labels}: what this payment tells Stripe on top of {@link #labelsOf}. */
    private record Target(String title, String resultUrl, String cancelledUrl, Instant closesAt,
            Map<String, String> labels) {}

    private final PaymentAttemptRepository attempts;
    private final PaymentGateway gateway;
    private final PaymentResults results;
    private final TransactionTemplate transaction;
    private final String frontendUrl;
    private final Clock clock;

    PaymentService(PaymentAttemptRepository attempts, PaymentGateway gateway, PaymentResults results,
            PlatformTransactionManager transactions, @Value("${cp.frontend-url}") String frontendUrl, Clock clock) {
        this.attempts = attempts;
        this.gateway = gateway;
        this.results = results;
        this.transaction = new TransactionTemplate(transactions);
        this.frontendUrl = frontendUrl;
        this.clock = clock;
    }

    // ---- A booking

    private record OrderAttempt(OrderToPay order, PaymentAttempt attempt) {}

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public PaymentResponse payOrder(UUID customerId, String orderId, UUID key) {
        UUID id = parse(orderId);
        OrderAttempt found;
        try {
            found = transaction.execute(status -> attemptFor(id, customerId, key));
        } catch (DuplicateKeyException e) {
            throw keyAlreadyUsed(); // the same key was sent for another order at the same moment
        }
        OrderToPay order = found.order();
        String result = frontendUrl + "/payment/result?orderId=" + id;
        Checkout checkout = open(found.attempt(), new Target(order.roomName() + " at " + order.providerName(),
                result, result + "&cancelled=true", order.expiresAt(),
                Map.of("customerId", customerId.toString(), "quoteId", order.quoteId())));
        PaymentAttempt attempt = checkout.attempt();
        if (attempt.isSucceeded()) {
            throw alreadyPaid();
        }
        return new PaymentResponse(id, attempt.isFailed() ? "FAILED" : "PENDING", attempt.amount(), checkout.url(),
                checkout.url() == null ? null : attempt.checkoutExpiresAt());
    }

    /** Checks the order while it is locked, in the order of plan §3, and gives this key's attempt: old or new. */
    private OrderAttempt attemptFor(UUID orderId, UUID customerId, UUID key) {
        OrderToPay order = attempts.lockOrder(orderId, customerId).orElseThrow(PaymentService::orderNotFound);
        Optional<PaymentAttempt> own = attempts.findByKey(key);
        if (own.isPresent() && !orderId.equals(own.get().orderId())) {
            throw keyAlreadyUsed();
        }
        Optional<PaymentAttempt> live = attempts.findLiveForOrder(orderId);
        if (live.filter(PaymentAttempt::isSucceeded).isPresent() || !"DRAFT".equals(order.status())) {
            throw alreadyPaid();
        }
        if (own.filter(PaymentAttempt::isFailed).isPresent()) {
            return new OrderAttempt(order, own.get());
        }
        if (!order.expiresAt().isAfter(clock.instant())) {
            throw orderExpired();
        }
        if (!CURRENCY.equals(order.total().currency())) {
            // Every price is in USD since 24 Dec, and PP pays back in it. The customer's way on is a new price too.
            log.warn("Order {} costs {} and can't be paid: only {} is allowed", orderId, order.total(), CURRENCY);
            throw orderExpired();
        }
        if (own.isEmpty() && live.isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_IN_PROGRESS",
                    "Another payment for this order is still open.");
        }
        return new OrderAttempt(order,
                own.orElseGet(() -> attempts.insertForOrder(orderId, key, order.total(), now())));
    }

    // ---- Premium

    @Transactional(propagation = Propagation.NEVER)
    public PremiumCheckout payPremium(PaySubscriptionRequest request) {
        UUID subscriptionId = request.subscriptionId();
        // Derived, so the same key sent for a booking and for Premium gives two payments (#33 §4.2).
        UUID key = UUID.nameUUIDFromBytes(("PREMIUM:" + request.purchaseKey()).getBytes(StandardCharsets.UTF_8));
        PaymentAttempt attempt = attempts.findByKey(key).orElseGet(() -> {
            try {
                return attempts.insertForPremium(subscriptionId, key, PREMIUM_PRICE, now());
            } catch (DuplicateKeyException e) {
                return attempts.findByKey(key).orElseThrow(() -> e); // a double click: the other request saved it
            }
        });
        // However we found it: a browser can send this key for a booking too, and then the page is that booking's.
        if (!subscriptionId.equals(attempt.subscriptionId())) {
            throw keyAlreadyUsed();
        }
        String result = frontendUrl + "/premium/result";
        Checkout checkout = open(attempt, new Target("RoomScanner Premium, 1 year", result, result + "?cancelled=true",
                attempt.createdAt().plus(PREMIUM_PAGE_OPEN_FOR), Map.of()));
        return new PremiumCheckout(checkout.url(), checkout.url() == null ? null : checkout.attempt().checkoutExpiresAt());
    }

    // ---- Both

    /**
     * The labels (Stripe's metadata, contract 7i) that say which payment this is. They come back in every message,
     * which may only settle this payment. The customer and the quote are added for bookings, for people to read.
     */
    static Map<String, String> labelsOf(PaymentAttempt attempt) {
        String key = attempt.idempotencyKey().toString();
        return attempt.orderId() != null
                ? Map.of(SYSTEM_LABEL, OUR_SYSTEM, "purpose", "BOOKING", "cpOrderId", attempt.orderId().toString(),
                        "idempotencyKey", key)
                : Map.of(SYSTEM_LABEL, OUR_SYSTEM, "purpose", "PREMIUM", "subscriptionId",
                        attempt.subscriptionId().toString(), "idempotencyKey", key);
    }

    private Checkout open(PaymentAttempt attempt, Target target) {
        if (attempt.isSucceeded() || attempt.isFailed()) {
            return new Checkout(attempt, null);
        }
        try {
            return attempt.isCreated() ? openNew(attempt, target) : openAgain(attempt);
        } catch (GatewayUnavailable e) {
            log.warn("Payment {}: {}", attempt.paymentId(), e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE",
                    "The payment service is not responding. Please try again.");
        }
    }

    private Checkout openNew(PaymentAttempt attempt, Target target) {
        if (clock.instant().isAfter(attempt.createdAt().plus(OPEN_WITHIN))) {
            results.neverOpened(attempt.paymentId()); // Stripe would refuse less than 30 minutes
            PaymentAttempt now = reload(attempt);
            return "PENDING".equals(now.status()) ? openAgain(now) : new Checkout(now, null);
        }
        Map<String, String> labels = new HashMap<>(labelsOf(attempt));
        labels.putAll(target.labels());
        Page page = gateway.open(new PageRequest(attempt.idempotencyKey(), attempt.amount(), target.title(),
                target.resultUrl(), target.cancelledUrl(), attempt.createdAt().plus(STRIPE_KEEPS_PAGE_FOR),
                labels));
        attempts.markOpened(attempt.paymentId(), page.sessionId(), target.closesAt());
        // Not opened by us? Then a double click saved the same page, or the payment already has a result.
        PaymentAttempt now = reload(attempt);
        return new Checkout(now, page.sessionId().equals(now.checkoutSessionId()) && !now.isSucceeded() && !now.isFailed()
                ? page.url() : null);
    }

    /** The customer comes back to a page that was opened before: Stripe knows whether it can still be used. */
    private Checkout openAgain(PaymentAttempt attempt) {
        boolean overdue = !attempt.checkoutExpiresAt().isAfter(clock.instant());
        PageState page = overdue ? gateway.close(attempt.checkoutSessionId()) : gateway.read(attempt.checkoutSessionId());
        if (page.status() == Status.OPEN) {
            return new Checkout(attempt, page.url());
        }
        results.apply(attempt.paymentId(), page);
        return new Checkout(reload(attempt), null);
    }

    private PaymentAttempt reload(PaymentAttempt attempt) {
        return attempts.findByKey(attempt.idempotencyKey()).orElseThrow();
    }

    /** As the database keeps it, so {@code created_at} read back is the same moment. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static UUID parse(String orderId) {
        try {
            return UUID.fromString(orderId);
        } catch (IllegalArgumentException e) {
            throw orderNotFound();
        }
    }

    private static ApiException orderNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "We couldn't find this order.");
    }

    private static ApiException orderExpired() {
        return new ApiException(HttpStatus.CONFLICT, "ORDER_EXPIRED",
                "This price hold has expired. Please choose the room again.");
    }

    private static ApiException alreadyPaid() {
        return new ApiException(HttpStatus.CONFLICT, "ALREADY_PAID", "This order is already paid.");
    }

    private static ApiException keyAlreadyUsed() {
        return new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                "Use a new Idempotency-Key.", List.of(new FieldIssue("Idempotency-Key", "already_used")));
    }
}
