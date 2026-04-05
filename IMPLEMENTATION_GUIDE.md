# Flow Connect S3 - Implementation Guide

Technical specification and implementation details for the S3 Object Storage connector.

## Table of Contents

1. [Overview](#overview)
2. [S3ObjectStorage Class](#s3objectstorage-class)
3. [S3Configuration Class](#s3configuration-class)
4. [S3ConnectionFactory Class](#s3connectionfactory-class)
5. [Exception Handling](#exception-handling)
6. [Operation Details](#operation-details)
7. [Testing](#testing)
8. [Performance Tuning](#performance-tuning)
9. [Extending the Implementation](#extending-the-implementation)

---

## Overview

The implementation follows the **plugin architecture** defined by Flow Connect, where connectors implement standard interfaces to provide service-specific operations through a consistent API.

### Core Technologies

- **Framework**: Flow Connect (0.0.2)
- **Transport**: AWS SDK v2 for Java (2.24.0)
- **Logging**: SLF4J 2.0.7 + Logback 1.5.32
- **Testing**: JUnit 5 (5.9.2)
- **Runtime**: Java 25+

---

## S3ObjectStorage Class

### Class Declaration

```java
public class S3ObjectStorage extends AbstractCommunicationChannel
        implements CommunicationChannel {
    
    private static final Logger logger = LoggerFactory.getLogger(S3ObjectStorage.class);
    private static final String CHANNEL_ID = "s3";
    private S3Configuration config;
    private S3Client s3Client;
    private boolean connected = false;
```

**Inheritance**: Extends `AbstractCommunicationChannel` from flow-connect-api  
**Implementation**: Implements `CommunicationChannel` interface (redundant with inheritance, but explicit)  
**Channel ID**: Identifies this connector as "s3" in the platform

### Constructor

```java
public S3ObjectStorage(S3Configuration config) {
    super(CHANNEL_ID, 
          ChannelOperation.PUSH,    // Support push (upload)
          ChannelOperation.PULL,    // Support pull (download)
          ChannelOperation.QUERY);  // Support query (list)
    this.config = config;
}
```

**Parameters**:
- `config` (S3Configuration) — Connection configuration

**Super Call**: Initializes AbstractCommunicationChannel with:
- Channel ID: "s3"
- Supported operations: PUSH, PULL, QUERY

**Pre-condition**: Config must be valid (not null)  
**Post-condition**: Instance created, not yet connected

### doConnect Method (Connection Initialization)

```java
@Override
protected void doConnect(ChannelConfiguration configuration) throws ChannelException {
    try {
        logger.info("Initializing S3 connection to bucket: {}", config.getBucket());
        
        // 1. Extract credentials from ChannelConfiguration
        ChannelCredentials credentials = configuration.credentials();
        
        // 2. Build S3ClientBuilder
        S3ClientBuilder builder = S3Client.builder()
            .region(Region.of(config.getRegion()));
        
        // 3. Configure custom endpoint if provided
        if (config.getEndpoint() != null && !config.getEndpoint().isEmpty()) {
            builder.endpointOverride(URI.create(config.getEndpoint()));
        }
        
        // 4. Configure path-style or virtual-hosted addressing
        builder.forcePathStyle(config.isUsePathStyle());
        
        // 5. Set credentials using AwsBasicCredentials
        if (credentials != null) {
            String accessKey = credentials.accessKey();
            String secretKey = credentials.secretKey();
            AwsBasicCredentials awsCredentials = AwsBasicCredentials.create(accessKey, secretKey);
            builder.credentialsProvider(StaticCredentialsProvider.create(awsCredentials));
        }
        
        // 6. Build and verify S3Client
        s3Client = builder.build();
        logger.debug("S3 client built successfully");
        
        // 7. Verify bucket exists and is accessible
        HeadBucketRequest headBucketRequest = HeadBucketRequest.builder()
            .bucket(config.getBucket())
            .build();
        
        try {
            s3Client.headBucket(headBucketRequest);
            connected = true;
            logger.info("✓ Successfully connected to S3 bucket: {}", config.getBucket());
        } catch (NoSuchBucketException e) {
            logger.error("Bucket does not exist: {}", config.getBucket());
            connected = false;
            throw new ChannelException("Bucket not found: " + config.getBucket(), e);
        }
        
    } catch (ChannelException e) {
        connected = false;
        logger.error("Channel connection failed", e);
        throw e;
    } catch (Exception e) {
        connected = false;
        logger.error("Unexpected error during S3 connection", e);
        throw new ChannelException("Failed to initialize S3 connection", e);
    }
}
```

**Parameters**:
- `configuration` (ChannelConfiguration) — Platform configuration containing credentials and properties

**Process**:
1. Extract AWS credentials from ChannelConfiguration
2. Build S3ClientBuilder with region
3. Override endpoint if custom endpoint provided
4. Configure addressing style (path or virtual-hosted)
5. Set credentials provider
6. Build S3Client
7. Verify bucket exists using HeadBucketRequest

**Exceptions**:
- `ChannelException` — Bucket not found, invalid credentials, network error
- All AWS SDK exceptions wrapped in ChannelException

**Side Effects**:
- Sets `s3Client` field
- Sets `connected = true` (on success) or `false` (on failure)
- Logs at INFO and DEBUG levels

### push Method (Upload Operation)

```java
@Override
public OperationResult push(ChannelMessage message) throws ChannelException {
    if (!connected) {
        throw new ChannelException("Not connected to S3");
    }
    
    try {
        String key = message.key();
        byte[] payload = message.payload();
        Map<String, String> headers = message.headers();
        
        logger.debug("Uploading object: key={}, size={} bytes", key, payload.length);
        
        // Build PutObjectRequest
        PutObjectRequest.Builder requestBuilder = PutObjectRequest.builder()
            .bucket(config.getBucket())
            .key(key);
        
        // Add metadata from headers if provided
        if (headers != null) {
            String contentType = headers.get("Content-Type");
            if (contentType != null) {
                requestBuilder.contentType(contentType);
            }
            
            // Add custom metadata (x-amz-meta-* prefix added by AWS SDK)
            Map<String, String> metadata = new HashMap<>();
            for (String headerKey : headers.keySet()) {
                if (headerKey.startsWith("x-")) {
                    metadata.put(headerKey, headers.get(headerKey));
                }
            }
            if (!metadata.isEmpty()) {
                requestBuilder.metadata(metadata);
            }
        }
        
        PutObjectRequest request = requestBuilder.build();
        
        // Execute upload
        PutObjectResponse response = s3Client.putObject(request, 
            RequestBody.fromBytes(payload));
        
        // Build and return OperationResult with metadata
        Map<String, String> resultMetadata = new HashMap<>();
        resultMetadata.put("key", key);
        resultMetadata.put("bucket", config.getBucket());
        resultMetadata.put("eTag", response.eTag());
        resultMetadata.put("size", String.valueOf(payload.length));
        
        logger.info("✓ Successfully uploaded object: {}", key);
        return new OperationResult(true, resultMetadata);
        
    } catch (Exception e) {
        logger.error("Failed to upload object", e);
        throw new ChannelException("Upload failed: " + e.getMessage(), e);
    }
}
```

**Parameters**:
- `message` (ChannelMessage) — Object to upload with key, payload, and optional headers

**Process**:
1. Verify connected state
2. Extract key and payload from message
3. Build PutObjectRequest with bucket and key
4. Add Content-Type from headers if provided
5. Add metadata from x-* prefixed headers
6. Execute putObject() call
7. Extract eTag and other metadata from response
8. Build OperationResult with success flag and metadata

**Return Value**: `OperationResult` containing:
- `success`: true if upload successful
- `metadata`: Map with key, bucket, eTag, size

**Exceptions**:
- `ChannelException` — Not connected, S3 error, I/O error

**Logging**:
- DEBUG: Before upload (key, size)
- INFO: After successful upload
- ERROR: If upload fails

### pull Method (Download Operation)

```java
@Override
public PullResult pull(PullRequest request) throws ChannelException {
    if (!connected) {
        throw new ChannelException("Not connected to S3");
    }
    
    try {
        String key = request.key();
        logger.debug("Downloading object: key={}", key);
        
        // Check if object exists first
        if (!objectExists(key)) {
            logger.warn("Object does not exist: {}", key);
            return new PullResult(false, new ArrayList<>(), "Object not found");
        }
        
        // Build GetObjectRequest
        GetObjectRequest getRequest = GetObjectRequest.builder()
            .bucket(config.getBucket())
            .key(key)
            .build();
        
        // Execute download
        ResponseBytes<GetObjectResponse> responseBytes = s3Client
            .getObjectAsBytes(getRequest);
        
        byte[] payload = responseBytes.asByteArray();
        GetObjectResponse response = responseBytes.response();
        
        // Create ChannelMessage with payload and headers
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", response.contentType());
        headers.put("Content-Length", String.valueOf(response.contentLength()));
        headers.put("ETag", response.eTag());
        
        ChannelMessage message = new ChannelMessage(key, payload, headers);
        List<ChannelMessage> messages = new ArrayList<>();
        messages.add(message);
        
        logger.info("✓ Successfully downloaded object: {} ({} bytes)", key, payload.length);
        return new PullResult(true, messages, null);
        
    } catch (NoSuchKeyException e) {
        logger.warn("Object not found during pull: {}", request.key());
        return new PullResult(false, new ArrayList<>(), "Not found");
    } catch (Exception e) {
        logger.error("Failed to download object", e);
        throw new ChannelException("Download failed: " + e.getMessage(), e);
    }
}
```

**Parameters**:
- `request` (PullRequest) — Contains key to download and optional filter

**Process**:
1. Verify connected state
2. Check if object exists (optimization)
3. Build GetObjectRequest with bucket and key
4. Execute getObjectAsBytes() (preferred for small-medium objects)
5. Extract payload and metadata from response
6. Create ChannelMessage with payload and headers
7. Wrap in PullResult
8. Return success with messages

**Return Value**: `PullResult` containing:
- `success`: true if download successful, false if not found
- `messages`: List with one ChannelMessage (payload + headers)
- `error`: Error description if failed

**Exceptions**:
- `ChannelException` — Not connected, unexpected S3 error
- NoSuchKeyException caught and converted to non-exception failure

**Logging**:
- DEBUG: Before download
- WARN: Object not found
- INFO: After successful download
- ERROR: Unexpected failures

**Note**: For large objects (>100MB), consider implementing streaming with `getObject()` + ResponseInputStream

### query Method (List Operation)

```java
@Override
public QueryResult query(QueryRequest request) throws ChannelException {
    if (!connected) {
        throw new ChannelException("Not connected to S3");
    }
    
    try {
        Map<String, String> filter = request.filter();
        String prefix = (filter != null) ? filter.get("prefix") : "";
        
        logger.debug("Listing objects with prefix: '{}'", prefix);
        
        // Build ListObjectsV2Request
        ListObjectsV2Request listRequest = ListObjectsV2Request.builder()
            .bucket(config.getBucket())
            .prefix(prefix)
            .maxKeys(1000)  // Pagination: 1000 objects per request
            .build();
        
        // Execute list
        ListObjectsV2Response response = s3Client.listObjectsV2(listRequest);
        
        // Convert S3 objects to records
        List<Map<String, String>> records = new ArrayList<>();
        
        if (response.contents() != null) {
            for (S3Object s3Object : response.contents()) {
                Map<String, String> record = new HashMap<>();
                record.put("key", s3Object.key());
                record.put("size", String.valueOf(s3Object.size()));
                record.put("eTag", s3Object.eTag());
                record.put("lastModified", s3Object.lastModified().toString());
                records.add(record);
            }
        }
        
        logger.info("✓ Listed {} objects with prefix: '{}'", records.size(), prefix);
        return new QueryResult(records, null);
        
    } catch (Exception e) {
        logger.error("Failed to list objects", e);
        throw new ChannelException("Query failed: " + e.getMessage(), e);
    }
}
```

**Parameters**:
- `request` (QueryRequest) — Contains optional filter with "prefix" key

**Process**:
1. Verify connected state
2. Extract prefix from filter (empty if no filter)
3. Build ListObjectsV2Request with bucket, prefix, pagination limit
4. Execute listObjectsV2() call
5. Iterate through response objects
6. Convert each S3Object to Map<String, String> record
7. Build QueryResult with all records

**Return Value**: `QueryResult` containing:
- `records`: List of Maps, each with key, size, eTag, lastModified
- `error`: null (on success)

**Pagination**: Handles 1000 objects per request; for larger buckets, consider implementing pagination logic

**Exceptions**:
- `ChannelException` — Not connected, S3 error

**Logging**:
- DEBUG: Before list (prefix)
- INFO: After list (count, prefix)
- ERROR: Failures

### Utility Methods

```java
public boolean objectExists(String key) throws ChannelException {
    if (!connected) {
        throw new ChannelException("Not connected to S3");
    }
    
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

public void deleteObject(String key) throws ChannelException {
    if (!connected) {
        throw new ChannelException("Not connected to S3");
    }
    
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

public S3Client getClient() {
    return s3Client;
}

public S3Configuration getConfiguration() {
    return config;
}

@Override
public void close() {
    if (s3Client != null) {
        s3Client.close();
        connected = false;
        logger.info("S3 connection closed");
    }
}
```

**Methods**:
- `objectExists()` — Quick check using HeadObjectRequest
- `deleteObject()` — Delete object from bucket
- `getClient()` — Direct access to S3Client (for advanced operations)
- `getConfiguration()` — Retrieve current configuration
- `close()` — Gracefully close connection

---

## S3Configuration Class

### Class Declaration

```java
public class S3Configuration {
    private String region;
    private String bucket;
    private String accessKeyId;
    private String secretAccessKey;
    private String endpoint;              // Optional custom endpoint
    private boolean usePathStyle = false; // Optional addressing style
```

### Constructor

```java
public S3Configuration() {
    // POJO - no-arg constructor
}
```

### Property Getters/Setters

```java
public String getRegion() { return region; }
public void setRegion(String region) { this.region = region; }

public String getBucket() { return bucket; }
public void setBucket(String bucket) { this.bucket = bucket; }

public String getAccessKeyId() { return accessKeyId; }
public void setAccessKeyId(String accessKeyId) { this.accessKeyId = accessKeyId; }

public String getSecretAccessKey() { return secretAccessKey; }
public void setSecretAccessKey(String secretAccessKey) { 
    this.secretAccessKey = secretAccessKey; 
}

public String getEndpoint() { return endpoint; }
public void setEndpoint(String endpoint) { this.endpoint = endpoint; }

public boolean isUsePathStyle() { return usePathStyle; }
public void setUsePathStyle(boolean usePathStyle) { this.usePathStyle = usePathStyle; }
```

### toString Method

```java
@Override
public String toString() {
    return "S3Configuration{" +
        "region='" + region + '\'' +
        ", bucket='" + bucket + '\'' +
        ", endpoint='" + (endpoint == null ? "(default)" : endpoint) + '\'' +
        ", usePathStyle=" + usePathStyle +
        ", accessKeyId='" + maskSecret(accessKeyId) + '\'' +
        ", secretAccessKey='" + maskSecret(secretAccessKey) + '\'' +
        '}';
}

private static String maskSecret(String value) {
    if (value == null || value.length() < 4) {
        return "***";
    }
    return value.substring(0, 4) + "..." + value.substring(value.length() - 4);
}
```

**Masking**: Access keys and secrets are masked in toString() for security (logging safety).

---

## S3ConnectionFactory Class

### Factory Methods

```java
public static S3ObjectStorage createConnection(S3Configuration config) 
        throws ChannelException {
    S3ObjectStorage storage = new S3ObjectStorage(config);
    
    ChannelConfiguration channelConfig = buildChannelConfiguration(config);
    storage.connect(channelConfig);
    
    return storage;
}

private static ChannelConfiguration buildChannelConfiguration(S3Configuration config) {
    Map<String, String> properties = buildProperties(config);
    
    ChannelCredentials credentials = ChannelCredentials.builder()
        .accessKey(config.getAccessKeyId())
        .secretKey(config.getSecretAccessKey())
        .build();
    
    return ChannelConfiguration.builder()
        .name("s3")
        .credentials(credentials)
        .properties(properties)
        .build();
}

private static Map<String, String> buildProperties(S3Configuration config) {
    Map<String, String> properties = new HashMap<>();
    properties.put("region", config.getRegion());
    properties.put("bucket", config.getBucket());
    if (config.getEndpoint() != null) {
        properties.put("endpoint", config.getEndpoint());
    }
    properties.put("usePathStyle", String.valueOf(config.isUsePathStyle()));
    return properties;
}
```

### Singleton Pattern

```java
private static S3ObjectStorage singletonInstance;

public static S3ObjectStorage createSingleton(S3Configuration config) 
        throws ChannelException {
    if (singletonInstance == null) {
        singletonInstance = createConnection(config);
    }
    return singletonInstance;
}

public static S3ObjectStorage getInstance() throws ChannelException {
    if (singletonInstance == null) {
        throw new ChannelException("Singleton not initialized. Call createSingleton first.");
    }
    return singletonInstance;
}

public static void closeSingleton() {
    if (singletonInstance != null) {
        singletonInstance.close();
        singletonInstance = null;
    }
}
```

---

## Exception Handling

### Exception Contract

All S3ObjectStorage operations throw `ChannelException` (checked exception):

```java
public class ChannelException extends Exception {
    public ChannelException(String message) { ... }
    public ChannelException(String message, Throwable cause) { ... }
}
```

### AWS SDK Exception Mapping

| AWS Exception | Handling |
|---|---|
| NoSuchBucketException | Throw ChannelException during connect |
| NoSuchKeyException | Return false in pull (graceful) |
| InvalidBucketNameException | Throw ChannelException |
| AmazonS3Exception (auth) | Throw ChannelException |
| AmazonServiceException | Throw ChannelException |
| SdkClientException | Throw ChannelException |

### Graceful Degradation

- **objectExists()**: Returns false (doesn't throw) for missing objects
- **pull()**: Returns PullResult with success=false (doesn't throw) for missing objects
- **Connection Errors**: Always throw ChannelException (fail-fast)

---

## Operation Details

### Push Operation Details

**S3 Request**: PutObjectRequest
- bucket: From S3Configuration
- key: From ChannelMessage
- contentType: From ChannelMessage headers
- metadata: From ChannelMessage headers (x-* prefix)
- body: ChannelMessage payload

**S3 Response**: PutObjectResponse
- eTag: Extracted to result metadata
- versionId: Not extracted (versioning not used)
- httpStatusCode: Checked by SDK

**Result**: OperationResult with metadata (key, bucket, eTag, size)

### Pull Operation Details

**S3 Request**: GetObjectRequest
- bucket: From S3Configuration
- key: From PullRequest

**S3 Response**: GetObjectResponse + payload bytes
- payload: Extracted as ChannelMessage
- contentType: Included in message headers
- eTag: Included in message headers

**Result**: PullResult with ChannelMessage (payload + headers)

**Special Case**: NoSuchKeyException caught, returns PullResult(false) instead of throwing

### Query Operation Details

**S3 Request**: ListObjectsV2Request
- bucket: From S3Configuration
- prefix: From QueryRequest filter (or empty)
- maxKeys: 1000 (pagination)

**S3 Response**: ListObjectsV2Response
- contents: List<S3Object> with key, size, eTag, lastModified

**Result**: QueryResult with records (List<Map>)

**Pagination**: Currently fetches 1000 objects max. For larger buckets, consider implementing pagination loop with isTruncated() and continuationToken.

---

## Testing

### Test Structure (AAA Pattern)

```java
public class S3ObjectStorageTest {
    
    @DisplayName("Should create S3Configuration with properties")
    @Test
    void testCreateS3Configuration() {
        // Arrange
        S3Configuration config = new S3Configuration();
        
        // Act
        config.setRegion("us-east-1");
        config.setBucket("test-bucket");
        
        // Assert
        assertEquals("us-east-1", config.getRegion());
        assertEquals("test-bucket", config.getBucket());
    }
    
    // ... more tests
}
```

### Test Categories

1. **Configuration Tests**: Creation, getters/setters
2. **Connection Tests**: Factory, singleton lifecycle
3. **Feature Tests**: Path-style, custom endpoint
4. **Integration Tests**: Mock S3 operations

### Running Tests

```bash
mvn clean test              # All tests
mvn test -Dtest=S3ObjectStorageTest  # Single class
mvn test -Dtest=S3ObjectStorageTest#testCreateS3Configuration  # Single test
```

---

## Performance Tuning

### Connection Pooling

AWS SDK v2 automatically manages connection pooling:

```java
// Default: 10 connections per endpoint
// Recommended for multi-threaded apps: 5-20 threads
```

### Request Retries

AWS SDK v2 default retry strategy:
- 3 automatic retries for transient errors
- Exponential backoff (base 1 second)
- No custom configuration recommended

### Large Objects

Current implementation uses `getObjectAsBytes()` which loads entire object into memory:

```java
// For objects >100MB, consider streaming:
ResponseInputStream<GetObjectResponse> is = s3Client.getObject(request);
```

### Batch Operations

Instead of:
```java
for (String key : keys) {
    storage.push(new ChannelMessage(key, data));  // Sequential
}
```

Consider:
```java
ExecutorService executor = Executors.newFixedThreadPool(10);
for (String key : keys) {
    executor.submit(() -> storage.push(new ChannelMessage(key, data)));  // Parallel
}
executor.shutdown();
```

---

## Extending the Implementation

### Custom Metadata Handling

Add to `push()` method to handle custom headers:

```java
if (headers != null && headers.containsKey("x-custom-header")) {
    Map<String, String> metadata = new HashMap<>();
    metadata.put("x-custom-header", headers.get("x-custom-header"));
    requestBuilder.metadata(metadata);
}
```

### Multipart Upload for Large Objects

Implement for objects >100MB:

```java
// Use ListParts, UploadPart, CompleteMultipartUpload instead of putObject
```

### Bucket Versioning Support

Add to configuration:

```java
private boolean enableVersioning = false;

// Check with GetBucketVersioning
// Return versionId in OperationResult
```

### Server-Side Encryption

Add to configuration:

```java
private String kmsKeyId;

// In putObject:
requestBuilder.serverSideEncryption(ServerSideEncryption.AWS_KMS);
requestBuilder.ssekmsKeyId(kmsKeyId);
```

### CORS and Access Control Lists (ACL)

Add to configuration and `doConnect()`:

```java
// Set bucket ACL
// Configure CORS policy
// Implement pre-signed URL generation
```

---

**See [README.md](README.md), [PROJECT_SUMMARY.md](PROJECT_SUMMARY.md), and [EXAMPLES.md](EXAMPLES.md) for more information.**
