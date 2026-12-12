package dev.tan.banking.cloud;

public interface NotificationPort {
    String send(String topicArn, String message);
}
