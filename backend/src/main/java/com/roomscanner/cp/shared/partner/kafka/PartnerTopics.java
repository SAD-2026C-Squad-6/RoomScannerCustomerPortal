package com.roomscanner.cp.shared.partner.kafka;

/** The seven topics agreed with Team 11 (#37 §3). Each constant says who writes and who reads. */
public final class PartnerTopics {

    /** CP → PP: our requests. */
    public static final String PP_REQUESTS = "pp.requests";
    /** PP → CP: the replies to {@link #PP_REQUESTS}, except event suggestions. */
    public static final String PP_RESPONSES = "pp.responses";
    /** PP → CP: a booking was confirmed, cancelled or rejected. */
    public static final String BOOKING_OUTCOME = "booking.outcome";
    /** PP → CP: news about a return payout. */
    public static final String PAYOUT_STATUS = "payout.status";
    /** PP → CP: rating requests. */
    public static final String CP_REQUESTS = "cp.requests";
    /** CP → PP: rating replies, and "recorded" for outcomes and payouts. */
    public static final String CP_RESPONSES = "cp.responses";
    /** PP → CP: event suggestions. The only topic CP creates itself. */
    public static final String CP_EVENTS = "cp.events";

    private PartnerTopics() {
    }
}
