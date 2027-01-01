package com.roomscanner.cp.shared.partner.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.TestcontainersConfiguration;
import com.roomscanner.cp.shared.partner.kafka.SavedRequests.SavedRequest;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** The saved requests on a real PostgreSQL: when each one is sent again, and when it stops. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, SavedRequests.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SavedRequestsTest {

    @Autowired SavedRequests requests;
    @Autowired JdbcClient jdbc;
    @Autowired PlatformTransactionManager transactions;

    @BeforeEach
    void empty() {
        jdbc.sql("DELETE FROM kafka_request").update();
    }

    @Test
    void anUnansweredReadIsSentAgainThreeTimesAfter1And3And9SecondsAndThenStops() {
        UUID id = save();
        assertThat(secondsToNextStep(id)).isEqualTo(6); // the 5 s wait, then 1 s
        assertThat(requests.takeDue()).as("not due yet").isEmpty();

        makeDue(id);
        resend(id);
        assertThat(secondsToNextStep(id)).isEqualTo(3);
        makeDue(id);
        resend(id);
        assertThat(secondsToNextStep(id)).isEqualTo(9);
        makeDue(id);
        resend(id);
        assertThat(secondsToNextStep(id)).as("the last one gets the 5 s wait too").isEqualTo(5);

        assertThat(requests.giveUp()).as("still waiting for the last one").isEmpty();
        makeDue(id);
        assertThat(requests.takeDue()).as("no fourth resend").isEmpty();
        assertThat(requests.giveUp()).containsExactly(id);
        assertThat(status(id)).isEqualTo("FAILED");
        assertThat(jdbc.sql("SELECT attempt_count FROM kafka_request").query(Integer.class).single()).isEqualTo(4);
    }

    @Test
    void aResendIsExactlyTheTextThatWasSentFirst() {
        UUID id = UUID.randomUUID();
        SavedRequest first = requests.save(id, "catalogue.search", "SEARCH", id.toString(),
                "{\"operation\":\"catalogue.search\",  \"b\":1,\"a\":{\"z\":null,\"keyword\":\"phòng đôi\"}}");
        makeDue(id);

        assertThat(requests.takeDue()).contains(first);
    }

    @Test
    void anAnsweredRequestIsNeverSentAgain() {
        UUID id = save();

        assertThat(requests.markReplied(id, "catalogue.search")).isTrue();
        makeDue(id);

        assertThat(requests.takeDue()).isEmpty();
        assertThat(requests.giveUp()).isEmpty();
        assertThat(status(id)).isEqualTo("REPLIED");
    }

    @Test
    void aSecondReplyALateReplyAndAnUnknownReplyChangeNothing() {
        UUID answered = save();
        requests.markReplied(answered, "catalogue.search");
        UUID failed = save();
        jdbc.sql("UPDATE kafka_request SET status = 'FAILED' WHERE request_id = ?").param(failed).update();

        assertThat(requests.markReplied(answered, "catalogue.search")).isFalse();
        assertThat(requests.markReplied(failed, "catalogue.search")).isFalse();
        assertThat(requests.markReplied(UUID.randomUUID(), "catalogue.search")).isFalse();
        assertThat(status(failed)).isEqualTo("FAILED");
    }

    @Test
    void askingThePartnerInsideAnOpenTransactionIsRefused() {
        // The caller would hold a database connection for up to 5 s, and the reply couldn't find the unsaved row.
        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(open -> save()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    /** At once, then after 6, 3 and 9 s, then every minute: 64 sends, about an hour of running (#117 part 3, D3). */
    @Test
    void aBookingIsSentAgainForAboutAnHour() {
        UUID id = saveBooking("order-1");
        for (int seconds : new int[] {6, 3, 9, 60, 60}) {
            assertThat(requests.takeDue()).hasValueSatisfying(sent -> assertThat(sent.key()).isEqualTo("order-1"));
            requests.sent(id);
            assertThat(secondsToNextStep(id)).isEqualTo(seconds);
            assertThat(requests.takeDue()).as("not due yet").isEmpty();
            makeDue(id);
        }
        assertThat(requests.giveUpKept(BookingMessages.CREATE)).as("send 5 of 64").isEmpty();

        sentTimes(id, 63);
        assertThat(requests.takeDue()).as("send 64").isPresent();
        requests.sent(id);
        assertThat(requests.giveUpKept(BookingMessages.CREATE)).as("the last send waits a minute too").isEmpty();
        makeDue(id);
        assertThat(requests.takeDue()).as("no send 65").isEmpty();
        assertThat(requests.giveUp()).as("questions only").isEmpty();
        assertThat(requests.giveUpKept(BookingMessages.CREATE)).hasValueSatisfying(it -> assertThat(it.key()).isEqualTo("order-1"));
        assertThat(status(id)).isEqualTo("FAILED");
        assertThat(requests.giveUpKept(BookingMessages.CREATE)).isEmpty();
    }

    /** event.favorited (#132): kept for an hour like a booking, sent under its eventId, answered by the favourite. */
    @Test
    void anEventRequestGoesOutUnderItsEventIdAndIsKeptForAnHour() {
        UUID id = UUID.randomUUID();
        SavedRequest first = requests.saveKeptForSending(id, EventMessages.FAVORITED, "EVENT_FAVORITE", "fav-1/3",
                "{\"operation\":\"event.favorited\",\"data\":{\"eventId\":\"event-9\",\"cityId\":\"VN-VTR\"}}");
        assertThat(first.key()).as("the Kafka key of contract 5c").isEqualTo("event-9");
        assertThat(secondsToNextStep(id)).as("counted as the first send").isEqualTo(6);

        makeDue(id);
        assertThat(requests.takeDue()).contains(first);
        sentTimes(id, 64);
        makeDue(id);
        assertThat(requests.giveUp()).as("not a question").isEmpty();
        assertThat(requests.giveUpKept(BookingMessages.CREATE)).as("not a booking").isEmpty();
        assertThat(requests.giveUpKept(EventMessages.FAVORITED))
                .hasValueSatisfying(it -> assertThat(it.key()).isEqualTo("fav-1/3"));
        assertThat(requests.answerKept(id, EventMessages.FAVORITED)).as("a late answer still counts").contains("fav-1/3");
    }

    @Test
    void anEventRequestTheBrokerDidNotTakeIsForgotten() {
        UUID id = UUID.randomUUID();
        requests.saveKeptForSending(id, EventMessages.FAVORITED, "EVENT_FAVORITE", "fav-1/3",
                "{\"data\":{\"eventId\":\"event-9\"}}");
        requests.forget(id);
        assertThat(jdbc.sql("SELECT count(*) FROM kafka_request").query(Long.class).single()).isZero();
    }

    /** The backend stopped between taking the last send and doing it: after the restart it is still to be sent. */
    @Test
    void aSendWeTookButNeverMadeCostsNoTry() {
        UUID id = saveBooking("order-1");
        sentTimes(id, 63);
        SavedRequest taken = requests.takeDue().orElseThrow();
        assertThat(requests.takeDue()).as("nobody else sends it meanwhile").isEmpty();
        assertThat(secondsToNextStep(id)).isEqualTo(30);

        makeDue(id);

        assertThat(requests.giveUpKept(BookingMessages.CREATE)).as("send 64 was never made").isEmpty();
        assertThat(requests.takeDue()).as("the same message, with the same ids").contains(taken);
        requests.sent(id);
        makeDue(id);
        assertThat(requests.takeDue()).isEmpty();
        assertThat(requests.giveUpKept(BookingMessages.CREATE)).isPresent();
    }

    @Test
    void aFailedSendCostsAQuestionATryButNotABooking() {
        UUID booking = saveBooking("order-1");
        UUID question = save();

        requests.notSent(booking);
        requests.notSent(question);

        assertThat(attempts(booking)).isZero();
        assertThat(attempts(question)).as("the first send, and this one").isEqualTo(2);
        assertThat(status(booking)).isEqualTo("PENDING");
        assertThat(requests.takeDue()).as("not at once: Kafka is still down").isEmpty();
        makeDue(booking);
        assertThat(requests.takeDue()).isPresent();
    }

    @Test
    void anAnswerThatWasFasterThanOurNoteOfTheSendStays() {
        UUID id = saveBooking("order-1");
        requests.takeDue();
        requests.answerKept(id, "booking.create");

        requests.sent(id);
        requests.notSent(id);

        assertThat(status(id)).isEqualTo("REPLIED");
        makeDue(id);
        assertThat(requests.takeDue()).isEmpty();
    }

    @Test
    void aBookingIsSentExactlyAsItWasSaved() {
        saveBooking("order-1");
        SavedRequest first = requests.takeDue().orElseThrow();
        makeDue(first.requestId());
        assertThat(requests.takeDue()).contains(first);
    }

    @Test
    void anAnswerNamesTheOrderAndStopsTheResendsEvenAfterWeGaveUp() {
        UUID id = saveBooking("order-1");
        assertThat(requests.answerKept(id, "booking.cancel")).as("another operation").isEmpty();
        assertThat(requests.answerKept(UUID.randomUUID(), "booking.create")).isEmpty();

        assertThat(requests.answerKept(id, "booking.create")).contains("order-1");
        assertThat(status(id)).isEqualTo("REPLIED");
        makeDue(id);
        assertThat(requests.takeDue()).isEmpty();
        assertThat(requests.answerKept(id, "booking.create")).as("a repeated answer").contains("order-1");

        UUID late = saveBooking("order-2");
        sentTimes(late, 64);
        makeDue(late);
        assertThat(requests.giveUpKept(BookingMessages.CREATE)).isPresent();
        assertThat(requests.answerKept(late, "booking.create")).contains("order-2");
        assertThat(status(late)).isEqualTo("REPLIED");
    }

    /** Sent like a booking, but a repeated answer is not used: it could close the customer's next request. */
    @Test
    void aCancellationIsKeptToo() {
        UUID id = saveKept("booking.cancel", "order-1");
        sentTimes(id, 4);
        makeDue(id);
        assertThat(requests.giveUp()).as("questions only").isEmpty();
        assertThat(requests.takeDue()).hasValueSatisfying(it ->
                assertThat(it.operation()).isEqualTo("booking.cancel"));
        requests.sent(id);
        assertThat(secondsToNextStep(id)).isEqualTo(60);

        sentTimes(id, 64);
        makeDue(id);
        assertThat(requests.giveUpKept(BookingMessages.CANCEL)).hasValueSatisfying(it ->
                assertThat(it.operation()).isEqualTo("booking.cancel"));
        assertThat(requests.firstAnswerKept(id, "booking.create")).as("another operation").isEmpty();
        assertThat(requests.firstAnswerKept(id, "booking.cancel")).as("a late answer").contains("order-1");
        assertThat(status(id)).isEqualTo("REPLIED");
        assertThat(requests.firstAnswerKept(id, "booking.cancel")).as("a repeated answer").isEmpty();

        jdbc.sql("UPDATE kafka_request SET last_sent_at = now() - interval '8 days'").update();
        assertThat(requests.deleteOldQuestions()).isZero();
    }

    @Test
    void aBookingIsOnlySavedInsideTheTransactionOfItsPayment() {
        assertThatThrownBy(() -> requests.saveKept(UUID.randomUUID(), "booking.create", "BOOKING_ORDER", "k", "{}"))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void finishedQuestionsAreDeletedAfterAWeekAndBookingsAreKept() {
        UUID answered = save();
        requests.markReplied(answered, "catalogue.search");
        UUID dropped = save();
        jdbc.sql("UPDATE kafka_request SET status = 'FAILED' WHERE request_id = ?").param(dropped).update();
        UUID booking = saveBooking("order-1");
        requests.answerKept(booking, "booking.create");
        UUID open = save();
        jdbc.sql("UPDATE kafka_request SET last_sent_at = now() - interval '8 days'").update();
        UUID recent = save();
        requests.markReplied(recent, "catalogue.search");
        jdbc.sql("UPDATE kafka_request SET last_sent_at = now() - interval '6 days' WHERE request_id = ?")
                .param(recent).update();

        assertThat(requests.deleteOldQuestions()).isEqualTo(2);

        assertThat(jdbc.sql("SELECT request_id FROM kafka_request").query(UUID.class).list())
                .containsExactlyInAnyOrder(booking, open, recent);
    }

    private UUID saveBooking(String key) {
        return saveKept("booking.create", key);
    }

    private UUID saveKept(String operation, String key) {
        UUID id = UUID.randomUUID();
        new TransactionTemplate(transactions).executeWithoutResult(open ->
                requests.saveKept(id, operation, "BOOKING_ORDER", key, "{\"b\":1,  \"a\":2}"));
        return id;
    }

    private void resend(UUID id) {
        assertThat(requests.takeDue()).isPresent();
        requests.sent(id);
    }

    private int attempts(UUID id) {
        return jdbc.sql("SELECT attempt_count FROM kafka_request WHERE request_id = ?").param(id).query(Integer.class)
                .single();
    }

    private void sentTimes(UUID id, int times) {
        jdbc.sql("UPDATE kafka_request SET attempt_count = ?, last_sent_at = now() WHERE request_id = ?")
                .params(times, id).update();
    }

    private UUID save() {
        UUID id = UUID.randomUUID();
        requests.save(id, "catalogue.search", "SEARCH", id.toString(), "{}");
        return id;
    }

    private void makeDue(UUID id) {
        jdbc.sql("UPDATE kafka_request SET next_retry_at = now() - interval '1 second' WHERE request_id = ?")
                .param(id).update();
    }

    private long secondsToNextStep(UUID id) {
        return jdbc.sql("SELECT round(extract(epoch FROM next_retry_at - last_sent_at)) FROM kafka_request "
                + "WHERE request_id = ?").param(id).query(Long.class).single();
    }

    private String status(UUID id) {
        return jdbc.sql("SELECT status FROM kafka_request WHERE request_id = ?").param(id).query(String.class).single();
    }
}
