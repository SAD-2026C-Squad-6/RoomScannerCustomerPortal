package com.roomscanner.cp.eventnotification.api;

import java.util.List;
import java.util.UUID;

/**
 * The Provider Portal's suggestions for a favourited event (#35 §4).
 *
 * @param favoriteId from our own request, never from the Provider Portal's answer
 * @param eventVersion the event's version when we asked; a late answer for an older version is dropped
 * @param providers 0 to 2; an empty list still creates a notice
 */
public record EventSuggestionNotice(UUID favoriteId, long eventVersion, List<SuggestedProvider> providers) {}
