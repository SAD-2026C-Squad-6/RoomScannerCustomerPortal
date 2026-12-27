package com.roomscanner.fakepp;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.fakepp.EventSuggestions.Favorited;
import com.roomscanner.fakepp.EventSuggestions.Notification;
import com.roomscanner.fakepp.EventSuggestions.Suggestion;
import org.junit.jupiter.api.Test;

class EventSuggestionsTest {

    private final Modes modes = new Modes("normal", false, "off");
    private final EventSuggestions events = new EventSuggestions(TestData.fixtures(), modes);

    @Test
    void theBestRatedComeFirstAndUnratedOnesOnlyFillTheGaps() {
        Notification hcm = events.suggest(new Favorited("e1", "VN-HCM", "u1", null));
        Notification sydney = events.suggest(new Favorited("e2", "AU-SYD", "u1", null));

        assertThat(hcm.providers()).extracting(Suggestion::overallRating).containsExactly(4.5, 4.2);
        assertThat(sydney.providers()).extracting(Suggestion::overallRating).containsExactly(4.8, null);
    }

    @Test
    void eachProviderShowsItsCheapestRoomAtTheBasePrice() {
        Suggestion saigon = events.suggest(new Favorited("e1", "VN-HCM", "u1", null)).providers().getFirst();

        assertThat(saigon.roomName()).isEqualTo("Single/Twin Bed");
        assertThat(saigon.pricePerNight().amount()).isEqualTo(7000);
    }

    @Test
    void emptyResultsModeSendsNoProviders() {
        modes.setEmptyResults(true);

        assertThat(events.suggest(new Favorited("e1", "VN-HCM", "u1", null)).providers()).isEmpty();
    }
}
