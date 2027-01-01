package com.roomscanner.cp.shared.partner.kafka;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

/**
 * Checks PP's answers against {@code Team12_API_Contract_External.md} §4, 6c, 7a, 7c and 7d, so a customer never sees half
 * a room or a wrong price. It reads the JSON itself: Jackson would quietly turn a missing number into 0, 70.5 into 70
 * and a date with a time into a date. What only the order can know (does the quote fit what was asked, does the total
 * add up, are these the paid rooms) stays in the booking module.
 *
 * <p>An answer that breaks the contract is refused as a whole. Only a room whose price PP doesn't know is taken out of the
 * answer, and the rest counts.
 */
final class AnswerCheck {

    private static final Logger log = LoggerFactory.getLogger(AnswerCheck.class);

    /** Every price is in US cents (CP and Team 11 agreed on one currency). */
    private static final String CURRENCY = "USD";
    /** Capitals are the same id. Jackson also reads the 16 bytes as Base64. */
    private static final Pattern ID = Pattern.compile("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");

    private static final Pattern YEAR_FIRST = Pattern.compile("\\d{4}-");

    private AnswerCheck() {
    }

    static void cities(JsonNode data) {
        each(data, "cities", city -> texts(city, "cityId", "name", "countryCode", "timeZone"));
    }

    static void search(JsonNode data) {
        data.path("providers").forEach(provider -> leaveOutRoomsWithoutPrice(provider, "roomSummaries"));
        if (data.path("providers") instanceof ArrayNode providers) {
            // Nobody can book a hotel without rooms, and its card would have no price.
            providers.removeIf(provider -> provider.path("roomSummaries") instanceof ArrayNode rooms && rooms.isEmpty());
        }
        each(data, "providers", provider -> {
            texts(provider, "providerId", "name", "type");
            optionalText(provider, "logoUrl");
            JsonNode rating = provider.path("overallRating");
            require(isEmpty(rating) || rating.isNumber(), "overallRating");
            textList(provider, "amenities");
            textList(provider, "roomTypes");
            each(provider, "roomSummaries", room -> {
                texts(room, "roomId", "roomType");
                wholeNumber(room, "quantityAvailable");
                money(room, "pricePerNight");
            });
        });
        optionalText(data, "nextCursor");
    }

    static void rooms(JsonNode data) {
        leaveOutRoomsWithoutPrice(data, "rooms");
        each(data, "rooms", room -> {
            texts(room, "roomId", "branchId", "name");
            wholeNumber(room, "quantityAvailable");
            money(room, "pricePerNight");
            textList(room, "images");
            textList(room, "amenities");
            JsonNode discount = room.path("premiumDiscount");
            if (!isEmpty(discount)) {
                premiumDiscount(discount);
            }
        });
        optionalText(data, "nextCursor");
    }

    static void quote(JsonNode data) {
        texts(data, "quoteId", "roomId", "providerId", "timeZone", "expiresAt");
        // Still open with Team 11, so only their form is checked here. The order refuses a quote without them.
        optionalText(data, "providerName");
        optionalText(data, "roomName");
        optionalText(data, "roomType");
        if (!isEmpty(data.path("images"))) {
            textList(data, "images");
        }
        wholeNumber(data, "nights");
        wholeNumber(data, "quantityAvailable");
        JsonNode price = data.path("price");
        money(price, "subtotal");
        money(price, "discount");
        money(price, "total");
        JsonNode policy = data.path("discountPolicy");
        if (!isEmpty(policy)) {
            texts(policy, "packageId");
            wholeNumber(policy, "version");
        }
    }

    /** The answer to {@code booking.create}. */
    static void booking(JsonNode data) {
        texts(data, "bookingRef", "cpOrderId", "bookingStatus", "paymentRef");
        wholeNumber(data, "version");
        wholeNumber(data.path("inventory"), "reserved");
    }

    /** The answer to {@code booking.cancel}. Which values fit our booking is up to the booking module. */
    static void cancellation(JsonNode data) {
        texts(data, "bookingRef", "bookingStatus", "cancelledBy", "cancelledAt", "originalPaymentRef");
        wholeNumber(data, "version");
        JsonNode payout = data.path("returnPayout");
        require(payout.isObject(), "returnPayout");
        texts(payout, "status");
        // May be null, but not left out: this answer counts once, so a value that is missing now would never come.
        for (String field : List.of("payoutRef", "failureReason")) {
            require(payout.has(field), "returnPayout." + field);
            optionalText(payout, field);
        }
        money(payout, "amount");
    }

