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
        assertThat(requests.takeDue()).isPresent();
        assertThat(secondsToNextStep(id)).isEqualTo(3);
        makeDue(id);
        assertThat(requests.takeDue()).isPresent();
        assertThat(secondsToNextStep(id)).isEqualTo(9);
        makeDue(id);
        assertThat(requests.takeDue()).isPresent();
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
        SavedRequest first = requests.save(id, "catalogue.search", "SEARCH",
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

    private UUID save() {
        UUID id = UUID.randomUUID();
        requests.save(id, "catalogue.search", "SEARCH", "{}");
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
