package com.flow.connect.s3;

import com.flow.connect.model.ChannelMessage;
import com.flow.connect.model.OperationResult;
import com.flow.connect.model.PullRequest;
import com.flow.connect.model.PullResult;
import com.flow.connect.model.QueryRequest;
import com.flow.connect.model.QueryResult;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test that validates the real CommunicationChannel contract
 * against a live MinIO instance running in Testcontainers.
 */
@Testcontainers(disabledWithoutDocker = true)
@DisplayName("S3ObjectStorage MinIO Integration Tests")
class S3ObjectStorageMinioIntegrationTest {

    private static final String MINIO_ACCESS_KEY = "minioadmin";
    private static final String MINIO_SECRET_KEY = "minioadmin";
    private static final String BUCKET = "integration-bucket";

    static GenericContainer<?> minio;

    @BeforeAll
    static void setUp() {
        // minio/minio was removed from Docker Hub; Bitnami's legacy mirror ships the same MinIO server
        minio = new GenericContainer<>("bitnamilegacy/minio:2025.7.23-debian-12-r5")
                .withEnv("MINIO_ROOT_USER", MINIO_ACCESS_KEY)
                .withEnv("MINIO_ROOT_PASSWORD", MINIO_SECRET_KEY)
                .withExposedPorts(9000)
                .withReuse(true);
        minio.start();
    }

    @AfterAll
    static void tearDown() {
        if (minio != null && minio.isRunning()) {
            minio.close();
        }
    }

    @Test
    @DisplayName("Should execute push/pull/query against real MinIO via CommunicationChannel")
    void shouldPushPullQueryAgainstRealMinio() throws Exception {
        String endpoint = "http://" + minio.getHost() + ":" + minio.getMappedPort(9000);
        createBucketIfMissing(endpoint, BUCKET);

        S3Configuration config = new S3Configuration();
        config.setRegion("us-east-1");
        config.setBucket(BUCKET);
        config.setEndpoint(endpoint);
        config.setUsePathStyle(true);
        config.setAccessKeyId(MINIO_ACCESS_KEY);
        config.setSecretAccessKey(MINIO_SECRET_KEY);

        try (S3ObjectStorage storage = S3ConnectionFactory.createConnection(config)) {
            assertTrue(storage.isConnected(), "Storage should be connected to MinIO");

            String objectKey = "integration/hello.txt";
            byte[] payload = "hello-from-testcontainers".getBytes(StandardCharsets.UTF_8);

            OperationResult pushResult = storage.push(new ChannelMessage(objectKey, payload, Map.of()));
            assertTrue(pushResult.success(), "Push operation should succeed");
            assertNotNull(pushResult.reference(), "Push should return eTag reference");

            PullResult pullResult = storage.pull(new PullRequest(1, Map.of("key", objectKey)));
            assertEquals(1, pullResult.messages().size(), "Pull should return one message");
            assertEquals(objectKey, pullResult.messages().get(0).id(), "Pulled message id should match key");
            assertArrayEquals(payload, pullResult.messages().get(0).payload(), "Pulled payload should match uploaded data");

            QueryResult queryResult = storage.query(new QueryRequest("list-objects", Map.of("prefix", "integration/")));
            assertFalse(queryResult.records().isEmpty(), "Query should return at least one record");
            boolean containsUploadedObject = queryResult.records().stream()
                    .map(row -> row.get("key"))
                    .anyMatch(objectKey::equals);
            assertTrue(containsUploadedObject, "Query results should contain the uploaded object key");
        }
        // Connection will be automatically closed when exiting try-with-resources block
    }

    @Test
    @DisplayName("Should verify channel is disconnected after try-with-resources auto-close")
    void shouldVerifyAutoCloseDisconnects() throws Exception {
        String endpoint = "http://" + minio.getHost() + ":" + minio.getMappedPort(9000);
        createBucketIfMissing(endpoint, BUCKET);

        S3Configuration config = new S3Configuration();
        config.setRegion("us-east-1");
        config.setBucket(BUCKET);
        config.setEndpoint(endpoint);
        config.setUsePathStyle(true);
        config.setAccessKeyId(MINIO_ACCESS_KEY);
        config.setSecretAccessKey(MINIO_SECRET_KEY);

        S3ObjectStorage storage;
        try (S3ObjectStorage tempStorage = S3ConnectionFactory.createConnection(config)) {
            assertTrue(tempStorage.isConnected(), "Storage should be connected");
            storage = tempStorage;
        }
        // After try-with-resources block, close() should have been called automatically
        assertFalse(storage.isConnected(), "Storage should be disconnected after try-with-resources auto-close");
    }

    private static void createBucketIfMissing(String endpoint, String bucketName) {
        try (S3Client setupClient = S3Client.builder()
                .region(Region.of("us-east-1"))
                .endpointOverride(URI.create(endpoint))
                .forcePathStyle(true)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(MINIO_ACCESS_KEY, MINIO_SECRET_KEY)))
                .build()) {
            try {
                setupClient.createBucket(CreateBucketRequest.builder().bucket(bucketName).build());
            } catch (BucketAlreadyOwnedByYouException | BucketAlreadyExistsException _) {
                // Re-runs of the same test can hit an existing bucket; this is fine.
            }
        }
    }
}
