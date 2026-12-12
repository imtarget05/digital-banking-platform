package dev.tan.banking.cloud.aws;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.tan.banking.BankingController;
import dev.tan.banking.cloud.aws.OutboxPublisher;
import dev.tan.banking.cloud.aws.IdempotentNotificationConsumer;
import dev.tan.banking.cloud.EventPublisherPort;
import dev.tan.banking.cloud.NotificationPort;
import dev.tan.banking.cloud.ObjectStoragePort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteBucketRequest;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.CreateTopicRequest;
import software.amazon.awssdk.services.sns.model.DeleteTopicRequest;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;
import software.amazon.awssdk.services.sqs.model.DeleteQueueRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.SetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

@SpringBootTest(properties = {
        "banking.security.jwt.issuer=https://aws-emulator.test/issuer",
        "banking.security.jwt.audience=aws-emulator-test",
        "banking.security.jwt.secret=test-only-secret-for-synthetic-identities-123456",
        "banking.security.jwt.local-hs256-enabled=true",
        "banking.events.destination=https://127.0.0.1:9297/000000000000/banking-outbox-it-queue-v8-20261211",
        "banking.outbox.poll-delay-ms=60000",
        "banking.consumer.poll-delay-ms=60000"
})
@ActiveProfiles("aws-emulator")
@EnabledIfSystemProperty(named = "aws.emulator.integration", matches = "true")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AwsEmulatorAdapterIntegrationTest {
    @Autowired private S3Client s3;
    @Autowired private SqsClient sqs;
    @Autowired private SnsClient sns;
    @Autowired private ObjectStoragePort objectStorage;
    @Autowired private EventPublisherPort eventPublisher;
    @Autowired private NotificationPort notification;
    @Autowired private BankingController bankingController;
    @Autowired private OutboxPublisher outboxPublisher;
    @Autowired private IdempotentNotificationConsumer consumer;
    @Autowired private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void storesReconciliationArtifactAndPublishesSyntheticMessages() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String bucket = "banking-reconciliation-" + suffix;
        String key = "reports/fixture-" + suffix + ".txt";
        String queueName = "banking-notification-" + suffix;
        String topicName = "banking-notification-" + suffix;
        byte[] report = "synthetic-ledger-reconciliation\n".getBytes(StandardCharsets.UTF_8);

        s3.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
        String queueUrl = sqs.createQueue(CreateQueueRequest.builder().queueName(queueName).build()).queueUrl();
        String topicArn = sns.createTopic(CreateTopicRequest.builder().name(topicName).build()).topicArn();

        try {
            objectStorage.write(bucket, key, report, "text/plain");
            byte[] downloadedReport = objectStorage.read(bucket, key);
            assertEquals(sha256(report), sha256(downloadedReport));
            assertArrayEquals(report, downloadedReport);

            String eventId = UUID.randomUUID().toString();
            String payload = "synthetic transfer notification";
            assertFalse(eventPublisher.publish(queueUrl, eventId, "TRANSFER_POSTED", payload).isBlank());
            var received = sqs.receiveMessage(ReceiveMessageRequest.builder()
                            .queueUrl(queueUrl)
                            .maxNumberOfMessages(1)
                            .waitTimeSeconds(1)
                            .messageAttributeNames("All")
                            .build())
                    .messages()
                    .stream()
                    .findFirst()
                    .orElseThrow();
            assertEquals(payload, received.body());
            assertEquals(eventId, received.messageAttributes().get("eventId").stringValue());
            assertEquals("TRANSFER_POSTED", received.messageAttributes().get("eventType").stringValue());

            assertFalse(notification.send(topicArn, payload).isBlank());
        } finally {
            s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
            s3.deleteBucket(DeleteBucketRequest.builder().bucket(bucket).build());
            sqs.deleteQueue(DeleteQueueRequest.builder().queueUrl(queueUrl).build());
            sns.deleteTopic(DeleteTopicRequest.builder().topicArn(topicArn).build());
        }
    }

    @Test
    @Order(2)
    void completedTransferUsesTransactionalOutboxAndConsumerDeduplicates() throws Exception {
        String queueName = "banking-outbox-it-queue-v8-20261211";
        String queueUrl = sqs.createQueue(CreateQueueRequest.builder().queueName(queueName).build()).queueUrl();
        String owner = "aws-emulator-customer-" + UUID.randomUUID();
        String source = UUID.randomUUID().toString();
        String destination = UUID.randomUUID().toString();
        String idempotencyKey = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO accounts(id, customer_id, balance, currency) VALUES (?, ?, 100.00, 'USD')", source, owner);
        jdbc.update("INSERT INTO accounts(id, customer_id, balance, currency) VALUES (?, ?, 0.00, 'USD')", destination, "recipient-" + owner);
        var auth = new UsernamePasswordAuthenticationToken(owner, "",
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        try {
            var transfer = bankingController.transfer(idempotencyKey,
                    new BankingController.TransferRequest(source, destination, new BigDecimal("25.00")), auth);
            String transferId = transfer.get("transferId").toString();
            assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM ledger_entries WHERE transfer_id=?", Integer.class, transferId));
            assertEquals("PENDING", jdbc.queryForObject("SELECT status FROM outbox_events WHERE aggregate_id=?", String.class, transferId));
            for (int attempt = 0; attempt < 20 && "PENDING".equals(jdbc.queryForObject(
                    "SELECT status FROM outbox_events WHERE aggregate_id=?", String.class, transferId)); attempt++) {
                outboxPublisher.publishPending();
            }
            assertEquals("PUBLISHED", jdbc.queryForObject("SELECT status FROM outbox_events WHERE aggregate_id=?", String.class, transferId),
                    () -> jdbc.queryForObject("SELECT coalesce(last_error, 'no publisher error') FROM outbox_events WHERE aggregate_id=?", String.class, transferId));

            software.amazon.awssdk.services.sqs.model.Message message = null;
            for (int attempt = 0; attempt < 30; attempt++) {
                var messages = sqs.receiveMessage(ReceiveMessageRequest.builder().queueUrl(queueUrl)
                                .maxNumberOfMessages(10).waitTimeSeconds(1).build()).messages();
                for (var candidate : messages) {
                    if (new com.fasterxml.jackson.databind.ObjectMapper().readTree(candidate.body())
                            .path("transferId").asText().equals(transferId)) {
                        message = candidate;
                        break;
                    }
                    consumer.process(candidate.body());
                    sqs.deleteMessage(software.amazon.awssdk.services.sqs.model.DeleteMessageRequest.builder()
                            .queueUrl(queueUrl).receiptHandle(candidate.receiptHandle()).build());
                }
                if (message != null) break;
            }
            if (message == null) throw new AssertionError("Published transfer event was not received from SQS");
            consumer.process(message.body());
            sqs.deleteMessage(software.amazon.awssdk.services.sqs.model.DeleteMessageRequest.builder()
                    .queueUrl(queueUrl).receiptHandle(message.receiptHandle()).build());

            String eventId = new com.fasterxml.jackson.databind.ObjectMapper().readTree(message.body()).get("eventId").asText();
            assertFalse(eventPublisher.publish(queueUrl, eventId, "TRANSFER_COMPLETED", message.body()).isBlank());
            assertEquals(true, consumer.pollOnce() >= 1);
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM processed_events WHERE event_id=?", Integer.class, eventId));
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE resource_id=? AND action='TRANSFER_NOTIFICATION_PROCESSED'", Integer.class, transferId));
            assertEquals(75.00, jdbc.queryForObject("SELECT balance FROM accounts WHERE id=?", BigDecimal.class, source).doubleValue());
            assertEquals(25.00, jdbc.queryForObject("SELECT balance FROM accounts WHERE id=?", BigDecimal.class, destination).doubleValue());
            assertEquals(0, jdbc.queryForObject("SELECT sum(amount) FROM ledger_entries WHERE transfer_id=?", BigDecimal.class, transferId).compareTo(BigDecimal.ZERO));
        } finally {
            jdbc.update("DELETE FROM processed_events WHERE event_id IN (SELECT payload->>'eventId' FROM outbox_events WHERE aggregate_id IN (SELECT id FROM transfers WHERE idempotency_key=?))", idempotencyKey);
            jdbc.update("DELETE FROM outbox_events WHERE aggregate_id IN (SELECT id FROM transfers WHERE idempotency_key=?)", idempotencyKey);
            jdbc.update("DELETE FROM ledger_entries WHERE transfer_id IN (SELECT id FROM transfers WHERE idempotency_key=?)", idempotencyKey);
            jdbc.update("DELETE FROM transfers WHERE idempotency_key=?", idempotencyKey);
            jdbc.update("DELETE FROM accounts WHERE id IN (?, ?)", source, destination);
        }
    }

    @Test
    @Order(3)
    void outboxRetriesAreBoundedWhenQueueIsUnavailable() {
        String queueName = "banking-outbox-it-queue-v8-20261211";
        String queueUrl = sqs.createQueue(CreateQueueRequest.builder().queueName(queueName).build()).queueUrl();
        String owner = "retry-customer-" + UUID.randomUUID();
        String source = UUID.randomUUID().toString(), destination = UUID.randomUUID().toString();
        String idempotencyKey = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO accounts(id, customer_id, balance, currency) VALUES (?, ?, 40.00, 'USD')", source, owner);
        jdbc.update("INSERT INTO accounts(id, customer_id, balance, currency) VALUES (?, ?, 0.00, 'USD')", destination, "recipient-" + owner);
        try {
            var auth = new UsernamePasswordAuthenticationToken(owner, "", List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
            bankingController.transfer(idempotencyKey,
                    new BankingController.TransferRequest(source, destination, new BigDecimal("5.00")), auth);
            String transferId = jdbc.queryForObject("SELECT id FROM transfers WHERE idempotency_key=?", String.class, idempotencyKey);
            for (int attempt = 1; attempt <= 5; attempt++) {
                jdbc.update("UPDATE outbox_events SET next_attempt_at=now() WHERE aggregate_id=?", transferId);
                outboxPublisher.publishPendingTo("https://127.0.0.1:9297/000000000000/missing-test-queue");
            }
            assertEquals("DEAD", jdbc.queryForObject("SELECT status FROM outbox_events WHERE aggregate_id=?", String.class, transferId));
            assertEquals(5, jdbc.queryForObject("SELECT attempts FROM outbox_events WHERE aggregate_id=?", Integer.class, transferId));
            assertEquals(35.00, jdbc.queryForObject("SELECT balance FROM accounts WHERE id=?", BigDecimal.class, source).doubleValue());
            assertEquals(5.00, jdbc.queryForObject("SELECT balance FROM accounts WHERE id=?", BigDecimal.class, destination).doubleValue());
        } finally {
            jdbc.update("DELETE FROM outbox_events WHERE aggregate_id IN (SELECT id FROM transfers WHERE idempotency_key=?)", idempotencyKey);
            jdbc.update("DELETE FROM ledger_entries WHERE transfer_id IN (SELECT id FROM transfers WHERE idempotency_key=?)", idempotencyKey);
            jdbc.update("DELETE FROM transfers WHERE idempotency_key=?", idempotencyKey);
            jdbc.update("DELETE FROM accounts WHERE id IN (?, ?)", source, destination);
        }
    }

    @Test
    @Order(5)
    void expiredOutboxLeaseIsRecoveredAndPublished() {
        String owner = "lease-customer-" + UUID.randomUUID();
        String source = UUID.randomUUID().toString(), destination = UUID.randomUUID().toString();
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO accounts(id, customer_id, balance, currency) VALUES (?, ?, 40.00, 'USD')", source, owner);
        jdbc.update("INSERT INTO accounts(id, customer_id, balance, currency) VALUES (?, ?, 0.00, 'USD')", destination, "recipient-" + owner);
        try {
            var auth = new UsernamePasswordAuthenticationToken(owner, "", List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
            bankingController.transfer(key, new BankingController.TransferRequest(source, destination, new BigDecimal("5.00")), auth);
            String eventId = jdbc.queryForObject("SELECT id FROM outbox_events WHERE aggregate_id=(SELECT id FROM transfers WHERE idempotency_key=? AND caller_subject=?)", String.class, key, owner);
            jdbc.update("UPDATE outbox_events SET status='PUBLISHING', lease_owner=?, lease_until=now() - interval '1 second' WHERE id=?", UUID.randomUUID().toString(), eventId);
            outboxPublisher.publishPending();
            assertEquals("PUBLISHED", jdbc.queryForObject("SELECT status FROM outbox_events WHERE id=?", String.class, eventId));
        } finally {
            jdbc.update("DELETE FROM outbox_events WHERE aggregate_id IN (SELECT id FROM transfers WHERE idempotency_key=? AND caller_subject=?)", key, owner);
            jdbc.update("DELETE FROM ledger_entries WHERE transfer_id IN (SELECT id FROM transfers WHERE idempotency_key=? AND caller_subject=?)", key, owner);
            jdbc.update("DELETE FROM transfers WHERE idempotency_key=? AND caller_subject=?", key, owner);
            jdbc.update("DELETE FROM accounts WHERE id IN (?, ?)", source, destination);
        }
    }

    @Test
    @Order(4)
    void failedNotificationProcessingDoesNotAcknowledgeTheQueueMessage() {
        String queueName = "banking-outbox-it-queue-v8-20261211";
        String queueUrl = sqs.createQueue(CreateQueueRequest.builder().queueName(queueName).build()).queueUrl();
        for (int attempt = 0; attempt < 10; attempt++) {
            var stale = sqs.receiveMessage(ReceiveMessageRequest.builder().queueUrl(queueUrl)
                            .maxNumberOfMessages(10).waitTimeSeconds(1).build()).messages();
            if (stale.isEmpty()) break;
            stale.forEach(message -> sqs.deleteMessage(software.amazon.awssdk.services.sqs.model.DeleteMessageRequest.builder()
                    .queueUrl(queueUrl).receiptHandle(message.receiptHandle()).build()));
        }
        sqs.setQueueAttributes(SetQueueAttributesRequest.builder().queueUrl(queueUrl)
                .attributes(java.util.Map.of(QueueAttributeName.VISIBILITY_TIMEOUT, "1")).build());
        sqs.sendMessage(SendMessageRequest.builder().queueUrl(queueUrl).messageBody("{malformed-json").build());
        try {
            assertThrows(IllegalArgumentException.class, consumer::pollOnce);
            Thread.sleep(1200);
            var retried = sqs.receiveMessage(ReceiveMessageRequest.builder().queueUrl(queueUrl)
                            .maxNumberOfMessages(10).waitTimeSeconds(1).build())
                    .messages().stream().filter(message -> message.body().equals("{malformed-json")).findFirst().orElseThrow();
            assertEquals("{malformed-json", retried.body());
            sqs.deleteMessage(software.amazon.awssdk.services.sqs.model.DeleteMessageRequest.builder()
                    .queueUrl(queueUrl).receiptHandle(retried.receiptHandle()).build());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for SQS visibility timeout", interrupted);
        } finally {
            sqs.deleteQueue(DeleteQueueRequest.builder().queueUrl(queueUrl).build());
        }
    }

    private static String sha256(byte[] value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
    }
}
