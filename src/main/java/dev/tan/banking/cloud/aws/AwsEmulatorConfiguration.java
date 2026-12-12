package dev.tan.banking.cloud.aws;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import javax.net.ssl.TrustManagerFactory;
import software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider;
import software.amazon.awssdk.http.TlsTrustManagersProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.profiles.ProfileFile;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sqs.SqsClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("aws-emulator")
public class AwsEmulatorConfiguration {
    private static final URI ALLOWED_ENDPOINT = URI.create("https://127.0.0.1:9297");
    private static final Region ALLOWED_REGION = Region.US_EAST_1;

    @Bean(destroyMethod = "close")
    ProfileCredentialsProvider emulatorCredentialsProvider(
            @Value("${banking.aws-emulator.credentials-file}") String credentialsFile) {
        Path path = Path.of(credentialsFile).toAbsolutePath().normalize();
        Path expected = Path.of(System.getProperty("user.home"), ".aws/emulator/9297/emulator_credentials")
                .toAbsolutePath().normalize();
        if (!path.equals(expected) || !Files.isRegularFile(path)) {
            throw new IllegalStateException("AWS Emulator profile requires its generated credentials file at " + expected);
        }
        ProfileFile profileFile = ProfileFile.builder()
                .content(path)
                .type(ProfileFile.Type.CREDENTIALS)
                .build();
        return ProfileCredentialsProvider.builder()
                .profileName("default")
                .profileFile(profileFile)
                .build();
    }

    @Bean
    TlsTrustManagersProvider emulatorTlsTrustManagersProvider(
            @Value("${banking.aws-emulator.ca-cert-file}") String certificateFile) {
        Path path = Path.of(certificateFile).toAbsolutePath().normalize();
        Path expected = Path.of(System.getProperty("user.home"), ".aws/emulator/9297/ca.pem")
                .toAbsolutePath().normalize();
        if (!path.equals(expected) || !Files.isRegularFile(path)) {
            throw new IllegalStateException("AWS Emulator profile requires its generated CA certificate at " + expected);
        }
        return () -> loadTrustManagers(path);
    }

    @Bean(destroyMethod = "close")
    S3Client awsEmulatorS3Client(
            @Value("${banking.aws-emulator.endpoint}") URI endpoint,
            @Value("${banking.aws-emulator.region}") String region,
            ProfileCredentialsProvider credentials,
            TlsTrustManagersProvider trustManagers) {
        validateTarget(endpoint, region);
        return S3Client.builder()
                .endpointOverride(endpoint)
                .region(ALLOWED_REGION)
                .credentialsProvider(credentials)
                .forcePathStyle(true)
                .httpClientBuilder(UrlConnectionHttpClient.builder().tlsTrustManagersProvider(trustManagers))
                .build();
    }

    @Bean(destroyMethod = "close")
    SqsClient awsEmulatorSqsClient(
            @Value("${banking.aws-emulator.endpoint}") URI endpoint,
            @Value("${banking.aws-emulator.region}") String region,
            ProfileCredentialsProvider credentials,
            TlsTrustManagersProvider trustManagers) {
        validateTarget(endpoint, region);
        return SqsClient.builder()
                .endpointOverride(endpoint)
                .region(ALLOWED_REGION)
                .credentialsProvider(credentials)
                .httpClientBuilder(UrlConnectionHttpClient.builder().tlsTrustManagersProvider(trustManagers))
                .build();
    }

    @Bean(destroyMethod = "close")
    SnsClient awsEmulatorSnsClient(
            @Value("${banking.aws-emulator.endpoint}") URI endpoint,
            @Value("${banking.aws-emulator.region}") String region,
            ProfileCredentialsProvider credentials,
            TlsTrustManagersProvider trustManagers) {
        validateTarget(endpoint, region);
        return SnsClient.builder()
                .endpointOverride(endpoint)
                .region(ALLOWED_REGION)
                .credentialsProvider(credentials)
                .httpClientBuilder(UrlConnectionHttpClient.builder().tlsTrustManagersProvider(trustManagers))
                .build();
    }

    private static void validateTarget(URI endpoint, String region) {
        if (!ALLOWED_ENDPOINT.equals(endpoint) || !"us-east-1".equals(region)) {
            throw new IllegalStateException("AWS Emulator profile is restricted to https://127.0.0.1:9297 in us-east-1");
        }
    }

    private static javax.net.ssl.TrustManager[] loadTrustManagers(Path certificatePath) {
        try (InputStream input = Files.newInputStream(certificatePath)) {
            X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(input);
            KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
            trustStore.load(null, null);
            trustStore.setCertificateEntry("aws-emulator", certificate);
            TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            trustManagerFactory.init(trustStore);
            return trustManagerFactory.getTrustManagers();
        } catch (IOException | GeneralSecurityException exception) {
            throw new IllegalStateException("Could not load the AWS Emulator CA certificate", exception);
        }
    }
}
