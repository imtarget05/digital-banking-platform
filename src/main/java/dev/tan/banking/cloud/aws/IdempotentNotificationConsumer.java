package dev.tan.banking.cloud.aws;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.tan.banking.AuditLog;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;

@Service
@Profile("aws-emulator")
public class IdempotentNotificationConsumer {
    private final SqsClient sqs;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final String queueUrl;
    private final TransactionTemplate transactionTemplate;

    public IdempotentNotificationConsumer(SqsClient sqs, JdbcTemplate jdbc, ObjectMapper objectMapper,
            @Value("${banking.aws-emulator.notification-queue-url}") String queueUrl,
            PlatformTransactionManager transactionManager) {
        this.sqs = sqs;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.queueUrl = queueUrl;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${banking.consumer.poll-delay-ms:5000}")
    public int pollOnce() {
        List<Message> messages;
        try {
            messages = sqs.receiveMessage(ReceiveMessageRequest.builder()
                            .queueUrl(queueUrl).waitTimeSeconds(1).maxNumberOfMessages(10).build())
                    .messages();
        } catch (software.amazon.awssdk.services.sqs.model.QueueDoesNotExistException missingQueue) {
            return 0; // tolerate startup ordering; no message has been accepted or acknowledged
        }
        int acknowledged = 0;
        for (Message message : messages) {
            process(message.body());
            sqs.deleteMessage(DeleteMessageRequest.builder()
                    .queueUrl(queueUrl).receiptHandle(message.receiptHandle()).build());
            acknowledged++;
        }
        return acknowledged;
    }

    /** Persistent deduplication and its audit entry commit together; failures leave SQS unacknowledged. */
    public void process(String body) {
        transactionTemplate.executeWithoutResult(status -> processInTransaction(body));
    }

    private void processInTransaction(String body) {
        try {
            JsonNode event = objectMapper.readTree(body);
            String eventId = required(event, "eventId");
            String eventType = required(event, "eventType");
            String transferId = required(event, "transferId");
            int inserted = jdbc.update("""
                    INSERT INTO processed_events(event_id, event_type, processed_at)
                    VALUES (?, ?, ?)
                    ON CONFLICT (event_id) DO NOTHING
                    """, eventId, eventType, java.sql.Timestamp.from(Instant.now()));
            if (inserted == 1) {
                jdbc.update("""
                        INSERT INTO audit_logs(id, actor_subject, action, resource_type, resource_id, occurred_at, details)
                        VALUES (?, 'system:sqs-consumer', 'TRANSFER_NOTIFICATION_PROCESSED', 'TRANSFER', ?, ?, ?)
                        """, java.util.UUID.randomUUID().toString(), transferId,
                        java.sql.Timestamp.from(Instant.now()), "eventId=" + eventId);
            }
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid transaction notification event", exception);
        }
    }

    private static String required(JsonNode event, String field) {
        JsonNode value = event.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Missing required event field: " + field);
        }
        return value.asText();
    }
}
