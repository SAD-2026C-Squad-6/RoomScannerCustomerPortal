package com.roomscanner.cp.bookingpayment.service;

import com.roomscanner.cp.shared.money.Money;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Stripe for tests: like the real one, the same key gives the same page, and only an open page can be closed. */
public class FakeGateway implements PaymentGateway {

    public final List<PageRequest> opened = new CopyOnWriteArrayList<>();
    public final Map<String, PageState> pages = new ConcurrentHashMap<>();
    public volatile boolean down;
    /** Runs while a page is being closed, before the answer: "the customer pays at that very moment". */
    public volatile Runnable whileClosing = () -> { };

    public void reset() {
        opened.clear();
        pages.clear();
        down = false;
        whileClosing = () -> { };
    }

    public void pay(String sessionId, String ref, long amount, Instant paidAt) {
        pages.put(sessionId, PageState.paid(ref, new Money(amount, "USD"), paidAt));
    }

    @Override
    public Page open(PageRequest request) {
        check();
        opened.add(request);
        String id = "cs_test_" + request.idempotencyKey();
        pages.putIfAbsent(id, PageState.open("https://stripe.example/" + id));
        return new Page(id, "https://stripe.example/" + id);
    }

    /** A page that another request opened. */
    public void openPage(String sessionId) {
        pages.put(sessionId, PageState.open("https://stripe.example/" + sessionId));
    }

    @Override
    public PageState read(String sessionId) {
        check();
        return pages.get(sessionId);
    }

    @Override
    public PageState close(String sessionId) {
        check();
        whileClosing.run();
        return pages.compute(sessionId, (id, p) -> p.status() == Status.OPEN ? PageState.expired() : p);
    }

    private void check() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new AssertionError("a transaction is open during a call to Stripe");
        }
        if (down) {
            throw new GatewayUnavailable("down", null);
        }
    }
}
