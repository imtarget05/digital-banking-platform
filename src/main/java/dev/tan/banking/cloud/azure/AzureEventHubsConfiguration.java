package dev.tan.banking.cloud.azure;

import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.messaging.eventhubs.EventHubProducerClient;
import com.azure.messaging.eventhubs.EventHubClientBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("azure")
@ConditionalOnProperty(name = "banking.events.enabled", havingValue = "true")
public class AzureEventHubsConfiguration {
    @Bean(destroyMethod = "close")
    EventHubProducerClient eventHubProducerClient(
            @Value("${banking.azure.eventhub.fully-qualified-namespace}") String namespace,
            @Value("${banking.events.destination}") String eventHubName) {
        if (namespace == null || !namespace.matches("[A-Za-z0-9-]+\\.servicebus\\.windows\\.net")) {
            throw new IllegalStateException("Configure AZURE_EVENT_HUB_NAMESPACE as the Event Hubs namespace FQDN");
        }
        if (eventHubName == null || !eventHubName.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,255}")) {
            throw new IllegalStateException("Configure AZURE_EVENT_HUB_NAME with a valid Event Hub name");
        }
        return new EventHubClientBuilder()
                .fullyQualifiedNamespace(namespace)
                .eventHubName(eventHubName)
                .credential(new DefaultAzureCredentialBuilder().build())
                .buildProducerClient();
    }
}
