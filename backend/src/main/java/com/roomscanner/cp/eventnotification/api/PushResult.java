package com.roomscanner.cp.eventnotification.api;

/** What happened to a push (#35 §5). */
public enum PushResult {
    /** At least one open connection took the notice. It doesn't prove that the customer saw it. */
    ACCEPTED,
    /** No open connection. Nothing more to do: the notice is in the inbox. */
    OFFLINE,
    /** A technical problem. Try again later. */
    RETRY
}
