package com.roomscanner.cp.eventnotification.api;

import com.roomscanner.cp.shared.dto.ProviderType;
import com.roomscanner.cp.shared.dto.RoomType;
import com.roomscanner.cp.shared.money.Money;
import java.math.BigDecimal;

/**
 * A place to stay that the Provider Portal suggests for an event.
 *
 * @param providerId the Provider Portal's own id, kept as plain text
 * @param overallRating null = no ratings yet
 */
public record SuggestedProvider(
        String providerId,
        String name,
        String logoUrl,
        ProviderType type,
        BigDecimal overallRating,
        Money pricePerNight,
        String roomName,
        RoomType roomType) {}
