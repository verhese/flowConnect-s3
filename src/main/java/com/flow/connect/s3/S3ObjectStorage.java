package com.flow.connect.s3;

import com.flow.connect.AbstractCommunicationChannel;
import com.flow.connect.exception.ChannelException;
import com.flow.connect.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.model.*;

import java.net.URI;
import java.time.Instant;
import java.util.*;

/**
 * S3 Object Storage implementation using CommunicationChannel API.
 * Provides standard operations for S3 and S3-compatible object storage.
 */
public class S3ObjectStorage extends AbstractCommunicationChannel {
    private static final Logger logger = LoggerFactory.getLogger(S3ObjectStorage.class);

    private S3Client s3Client;
    private S3Configuration config;

    /**
     * Constructor with channel operations support.
     * S3 supports all channel operations: PUSH (upload), PULL (download), QUERY (list).
     *
     * @param config S3 configuration
     */
    public S3ObjectStorage(S3Configuration config) {
        super("s3", ChannelOperation.PUSH, ChannelOperation.PULL, ChannelOperation.QUERY);
        this.config = config;
    }

    /**
     * Connect to S3 storage.
     *
     * @param configuration Channel configuration
     * @throws ChannelException if connection fails
     */
    @Override
    protected void doConnect(ChannelConfiguration configuration) throws ChannelException {
        try {
            logger.info("Initializing S3 connection to region: {}", config.getRegion());

            S3ClientBuilder builder = S3Client.builder();

            // Set region
            if (config.getRegion() != null) {
                builder.region(Region.of(config.getRegion()));
            }

            // Set credentials if provided
            if (config.getAccessKeyId() != null && config.getSecretAccessKey() != null) {
                AwsBasicCredentials credentials = AwsBasicCredentials.create(
                        config.getAccessKeyId(),
                        config.getSecretAccessKey()
                );
                builder.credentialsProvider(StaticCredentialsProvider.create(credentials));
            }

            // Set custom endpoint if provided
            if (config.getEndpoint() != null) {
                builder.endpointOverride(URI.create(normalizeEndpoint(config.getEndpoint())));
            }

            // Set path style if needed
            if (config.isUsePathStyle()) {
                builder.forcePathStyle(true);
            }

            // Build S3 client
            s3Client = builder.build();

            // Verify the connection
            HeadBucketRequest request = HeadBucketRequest.builder()
                    .bucket(config.getBucket())
                    .build();
            s3Client.headBucket(request);

            // Mark as connected (base class handles connection state)
            markConnected();
            logger.info("S3 connection initialized and verified successfully");

        } catch (Exception e) {
            logger.error("Failed to initialize S3 connection", e);
            throw new ChannelException("Failed to initialize S3 connection", e);
        }
    }

    /**
     * Push operation: Upload object to S3.
     * Message id is used as S3 object key.
     *
     * @param message Channel message with object data
     * @return Operation result with metadata
     * @throws ChannelException if operation fails
     */
    @Override
    protected OperationResult doPush(ChannelMessage message) throws ChannelException {
        requireConnected();

        try {
            String key = message.id();
            byte[] payload = message.payload();

            logger.debug("Uploading object: key={}, size={} bytes", key, payload.length);

            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(config.getBucket())
                    .key(key)
                    .build();

            PutObjectResponse response = s3Client.putObject(request,
                    software.amazon.awssdk.core.sync.RequestBody.fromBytes(payload));

            logger.info("Successfully uploaded object: {}", key);
            
            // Create operation result with S3 eTag as reference and metadata hash
            String reference = response.eTag() != null ? response.eTag() : "unknown";
            String message_text = "Uploaded " + key + " (" + payload.length + " bytes)";
            
            return OperationResult.success(ChannelOperation.PUSH, reference, message_text);

        } catch (Exception e) {
            logger.error("Failed to upload object", e);
            throw new ChannelException("Upload operation failed: " + e.getMessage(), e);
        }
    }

