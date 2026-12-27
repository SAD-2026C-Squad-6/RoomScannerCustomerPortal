package com.roomscanner.fakepp;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The control page (plan §5), on {@code 127.0.0.1:8099} only. Part A has the state and the modes; the buttons that
 * send PP's own messages (outcomes, payouts, rating requests) come with #118 part B.
 */
@RestController
@RequestMapping("/fake")
class ControlPage {

    private final Modes modes;
    private final Requests requests;
    private final Catalogue catalogue;
    private final Stock stock;

    ControlPage(Modes modes, Requests requests, Catalogue catalogue, Stock stock) {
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
        state.put("savedReplies", requests.savedCount());
        state.put("quotes", catalogue.quoteCount());
        state.put("heldBookings", stock.heldCount());
        return state;
    }

    /** For example {@code POST /fake/mode?reply=slow} or {@code ?emptyResults=on}. Unset values stay as they are. */
    @PostMapping("/mode")
    Map<String, Object> mode(@RequestParam(required = false) String reply,
            @RequestParam(required = false) Boolean replyTwice,
            @RequestParam(required = false) String emptyResults) {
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
        return state();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> badValue(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }
}
