package com.roomscanner.cp.eventnotification.dto;

import com.roomscanner.cp.eventnotification.api.NotificationView;
import java.util.List;

/**
 * The contract's {@code Page<Notification>} (§9a). {@code nextCursor} is null on the last page. {@code total} counts
 * every notice that matches the filter, so with {@code unreadOnly=true} it is the number on the bell.
 */
public record NotificationPage(List<NotificationView> items, String nextCursor, long total) {
}
