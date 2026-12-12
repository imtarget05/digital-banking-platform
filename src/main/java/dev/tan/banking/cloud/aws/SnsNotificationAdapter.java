package dev.tan.banking.cloud.aws;

import dev.tan.banking.cloud.NotificationPort;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

@Component
@Profile("aws-emulator")
public class SnsNotificationAdapter implements NotificationPort {
    private final SnsClient sns;

    public SnsNotificationAdapter(SnsClient sns) {
        this.sns = sns;
    }

    @Override
    public String send(String topicArn, String message) {
        return sns.publish(PublishRequest.builder()
                        .topicArn(topicArn)
                        .message(message)
                        .build())
                .messageId();
    }
}
