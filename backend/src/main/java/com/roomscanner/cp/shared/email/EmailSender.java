package com.roomscanner.cp.shared.email;

import java.util.Map;

/** Sends an email (#35 §6). Shared, so Account can use it for the activation email. */
public interface EmailSender {

    /** True when delivery is known to be impossible before a send is attempted. No network probe. */
    default boolean deliveryUnconfigured() { return false; }

    /** Fills the template with {@code data} and sends it to the address {@code to}. Throws when it can't be sent. */
    void send(String to, EmailTemplate template, Map<String, String> data);
}
