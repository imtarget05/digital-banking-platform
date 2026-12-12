package dev.tan.banking.cloud;

public interface EventPublisherPort {
    String publish(String queueUrl, String eventId, String eventType, String payload);
}
