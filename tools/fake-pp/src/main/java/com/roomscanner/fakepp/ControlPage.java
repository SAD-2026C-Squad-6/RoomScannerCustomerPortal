package com.roomscanner.fakepp;

import java.util.LinkedHashMap;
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
 * The control page (plan §5), on {@code 127.0.0.1:8099} only: the state, the modes and one booking. The buttons that
 * send PP's own messages (outcomes, payouts, rating requests) come with #119.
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

    ControlPage(Modes modes, Requests requests, Catalogue catalogue, Stock stock, Bookings bookings,
            SeedBookings seed) {
        this.bookings = bookings;
        this.seed = seed;
        this.modes = modes;
        this.requests = requests;
        this.catalogue = catalogue;
        this.stock = stock;
    }

    @GetMapping("/state")
    Map<String, Object> state() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("fake", true);
        state.put("reply", modes.reply().label());
        state.put("replyTwice", modes.replyTwice());
        state.put("emptyResults", modes.emptyResults() ? "on" : "off");
        state.put("createError", modes.createError());
        state.put("seedDate", seed.seedDate().toString());
        state.put("savedReplies", requests.savedCount());
        state.put("quotes", catalogue.quoteCount());
        state.put("heldBookings", stock.heldCount());
        state.put("bookings", bookings.all().size());
        return state;
    }

    /** For example {@code POST /fake/mode?reply=slow} or {@code ?emptyResults=on}. Unset values stay as they are. */
    @PostMapping("/mode")
    Map<String, Object> mode(@RequestParam(required = false) String reply,
            @RequestParam(required = false) Boolean replyTwice,
            @RequestParam(required = false) String emptyResults,
            @RequestParam(required = false) String createError) {
        Modes.Reply parsedReply = reply == null ? null : Modes.Reply.parse(reply);
        Boolean parsedEmpty = emptyResults == null ? null : Modes.onOff(emptyResults);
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
        return state();
    }

    /** One booking as the fake has it, for example {@code GET /fake/bookings/bkg_seed_b07}. */
    @GetMapping("/bookings/{bookingRef}")
    ResponseEntity<Map<String, Object>> booking(@PathVariable String bookingRef) {
        return bookings.find(bookingRef).map(b -> {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("bookingRef", b.bookingRef);
            view.put("cpOrderId", b.cpOrderId);
            view.put("status", b.status);
            view.put("version", b.version);
            view.put("roomId", b.roomId);
            view.put("checkIn", b.checkIn.toString());
            view.put("checkOut", b.checkOut.toString());
            view.put("quantity", b.quantity);
            view.put("returnPayout", b.payout);
            return ResponseEntity.ok(view);
        }).orElse(ResponseEntity.notFound().build());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> badValue(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }
}
