package dev.tan.banking.cloud.azure;

import com.azure.messaging.eventhubs.EventData;
import com.azure.messaging.eventhubs.EventHubProducerClient;
import dev.tan.banking.cloud.EventPublisherPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("azure")
@ConditionalOnProperty(name = "banking.events.enabled", havingValue = "true")
public class AzureEventHubsPublisherAdapter implements EventPublisherPort {
    private final EventHubProducerClient producer;
    private final String configuredEventHub;

    public AzureEventHubsPublisherAdapter(EventHubProducerClient producer,
            @Value("${banking.events.destination}") String configuredEventHub) {
        this.producer = producer;
        this.configuredEventHub = configuredEventHub;
    }

    @Override
    public String publish(String destination, String eventId, String eventType, String payload) {
        if (!configuredEventHub.equals(destination)) {
            throw new IllegalArgumentException("Event destination differs from the configured Event Hub");
        }
        EventData event = new EventData(payload);
        event.getProperties().put("eventId", eventId);
        event.getProperties().put("eventType", eventType);
        var batch = producer.createBatch();
        if (!batch.tryAdd(event)) {
            throw new IllegalArgumentException("Transfer event exceeds the Event Hubs batch limit");
        }
        producer.send(batch);
        return eventId;
    }
}
