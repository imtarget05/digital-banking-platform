package dev.tan.banking.cloud;

public interface ObjectStoragePort {
    void write(String bucket, String key, byte[] content, String contentType);

    byte[] read(String bucket, String key);
}
