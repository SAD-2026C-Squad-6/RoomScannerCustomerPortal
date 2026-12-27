package com.roomscanner.fakepp;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * The fake's test data, read once from {@code fixtures/*.json}, so anyone can change it without touching code. The
 * providers and room ids are the backend stub's (Team 11's answer B1 of 21 Dec); every price is in US cents.
 */
record Fixtures(List<City> cities, List<Provider> providers, List<DiscountPackage> packages) {

    record City(String cityId, String name, String countryCode, String timeZone) {
    }

    /** {@code overallRating} is null when the provider has no reviews yet; it ranks the providers for an event (5c). */
    record Provider(String providerId, String name, String type, String cityId, Double overallRating, int reviewCount,
            List<Room> rooms) {
    }

    /** {@code packageId} is null when the room has no Premium discount. */
    record Room(String roomId, String name, String roomType, int stock, long priceCents, List<String> amenities,
            String packageId) {
    }

    /** {@code value} is a percentage for PERCENT, whole cents for FIXED. */
    record DiscountPackage(String packageId, String name, String type, BigDecimal value, String currency,
            int version, LocalDate effectiveUntil) {
    }

    static Fixtures load(ObjectMapper json) {
        return new Fixtures(read(json, "cities", new TypeReference<>() {
        }), read(json, "providers", new TypeReference<>() {
        }), read(json, "packages", new TypeReference<>() {
        }));
    }

    Optional<City> city(String cityId) {
        return cities.stream().filter(c -> c.cityId().equals(cityId)).findFirst();
    }

    Optional<Provider> provider(String providerId) {
        return providers.stream().filter(p -> p.providerId().equals(providerId)).findFirst();
    }

    Optional<DiscountPackage> discountPackage(String packageId) {
        return packages.stream().filter(p -> p.packageId().equals(packageId)).findFirst();
    }

    private static <T> List<T> read(ObjectMapper json, String name, TypeReference<List<T>> type) {
        String path = "/fixtures/" + name + ".json";
        try (InputStream in = Fixtures.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + path);
            }
            return json.readValue(in, type);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
