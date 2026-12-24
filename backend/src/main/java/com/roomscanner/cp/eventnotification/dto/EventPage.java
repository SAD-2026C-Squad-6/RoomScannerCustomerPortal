package com.roomscanner.cp.eventnotification.dto;

import java.util.List;

/**
 * The contract's {@code Page<Event>}. {@code nextCursor} is null on the last page. {@code total} is always null here:
 * the pages load more by cursor and never show a total, so it is not counted.
 */
public record EventPage(List<EventResponse> items, String nextCursor, Long total) {
}
