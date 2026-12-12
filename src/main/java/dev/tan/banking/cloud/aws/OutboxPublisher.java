package dev.tan.banking.cloud.aws;

import dev.tan.banking.cloud.EventPublisherPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Profile({"aws-emulator", "azure"})
@ConditionalOnProperty(name = "banking.events.enabled", havingValue = "true")
public class OutboxPublisher {
    private static final int LEASE_SECONDS = 300;
    private final JdbcTemplate jdbc;
    private final EventPublisherPort publisher;
    private final String destination;
    private final int maxAttempts;
    private final int batchSize;
    private final TransactionTemplate transactionTemplate;
    private final String workerId = UUID.randomUUID().toString();

    public OutboxPublisher(JdbcTemplate jdbc, EventPublisherPort publisher,
            @Value("${banking.events.destination}") String destination,
            @Value("${banking.outbox.max-attempts:5}") int maxAttempts,
            @Value("${banking.outbox.batch-size:10}") int batchSize,
            PlatformTransactionManager transactionManager) {
        if (maxAttempts < 1 || batchSize < 1) throw new IllegalArgumentException("Outbox limits must be positive");
        this.jdbc = jdbc;
        this.publisher = publisher;
        this.destination = destination;
        this.maxAttempts = maxAttempts;
        this.batchSize = batchSize;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${banking.outbox.poll-delay-ms:5000}")
    public int publishPending() { return publishPendingTo(destination); }

    public int publishPendingTo(String destinationQueueUrl) {
        validateDestination(destinationQueueUrl);
        List<OutboxRow> events = transactionTemplate.execute(status -> claimBatch());
        if (events == null) return 0;
        for (OutboxRow event : events) publishOne(destinationQueueUrl, event);
        return events.size();
    }

    private List<OutboxRow> claimBatch() {
        return jdbc.query("""
                WITH picked AS (
                  SELECT id FROM outbox_events
                  WHERE (status = 'PENDING' AND next_attempt_at <= now())
                     OR (status = 'PUBLISHING' AND lease_until <= now())
                  ORDER BY occurred_at, id
                  FOR UPDATE SKIP LOCKED
                  LIMIT ?
                )
                UPDATE outbox_events e
                SET status='PUBLISHING', lease_owner=?, lease_until=now() + (? * interval '1 second')
                FROM picked WHERE e.id=picked.id
                RETURNING e.id, e.event_type, e.payload::text, e.attempts
                """, OutboxPublisher::mapRow, batchSize, workerId, LEASE_SECONDS);
    }

    private void publishOne(String destination, OutboxRow event) {
        try {
            publisher.publish(destination, event.id(), event.type(), event.payload());
            jdbc.update("""
                    UPDATE outbox_events SET status='PUBLISHED', published_at=now(), last_error=NULL,
                      lease_owner=NULL, lease_until=NULL
                    WHERE id=? AND status='PUBLISHING' AND lease_owner=?
                    """, event.id(), workerId);
        } catch (RuntimeException failure) {
            int attempts = event.attempts() + 1;
            String status = attempts >= maxAttempts ? "DEAD" : "PENDING";
            int backoffSeconds = Math.min(300, 1 << Math.min(attempts, 8));
            jdbc.update("""
                    UPDATE outbox_events
                    SET attempts=?, status=?, next_attempt_at=now() + (? * interval '1 second'), last_error=?,
                      lease_owner=NULL, lease_until=NULL
                    WHERE id=? AND status='PUBLISHING' AND lease_owner=?
                    """, attempts, status, backoffSeconds, truncate(failure.toString()), event.id(), workerId);
        }
    }

    private static void validateDestination(String destination) {
        boolean localQueue = destination.startsWith("https://127.0.0.1:9297/000000000000/");
        boolean eventHubName = destination.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,255}");
        if (!localQueue && !eventHubName)
            throw new IllegalArgumentException("Outbox destination must be a loopback emulator queue or an Event Hubs name");
    }

    private static OutboxRow mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new OutboxRow(rs.getString("id"), rs.getString("event_type"), rs.getString("payload"), rs.getInt("attempts"));
    }

    private static String truncate(String message) { return message.length() <= 500 ? message : message.substring(0, 500); }
    private record OutboxRow(String id, String type, String payload, int attempts) { }
}
