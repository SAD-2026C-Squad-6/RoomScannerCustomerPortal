package com.roomscanner.fakepp;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.fakepp.EventSuggestions.Favorited;
import com.roomscanner.fakepp.EventSuggestions.Notification;
import com.roomscanner.fakepp.EventSuggestions.Suggestion;
import org.junit.jupiter.api.Test;

class EventSuggestionsTest {

    private final Modes modes = new Modes("normal", false, "off");
    private final EventSuggestions events = new EventSuggestions(TestData.fixtures(), modes);
    private static final EventSuggestions.EventInfo EVENT = new EventSuggestions.EventInfo("Jazz night", "Fed Square",
            java.time.Instant.parse("2027-02-01T09:00:00Z"), java.time.Instant.parse("2027-02-01T12:00:00Z"));

    /** The ratings are the ones of CP's test reviews (seed data), so search, details and suggestions agree. */
    @Test
    void theBestRatedComeFirstAndUnratedOnesOnlyFillTheGaps() {
        Notification hcm = events.suggest(new Favorited("e1", "VN-HCM", "u1", EVENT));
        Notification sydney = events.suggest(new Favorited("e2", "AU-SYD", "u1", EVENT));
        Notification melbourne = events.suggest(new Favorited("e3", "AU-MEL", "u1", EVENT));

        assertThat(hcm.providers()).extracting(Suggestion::name)
                .containsExactly("Ben Thanh Guesthouse", "Saigon River Boutique"); // 4.3 before 4.0
        assertThat(sydney.providers()).extracting(Suggestion::overallRating).containsExactly(4.3, 3.7);
        assertThat(melbourne.providers()).extracting(Suggestion::overallRating).containsExactly((Double) null);
    }

    @Test
    void eachProviderShowsItsCheapestRoomAtTheBasePrice() {
        Suggestion saigon = events.suggest(new Favorited("e1", "VN-HCM", "u1", EVENT)).providers().stream()
                .filter(provider -> provider.name().equals("Saigon River Boutique")).findFirst().orElseThrow();

        assertThat(saigon.roomName()).isEqualTo("Single/Twin Bed");
        assertThat(saigon.pricePerNight().amount()).isEqualTo(7000);
    }

    @Test
    void emptyResultsModeSendsNoProviders() {
        modes.setEmptyResults(true);

        assertThat(events.suggest(new Favorited("e1", "VN-HCM", "u1", EVENT)).providers()).isEmpty();
    }
}
