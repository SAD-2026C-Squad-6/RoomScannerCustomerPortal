package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.roomscanner.cp.eventnotification.api.DueFavorite;
import com.roomscanner.cp.eventnotification.api.EventApi;
import com.roomscanner.cp.eventnotification.api.EventStatus;
import com.roomscanner.cp.eventnotification.api.NotifiableFavorite;
import com.roomscanner.cp.eventnotification.api.NotificationApi;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

/** What the Reminder scheduler sees when a send can't be made (#132). */
class EventMessagesTest {

    private final SavedRequests requests = mock(SavedRequests.class);
    private final PartnerSender sender = mock(PartnerSender.class);
    private final EventApi events = mock(EventApi.class);
    private final EventMessages messages = new EventMessages(requests, new PartnerMessages(JsonMapper.builder().build()),
            sender, events, mock(NotificationApi.class), JsonMapper.builder().build(),
            mock(PlatformTransactionManager.class));

    private final UUID favorite = UUID.randomUUID();
    private final Instant startsAt = Instant.parse("2027-04-11T17:00:00Z");
    private final DueFavorite due = new DueFavorite(favorite, UUID.randomUUID(), UUID.randomUUID(), "VN-VTR", startsAt,
            startsAt.plusSeconds(86_400), EventStatus.PUBLISHED, 2, 2);

    @Test
    void whenTheBrokerDoesNotTakeItTheRequestIsDeletedAndTheSchedulerTriesAgainLater() {
        when(events.findNotifiable(eq(favorite), any())).thenReturn(Optional.of(notifiable(2)));
        when(requests.saveKeptForSending(any(), anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(call -> new SavedRequests.SavedRequest(call.getArgument(0), EventMessages.FAVORITED, "event", "{}"));
        when(sender.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new KafkaException("down")));

        assertThatThrownBy(() -> messages.send(due)).isInstanceOf(IllegalStateException.class);
        verify(requests).forget(any());
    }

    @Test
    void anEventEditedMeanwhileIsNotSent() {
        when(events.findNotifiable(eq(favorite), any())).thenReturn(Optional.of(notifiable(3)));

        assertThatThrownBy(() -> messages.send(due)).isInstanceOf(IllegalStateException.class);
        verify(requests, never()).saveKeptForSending(any(), anyString(), anyString(), anyString(), anyString());
        verify(sender, never()).send(anyString(), anyString(), anyString());
    }

    private NotifiableFavorite notifiable(long version) {
        return new NotifiableFavorite(favorite, due.customerId(), due.eventId(), version, "Festival", "VN-VTR",
                "Somewhere", startsAt);
    }
}
