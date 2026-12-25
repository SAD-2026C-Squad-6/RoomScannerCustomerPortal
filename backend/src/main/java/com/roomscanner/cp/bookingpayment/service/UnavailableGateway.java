package com.roomscanner.cp.bookingpayment.service;

/** No Stripe key is set: the app still starts, and every payment is refused. It never grants anything. */
class UnavailableGateway implements PaymentGateway {

    @Override
    public Page open(PageRequest request) {
        throw refused();
    }

    @Override
    public PageState read(String sessionId) {
        throw refused();
    }

    @Override
    public PageState close(String sessionId) {
        throw refused();
    }

    private static GatewayUnavailable refused() {
        return new GatewayUnavailable("STRIPE_SECRET_KEY is not set", null);
    }
}
