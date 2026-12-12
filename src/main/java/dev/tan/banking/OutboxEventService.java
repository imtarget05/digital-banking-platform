package dev.tan.banking;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxEventService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public OutboxEventService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    /** Called from the transfer's existing transaction so ledger and event intent commit atomically. */
    @Transactional
    public String recordTransferCompleted(Transfer transfer) {
        String eventId = UUID.randomUUID().toString();
        String payload;
        try {
            payload = objectMapper.writeValueAsString(Map.of(
                    "eventId", eventId,
                    "eventType", "TRANSFER_COMPLETED",
                    "correlationId", transfer.id,
                    "transferId", transfer.id,
                    "sourceAccountId", transfer.sourceAccountId,
                    "destinationAccountId", transfer.destinationAccountId,
                    "amount", transfer.amount,
                    "currency", transfer.currency,
                    "occurredAt", transfer.createdAt.toString()));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize transfer event", exception);
        }
        Instant now = Instant.now();
        jdbc.update("""
                INSERT INTO outbox_events
                  (id, aggregate_id, event_type, payload, status, attempts, occurred_at, next_attempt_at)
                VALUES (?, ?, 'TRANSFER_COMPLETED', CAST(? AS jsonb), 'PENDING', 0, ?, ?)
                """, eventId, transfer.id, payload, java.sql.Timestamp.from(now), java.sql.Timestamp.from(now));
        return eventId;
    }
}