    /** The answer to {@code booking.eligibility.get} (6c). The review module checks what the values say. */
    static void eligibility(JsonNode data) {
        texts(data, "bookingRef", "timeZone");
        id(data, "customerId");
        id(data, "providerId");
        require(ZoneId.getAvailableZoneIds().contains(data.path("timeZone").asString()), "timeZone");
        time(data, "eligibleFrom", LocalDate::parse);
        time(data, "checkedAt", Instant::parse);
        require(data.path("eligible").isBoolean(), "eligible");
        require(data.has("reason"), "reason"); // null for a yes, but never left out
        optionalText(data, "reason");
    }

    /**
     * PP sends the price and the number of free rooms as null while it doesn't know them, and nobody can book such a
     * room. A field that isn't there at all still breaks the contract.
     */
    private static void leaveOutRoomsWithoutPrice(JsonNode parent, String field) {
        if (parent.path(field) instanceof ArrayNode rooms) {
            int sent = rooms.size();
            rooms.removeIf(room -> room.path("pricePerNight").isNull() || room.path("quantityAvailable").isNull());
            if (rooms.size() < sent) {
                log.info("Left out {} of {} rooms in PP's answer: no price or no number of free rooms", sent - rooms.size(),
                        sent);
            }
        }
    }

    private static void premiumDiscount(JsonNode discount) {
        texts(discount, "packageId", "name");
        JsonNode value = discount.path("value");
        switch (discount.path("type").asString("")) {
            case "PERCENT" -> require(value.isNumber() && value.asDouble() >= 0 && value.asDouble() <= 100,
                    "premiumDiscount.value");
            case "FIXED" -> {
                wholeNumber(discount, "value");
                require(CURRENCY.equals(discount.path("currency").asString("")), "premiumDiscount.currency");
            }
            default -> require(false, "premiumDiscount.type");
        }
        optionalText(discount, "effectiveUntil");
    }

    private static void money(JsonNode parent, String field) {
        JsonNode money = parent.path(field);
        wholeNumber(money, "amount");
        require(CURRENCY.equals(money.path("currency").asString("")), field + ".currency");
    }

    /** Zero or more, and not written as text or with decimals. */
    private static void wholeNumber(JsonNode parent, String field) {
        JsonNode value = parent.path(field);
        require(value.isIntegralNumber() && value.canConvertToLong() && value.asLong() >= 0, field);
    }

    private static void texts(JsonNode parent, String... fields) {
        for (String field : fields) {
            require(isText(parent.path(field)), field);
        }
    }

    private static void id(JsonNode parent, String field) {
        JsonNode value = parent.path(field);
        require(value.isString() && ID.matcher(value.asString()).matches(), field);
    }

    /**
     * Exactly the form that {@code parse} reads: a date without a time, or a moment with its time zone. The year has four
     * digits, although Java also reads "+10000".
     */
    private static void time(JsonNode parent, String field, Function<String, ?> parse) {
        texts(parent, field);
        String value = parent.path(field).asString();
        require(YEAR_FIRST.matcher(value).lookingAt(), field);
        try {
            parse.apply(value);
        } catch (DateTimeException e) {
            require(false, field);
        }
    }

    private static void optionalText(JsonNode parent, String field) {
        JsonNode value = parent.path(field);
        require(isEmpty(value) || value.isString() && !PartnerInbox.hasZero(value.asString()), field);
    }

    private static void textList(JsonNode parent, String field) {
        JsonNode list = parent.path(field);
        require(list.isArray() && list.valueStream().allMatch(AnswerCheck::isText), field);
    }

    private static void each(JsonNode parent, String field, Consumer<JsonNode> check) {
        JsonNode list = parent.path(field);
        require(list.isArray(), field);
        list.forEach(check);
    }

    /** Without a zero character: we save most answers, and PostgreSQL can't save that one. */
    private static boolean isText(JsonNode value) {
        return value.isString() && !value.asString().isBlank() && !PartnerInbox.hasZero(value.asString());
    }

    private static boolean isEmpty(JsonNode value) {
        return value.isMissingNode() || value.isNull();
    }

    private static void require(boolean fits, String field) {
        if (!fits) {
            throw new BadPartnerMessageException("the field " + field + " is missing or wrong");
        }
    }
}
