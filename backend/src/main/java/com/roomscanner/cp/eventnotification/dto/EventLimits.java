package com.roomscanner.cp.eventnotification.dto;

/** The longest admin texts for a regional event, in characters (data dictionary § regional_event). */
public final class EventLimits {

    public static final int NAME = 200;
    public static final int LOCATION = 300;
    public static final int DESCRIPTION = 4000;

    private EventLimits() {
    }
}
