package dev.tan.banking.cloud.aws;

import dev.tan.banking.cloud.EventPublisherPort;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

@Component
@Profile("aws-emulator")
public class SqsEventPublisherAdapter implements EventPublisherPort {
    private final SqsClient sqs;

    public SqsEventPublisherAdapter(SqsClient sqs) {
        this.sqs = sqs;
    }

    @Override
    public String publish(String queueUrl, String eventId, String eventType, String payload) {
        return sqs.sendMessage(SendMessageRequest.builder()
                        .queueUrl(queueUrl)
                        .messageBody(payload)
                        .messageAttributes(Map.of(
                                "eventId", MessageAttributeValue.builder().dataType("String").stringValue(eventId).build(),
                                "eventType", MessageAttributeValue.builder().dataType("String").stringValue(eventType).build()))
                        .build())
                .messageId();
    }
}
