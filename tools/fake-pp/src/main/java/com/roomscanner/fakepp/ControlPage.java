package com.roomscanner.fakepp;

import com.roomscanner.fakepp.Bookings.Booking;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The control page (plan §5), on {@code 127.0.0.1:8099} only. It shows the state, changes the modes, and sends the
 * messages PP starts itself when a tester asks: the receptionist's answer, outcomes again or out of order, and rating
 * requests to CP.
 */
@RestController
@RequestMapping("/fake")
class ControlPage {

    private final Modes modes;
    private final Requests requests;
    private final Catalogue catalogue;
    private final Stock stock;
    private final Bookings bookings;
    private final SeedBookings seed;
    private final Outcomes outcomes;
    private final Outbox outbox;
    private final RatingAsks ratings;

    ControlPage(Modes modes, Requests requests, Catalogue catalogue, Stock stock, Bookings bookings,
            SeedBookings seed, Outcomes outcomes, Outbox outbox, RatingAsks ratings) {
        this.modes = modes;
        this.requests = requests;
        this.catalogue = catalogue;
        this.stock = stock;
        this.bookings = bookings;
        this.seed = seed;
        this.outcomes = outcomes;
        this.outbox = outbox;
        this.ratings = ratings;
    }

    @GetMapping("/state")
    Map<String, Object> state() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("fake", true);
        state.put("reply", modes.reply().label());
        state.put("replyTwice", modes.replyTwice());
        state.put("emptyResults", modes.emptyResults() ? "on" : "off");
        state.put("createError", modes.createError());
        state.put("receptionist", modes.receptionist().name().toLowerCase(java.util.Locale.ROOT));
        state.put("payout", modes.payoutFails() ? "fail" : "succeed");
        state.put("ackWait", modes.ackWait() ? "on" : "off");
        state.put("seedDate", seed.seedDate().toString());
        state.put("savedReplies", requests.savedCount());
        state.put("quotes", catalogue.quoteCount());
        state.put("heldBookings", stock.heldCount());
        state.put("bookings", bookings.all().size());
        state.put("unacknowledged", outbox.unacknowledged());
        state.put("refused", outbox.refused());
        state.put("ratingRequests", ratings.recent());
        state.put("lastMessages", outbox.journal());
        return state;
    }

    /**
     * For example {@code POST /fake/mode?reply=slow}, {@code ?receptionist=manual} or {@code ?payout=fail}. Unset
     * values stay as they are.
     */
    @PostMapping("/mode")
    Map<String, Object> mode(@RequestParam(required = false) String reply,
            @RequestParam(required = false) Boolean replyTwice,
            @RequestParam(required = false) String emptyResults,
            @RequestParam(required = false) String createError,
            @RequestParam(required = false) String receptionist,
            @RequestParam(required = false) String payout,
            @RequestParam(required = false) String ackWait) {
        // Every value is read first, so a wrong one changes nothing.
        Modes.Reply parsedReply = reply == null ? null : Modes.Reply.parse(reply);
        Boolean parsedEmpty = emptyResults == null ? null : Modes.onOff(emptyResults);
        Boolean parsedAckWait = ackWait == null ? null : Modes.onOff(ackWait);
        Modes check = new Modes("normal", false, "off");
        if (createError != null) {
            check.setCreateError(createError);
        }
        if (receptionist != null) {
            check.setReceptionist(receptionist);
        }
        if (payout != null) {
            check.setPayout(payout);
        }
        if (parsedReply != null) {
            modes.setReply(parsedReply);
        }
        if (replyTwice != null) {
            modes.setReplyTwice(replyTwice);
        }
        if (parsedEmpty != null) {
            modes.setEmptyResults(parsedEmpty);
        }
        if (createError != null) {
            modes.setCreateError(createError);
        }
        if (receptionist != null) {
            modes.setReceptionist(receptionist);
        }
        if (payout != null) {
            modes.setPayout(payout);
        }
        if (parsedAckWait != null) {
            modes.setAckWait(parsedAckWait);
        }
        return state();
    }

    /** One booking as the fake has it, for example {@code GET /fake/bookings/bkg_seed_b07}. */
    @GetMapping("/bookings/{bookingRef}")
    ResponseEntity<Map<String, Object>> booking(@PathVariable String bookingRef) {
        return bookings.find(bookingRef).map(b -> ResponseEntity.ok(view(b)))
                .orElse(ResponseEntity.notFound().build());
    }

    /** The receptionist confirms a booking that waits for approval (receptionist mode {@code manual}). */
    @PostMapping("/bookings/{bookingRef}/confirm")
    Map<String, Object> confirm(@PathVariable String bookingRef) {
        Booking booking = require(bookingRef);
        outcomes.confirm(booking);
        return view(booking);
    }

    /** The receptionist cancels: CANCELLED, then the return payout PENDING and SUCCEEDED (or FAILED). */
    @PostMapping("/bookings/{bookingRef}/reject")
    Map<String, Object> reject(@PathVariable String bookingRef) {
        Booking booking = require(bookingRef);
        outcomes.reject(booking);
        return view(booking);
    }

    /** The same outcome again, with the same messageId: CP must answer {@code duplicate} and change nothing. */
    @PostMapping("/outcomes/{outcomeId}/resend")
    ResponseEntity<Map<String, Object>> resend(@PathVariable String outcomeId) {
        return outbox.resend(outcomeId) ? ResponseEntity.ok(Map.of("resent", outcomeId))
                : ResponseEntity.notFound().build();
    }

    /** A message for one part ({@code booking} or {@code payout}) whose version is not newer: CP must ignore it. */
    @PostMapping("/outcomes/{cpOrderId}/old-version")
    ResponseEntity<Map<String, Object>> oldVersion(@PathVariable String cpOrderId, @RequestParam String part) {
        return outcomes.oldVersion(cpOrderId, part)
                .map(id -> ResponseEntity.ok(Map.<String, Object>of("sent", id)))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * For a confirmed booking: payout PENDING first, then (after CP's acknowledgement) the cancellation with the lower
     * version. CP must end with the booking CANCELLED and the payout PENDING.
     */
    @PostMapping("/outcomes/{cpOrderId}/out-of-order")
    ResponseEntity<Map<String, Object>> outOfOrder(@PathVariable String cpOrderId) {
        Booking booking = bookings.findByOrder(cpOrderId)
                .orElseThrow(() -> new IllegalArgumentException("No booking for order " + cpOrderId));
        outcomes.outOfOrder(booking);
        return ResponseEntity.accepted().body(view(booking));
    }

    /**
     * {@code rating.stats.get} to CP. One provider: {@code ?providerId=…&scope=OVERALL&commentsLimit=5&allPages=true}.
     * Several: {@code ?providerIds=a,b} and/or {@code ?count=50} (the fixtures' providers, then made-up ids).
     */
    @PostMapping("/rating-stats")
    Map<String, Object> ratingStats(@RequestParam(required = false) String providerId,
            @RequestParam(required = false) List<String> providerIds,
            @RequestParam(required = false) Integer count,
            @RequestParam(required = false) List<String> scope,
            @RequestParam(required = false) Integer commentsLimit,
            @RequestParam(required = false) String commentsCursor,
            @RequestParam(defaultValue = "false") boolean allPages) {
        boolean many = providerIds != null || count != null;
        if (many == (providerId != null)) {
            throw new IllegalArgumentException("Give providerId, or providerIds and/or count.");
        }
        String correlationId = many
                ? ratings.many(providerIds == null ? List.of() : providerIds,
                        count == null ? providerIds.size() : count)
                : ratings.one(providerId, scope == null ? List.of() : scope, commentsLimit, commentsCursor,
                        allPages);
        return Map.of("sent", correlationId);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> badValue(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<Map<String, String>> wrongState(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }

    private Booking require(String bookingRef) {
        return bookings.find(bookingRef)
                .orElseThrow(() -> new IllegalArgumentException("No booking " + bookingRef));
    }

    private static Map<String, Object> view(Booking b) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("bookingRef", b.bookingRef);
        view.put("cpOrderId", b.cpOrderId);
        view.put("status", b.status);
        view.put("version", b.version);
        view.put("lastVersion", b.counter);
        view.put("cancelledBy", b.cancelledBy);
        view.put("roomId", b.roomId);
        view.put("checkIn", b.checkIn.toString());
        view.put("checkOut", b.checkOut.toString());
        view.put("quantity", b.quantity);
        view.put("returnPayout", b.payout);
        return view;
    }
}