    /**
     * Pull operation: Download object from S3.
     *
     * @param request Pull request with object id as key
     * @return Pull result with object data
     * @throws ChannelException if operation fails
     */
    @Override
    protected PullResult doPull(PullRequest request) throws ChannelException {
        requireConnected();

        try {
            // Extract object key from filters
            String key = request.filters().get("key");
            if (key == null || key.isEmpty()) {
                logger.warn("No object key provided in pull request filters");
                return PullResult.empty();
            }

            logger.debug("Downloading object: key={}", key);

            // Check if object exists
            if (!objectExists(key)) {
                logger.warn("Object does not exist: {}", key);
                return PullResult.empty();
            }

            GetObjectRequest getRequest = GetObjectRequest.builder()
                    .bucket(config.getBucket())
                    .key(key)
                    .build();

            byte[] payload = s3Client.getObjectAsBytes(getRequest).asByteArray();

            Map<String, String> headers = new HashMap<>();
            headers.put("Content-Type", "application/octet-stream");
            headers.put("Content-Length", String.valueOf(payload.length));

            ChannelMessage message = new ChannelMessage(key, payload, headers);
            List<ChannelMessage> messages = new ArrayList<>();
            messages.add(message);

            logger.info("Successfully downloaded object: {} ({} bytes)", key, payload.length);
            return new PullResult(messages, Instant.now());

        } catch (NoSuchKeyException e) {
            logger.warn("Object not found during pull");
            return PullResult.empty();
        } catch (Exception e) {
            logger.error("Failed to download object", e);
            throw new ChannelException("Download operation failed: " + e.getMessage(), e);
        }
    }

    /**
     * Query operation: List objects in S3 bucket.
     *
     * @param request Query request with optional prefix filter
     * @return Query result with object metadata
     * @throws ChannelException if operation fails
     */
    @Override
    protected QueryResult doQuery(QueryRequest request) throws ChannelException {
        requireConnected();

        try {
            // Extract prefix from expression or parameters
            String prefix = request.parameters().getOrDefault("prefix", "");

            logger.debug("Listing objects with expression='{}', prefix='{}'", request.expression(), prefix);

            ListObjectsV2Request listRequest = ListObjectsV2Request.builder()
                    .bucket(config.getBucket())
                    .prefix(prefix)
                    .maxKeys(1000)
                    .build();

            ListObjectsV2Response response = s3Client.listObjectsV2(listRequest);

            List<Map<String, Object>> records = new ArrayList<>();
            if (response.contents() != null) {
                for (S3Object s3Object : response.contents()) {
                    Map<String, Object> record = new HashMap<>();
                    record.put("key", s3Object.key());
                    record.put("size", s3Object.size());
                    record.put("eTag", s3Object.eTag());
                    record.put("lastModified", s3Object.lastModified());
                    records.add(record);
                }
            }

            logger.info("Listed {} objects with prefix: '{}'", records.size(), prefix);
            return new QueryResult(records, Instant.now());

        } catch (Exception e) {
            logger.error("Failed to list objects", e);
            throw new ChannelException("Query operation failed: " + e.getMessage(), e);
        }
    }

    /**
     * Check if object exists in bucket.
     *
     * @param key Object key
     * @return true if object exists, false otherwise
     * @throws ChannelException if operation fails
     */
    public boolean objectExists(String key) throws ChannelException {
        requireConnected();

        try {
            HeadObjectRequest request = HeadObjectRequest.builder()
                    .bucket(config.getBucket())
                    .key(key)
                    .build();
            s3Client.headObject(request);
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (Exception e) {
            logger.warn("Error checking object existence: {}", key, e);
            throw new ChannelException("Check existence failed: " + e.getMessage(), e);
        }
    }

    /**
     * Delete object from bucket.
     *
     * @param key Object key
     * @throws ChannelException if operation fails
     */
    public void deleteObject(String key) throws ChannelException {
        requireConnected();

        try {
            DeleteObjectRequest request = DeleteObjectRequest.builder()
                    .bucket(config.getBucket())
                    .key(key)
                    .build();
            s3Client.deleteObject(request);
            logger.debug("Deleted object: {}", key);
        } catch (Exception e) {
            logger.error("Failed to delete object: {}", key, e);
            throw new ChannelException("Delete failed: " + e.getMessage(), e);
        }
    }

    /**
     * Get raw S3 client for advanced operations.
     *
     * @return S3Client instance
     */
    public S3Client getClient() {
        return s3Client;
    }

    /**
     * Get current configuration.
     *
     * @return S3Configuration instance
     */
    public S3Configuration getConfiguration() {
        return config;
    }

    /**
     * Close S3 connection and release resources.
     * Called by the final close() method in AbstractCommunicationChannel.
     */
    protected void doClose() throws ChannelException {
        if (s3Client != null) {
            try {
                s3Client.close();
                logger.info("S3 connection closed");
            } catch (Exception e) {
                logger.error("Error closing S3 client", e);
                throw new ChannelException("Failed to close S3 connection", e);
            }
        }
    }

    private String normalizeEndpoint(String endpoint) {
        if (endpoint == null) {
            return null;
        }

        String value = endpoint.trim();
        if (value.isEmpty()) {
            return value;
        }

        if (value.startsWith("http://") || value.startsWith("https://")) {
            return value;
        }

        return "http://" + value;
    }
}
