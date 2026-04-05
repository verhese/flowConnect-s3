# Flow Connect S3 - Code Examples

Practical examples for common S3 operations using the Flow Connect S3 connector.

## Table of Contents

1. [Basic Connection](#basic-connection)
2. [Push Operations (Upload)](#push-operations-upload)
3. [Pull Operations (Download)](#pull-operations-download)
4. [Query Operations (List)](#query-operations-list)
5. [Error Handling](#error-handling)
6. [Advanced Scenarios](#advanced-scenarios)
7. [S3-Compatible Services](#s3-compatible-services)

---

## Basic Connection

### AWS S3 Connection

```java
import com.flow.connect.s3.S3Configuration;
import com.flow.connect.s3.S3ConnectionFactory;
import com.flow.connect.s3.S3ObjectStorage;

public class AwsS3Example {
    public static void main(String[] args) throws Exception {
        // Create configuration
        S3Configuration config = new S3Configuration();
        config.setRegion("us-west-2");
        config.setBucket("production-data");
        config.setAccessKeyId("AKIAIOSFODNN7EXAMPLE");
        config.setSecretAccessKey("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY");
        
        // Create connection
        S3ObjectStorage storage = S3ConnectionFactory.createConnection(config);
        System.out.println("✓ Connected to AWS S3");
        
        // Use storage...
        
        // Cleanup
        storage.close();
    }
}
```

### Singleton Pattern Connection

```java
import com.flow.connect.s3.S3ConnectionFactory;

public class SingletonExample {
    public static void main(String[] args) throws Exception {
        S3Configuration config = new S3Configuration();
        config.setRegion("us-east-1");
        config.setBucket("my-bucket");
        config.setAccessKeyId("YOUR_KEY");
        config.setSecretAccessKey("YOUR_SECRET");
        
        // Create singleton - subsequent calls return same instance
        S3ObjectStorage storage1 = S3ConnectionFactory.createSingleton(config);
        S3ObjectStorage storage2 = S3ConnectionFactory.createSingleton(config);
        
        // Same instance
        assert storage1 == storage2;
        System.out.println("✓ Singleton pattern working");
        
        // Get existing singleton
        S3ObjectStorage existing = S3ConnectionFactory.getInstance();
        assert existing == storage1;
        
        // Cleanup
        S3ConnectionFactory.closeSingleton();
    }
}
```

---

## Push Operations (Upload)

### Upload Simple Text

```java
import com.flow.connect.model.ChannelMessage;
import com.flow.connect.model.OperationResult;
import java.nio.charset.StandardCharsets;

public class UploadTextExample {
    public void uploadText(S3ObjectStorage storage) throws Exception {
        // Create message with text data
        String text = "Hello, S3! This is Flow Connect.";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        
        ChannelMessage message = new ChannelMessage("message.txt", data);
        
        // Push (upload)
        OperationResult result = storage.push(message);
        
        if (result.success()) {
            System.out.println("✓ Uploaded successfully");
            System.out.println("  Key: " + result.metadata().get("key"));
            System.out.println("  ETag: " + result.metadata().get("eTag"));
            System.out.println("  Size: " + result.metadata().get("size") + " bytes");
        }
    }
}
```

### Upload Binary File

```java
import java.nio.file.Files;
import java.nio.file.Paths;

public class UploadBinaryExample {
    public void uploadFile(S3ObjectStorage storage, String filePath) throws Exception {
        // Read file as binary
        byte[] data = Files.readAllBytes(Paths.get(filePath));
        
        // Create message
        ChannelMessage message = new ChannelMessage("documents/report.pdf", data);
        
        // Push
        OperationResult result = storage.push(message);
        System.out.println("✓ Uploaded " + data.length + " bytes");
    }
}
```

### Upload with Metadata

```java
import java.util.HashMap;
import java.util.Map;

public class UploadWithMetadataExample {
    public void uploadWithMetadata(S3ObjectStorage storage, String content) throws Exception {
        byte[] data = content.getBytes(StandardCharsets.UTF_8);
        
        // Add custom metadata
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("x-custom-metadata", "my-value");
        headers.put("Cache-Control", "public, max-age=3600");
        
        ChannelMessage message = new ChannelMessage("data.json", data, headers);
        
        // Push
        OperationResult result = storage.push(message);
        System.out.println("✓ Uploaded with metadata");
    }
}
```

### Bulk Upload

```java
import java.util.ArrayList;
import java.util.List;

public class BulkUploadExample {
    public void uploadMultiple(S3ObjectStorage storage, Map<String, byte[]> objects) throws Exception {
        List<String> uploaded = new ArrayList<>();
        
        for (String key : objects.keySet()) {
            try {
                ChannelMessage message = new ChannelMessage(key, objects.get(key));
                OperationResult result = storage.push(message);
                if (result.success()) {
                    uploaded.add(key);
                }
            } catch (Exception e) {
                System.err.println("Failed to upload " + key + ": " + e.getMessage());
            }
        }
        
        System.out.println("✓ Uploaded " + uploaded.size() + " of " + objects.size() + " objects");
    }
}
```

---

## Pull Operations (Download)

### Download Single Object

```java
import com.flow.connect.model.PullRequest;
import com.flow.connect.model.PullResult;
import com.flow.connect.model.ChannelMessage;

public class DownloadExample {
    public void downloadObject(S3ObjectStorage storage, String key) throws Exception {
        // Create pull request
        PullRequest request = new PullRequest(key, null);
        
        // Pull (download)
        PullResult result = storage.pull(request);
        
        if (result.success()) {
            List<ChannelMessage> messages = result.messages();
            
            for (ChannelMessage msg : messages) {
                byte[] data = msg.payload();
                String content = new String(data, StandardCharsets.UTF_8);
                System.out.println("✓ Downloaded " + data.length + " bytes");
                System.out.println("Content: " + content);
            }
        } else {
            System.err.println("✗ Download failed");
        }
    }
}
```

### Download to File

```java
import java.nio.file.Files;
import java.nio.file.Paths;

public class DownloadToFileExample {
    public void downloadToFile(S3ObjectStorage storage, String key, String outputPath) throws Exception {
        PullRequest request = new PullRequest(key, null);
        PullResult result = storage.pull(request);
        
        if (result.success() && !result.messages().isEmpty()) {
            byte[] data = result.messages().get(0).payload();
            Files.write(Paths.get(outputPath), data);
            System.out.println("✓ Saved to " + outputPath);
        }
    }
}
```

### Download with Error Handling

```java
import com.flow.connect.exception.ChannelException;

public class DownloadWithErrorHandlingExample {
    public void safeDownload(S3ObjectStorage storage, String key) throws Exception {
        try {
            // Check if object exists first
            if (!storage.objectExists(key)) {
                System.err.println("✗ Object does not exist: " + key);
                return;
            }
            
            PullRequest request = new PullRequest(key, null);
            PullResult result = storage.pull(request);
            
            if (result.success()) {
                System.out.println("✓ Downloaded " + result.messages().size() + " messages");
            }
        } catch (ChannelException e) {
            System.err.println("✗ Download error: " + e.getMessage());
            // Implement retry logic here if needed
        }
    }
}
```

---

## Query Operations (List)

### List All Objects

```java
import com.flow.connect.model.QueryRequest;
import com.flow.connect.model.QueryResult;
import java.util.Map;

public class ListAllExample {
    public void listAllObjects(S3ObjectStorage storage) throws Exception {
        // Query all objects (empty prefix)
        QueryRequest request = new QueryRequest(Map.of("prefix", ""));
        QueryResult result = storage.query(request);
        
        System.out.println("Total objects: " + result.records().size());
        
        for (Map<String, String> record : result.records()) {
            System.out.println("- " + record.get("key"));
        }
    }
}
```

### List with Prefix Filter

```java
public class ListWithPrefixExample {
    public void listByPrefix(S3ObjectStorage storage, String prefix) throws Exception {
        QueryRequest request = new QueryRequest(Map.of("prefix", prefix));
        QueryResult result = storage.query(request);
        
        System.out.println(prefix + ": " + result.records().size() + " objects\n");
        
        for (Map<String, String> record : result.records()) {
            String key = record.get("key");
            String size = record.get("size");
            String lastModified = record.get("lastModified");
            
            System.out.printf("%-40s %10s bytes  %s\n", key, size, lastModified);
        }
    }
}
```

### List Objects with Size and Metadata

```java
public class ListWithDetailsExample {
    public void listWithDetails(S3ObjectStorage storage) throws Exception {
        QueryRequest request = new QueryRequest(Map.of("prefix", ""));
        QueryResult result = storage.query(request);
        
        long totalSize = 0;
        
        for (Map<String, String> record : result.records()) {
            long size = Long.parseLong(record.get("size"));
            totalSize += size;
            
            System.out.println("Key: " + record.get("key"));
            System.out.println("  Size: " + formatBytes(size));
            System.out.println("  Modified: " + record.get("lastModified"));
            System.out.println("  ETag: " + record.get("eTag"));
            System.out.println();
        }
        
        System.out.println("Total size: " + formatBytes(totalSize));
    }
    
    private String formatBytes(long bytes) {
        if (bytes <= 0) return "0 B";
        final String[] units = new String[]{"B", "KB", "MB", "GB"};
        int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
        return String.format("%.1f %s", bytes / Math.pow(1024, digitGroups), units[digitGroups]);
    }
}
```

### Filter Objects by Name Pattern

```java
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class FilterByPatternExample {
    public void listByPattern(S3ObjectStorage storage, String pattern) throws Exception {
        Pattern p = Pattern.compile(pattern);
        QueryRequest request = new QueryRequest(Map.of("prefix", ""));
        QueryResult result = storage.query(request);
        
        List<Map<String, String>> filtered = new ArrayList<>();
        
        for (Map<String, String> record : result.records()) {
            if (p.matcher(record.get("key")).matches()) {
                filtered.add(record);
            }
        }
        
        System.out.println("Matching \"" + pattern + "\": " + filtered.size() + " objects");
        for (Map<String, String> record : filtered) {
            System.out.println("- " + record.get("key"));
        }
    }
}
```

---

## Error Handling

### Try-Catch with Detailed Logging

```java
import com.flow.connect.exception.ChannelException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ErrorHandlingExample {
    private static final Logger logger = LoggerFactory.getLogger(ErrorHandlingExample.class);
    
    public void handleErrors(S3ObjectStorage storage, String key) throws Exception {
        try {
            ChannelMessage message = new ChannelMessage(key, "data".getBytes());
            OperationResult result = storage.push(message);
            
            if (!result.success()) {
                logger.warn("Operation returned false: {}", result.error());
            }
        } catch (ChannelException e) {
            logger.error("Channel exception: type={}, message={}", 
                e.getClass().getSimpleName(), e.getMessage(), e);
        } catch (Exception e) {
            logger.error("Unexpected exception", e);
        }
    }
}
```

### Retry Logic

```java
public class RetryExample {
    private static final int MAX_RETRIES = 3;
    private static final long RETRY_DELAY_MS = 1000;
    
    public OperationResult pushWithRetry(S3ObjectStorage storage, ChannelMessage message) throws Exception {
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                OperationResult result = storage.push(message);
                if (result.success()) {
                    return result;
                }
            } catch (ChannelException e) {
                if (attempt == MAX_RETRIES) {
                    throw e;
                }
                System.out.println("Attempt " + attempt + " failed, retrying in " + RETRY_DELAY_MS + "ms...");
                Thread.sleep(RETRY_DELAY_MS * attempt); // Exponential backoff
            }
        }
        throw new Exception("All retries exhausted");
    }
}
```

---

## Advanced Scenarios

### Stream Processing

```java
import java.util.stream.Collectors;

public class StreamProcessingExample {
    public void processObjectsAsStream(S3ObjectStorage storage) throws Exception {
        QueryRequest request = new QueryRequest(Map.of("prefix", ""));
        QueryResult result = storage.query(request);
        
        // Filter, map, and collect using streams
        List<String> jsonFiles = result.records().stream()
            .map(r -> r.get("key"))
            .filter(key -> key.endsWith(".json"))
            .collect(Collectors.toList());
        
        System.out.println("JSON files: " + jsonFiles);
    }
}
```

### Conditional Operations

```java
public class ConditionalExample {
    public void uploadIfNotExists(S3ObjectStorage storage, String key, byte[] data) throws Exception {
        if (storage.objectExists(key)) {
            System.out.println("Object already exists: " + key);
            return;
        }
        
        ChannelMessage message = new ChannelMessage(key, data);
        OperationResult result = storage.push(message);
        System.out.println("✓ Uploaded new object: " + key);
    }
}
```

### Delete Old Objects

```java
public class DeleteExample {
    public void deleteOldObjects(S3ObjectStorage storage, String prefix, int ageHours) throws Exception {
        QueryRequest request = new QueryRequest(Map.of("prefix", prefix));
        QueryResult result = storage.query(request);
        
        long cutoffTime = System.currentTimeMillis() - (ageHours * 3600000L);
        int deleted = 0;
        
        for (Map<String, String> record : result.records()) {
            String key = record.get("key");
            long lastModified = Long.parseLong(record.get("lastModified"));
            
            if (lastModified < cutoffTime) {
                storage.deleteObject(key);
                deleted++;
                System.out.println("✓ Deleted: " + key);
            }
        }
        
        System.out.println("Total deleted: " + deleted + " objects");
    }
}
```

---

## S3-Compatible Services

### MinIO Configuration and Usage

```java
import com.flow.connect.s3.S3Configuration;
import com.flow.connect.s3.S3ConnectionFactory;

public class MinIOExample {
    public static void main(String[] args) throws Exception {
        // Configure for MinIO
        S3Configuration config = new S3Configuration();
        config.setRegion("us-east-1");
        config.setBucket("testbucket");
        config.setEndpoint("http://localhost:9000");
        config.setUsePathStyle(true);
        config.setAccessKeyId("minioadmin");
        config.setSecretAccessKey("minioadmin");
        
        // Connect
        S3ObjectStorage storage = S3ConnectionFactory.createConnection(config);
        
        // Use normally - operations are identical to AWS S3
        QueryRequest request = new QueryRequest(Map.of("prefix", ""));
        QueryResult result = storage.query(request);
        System.out.println("Objects in MinIO: " + result.records().size());
        
        storage.close();
    }
}
```

### DigitalOcean Spaces

```java
public class DigitalOceanSpacesExample {
    public static void main(String[] args) throws Exception {
        S3Configuration config = new S3Configuration();
        config.setRegion("nyc3");
        config.setBucket("my-space");
        config.setEndpoint("https://nyc3.digitaloceanspaces.com");
        config.setAccessKeyId("DO_SPACES_KEY");
        config.setSecretAccessKey("DO_SPACES_SECRET");
        
        S3ObjectStorage storage = S3ConnectionFactory.createConnection(config);
        
        // Now use for CDN operations
        byte[] data = "CDN Content".getBytes();
        ChannelMessage message = new ChannelMessage("cdn/file.txt", data);
        OperationResult result = storage.push(message);
        
        System.out.println("✓ Published to CDN");
        storage.close();
    }
}
```

### Custom S3-Compatible Endpoint

```java
public class CustomEndpointExample {
    public static void main(String[] args) throws Exception {
        S3Configuration config = new S3Configuration();
        config.setRegion("custom");
        config.setBucket("data-bucket");
        config.setEndpoint("https://s3.custom-provider.io");
        config.setUsePathStyle(true);
        config.setAccessKeyId("YOUR_KEY");
        config.setSecretAccessKey("YOUR_SECRET");
        
        S3ObjectStorage storage = S3ConnectionFactory.createConnection(config);
        // All operations work the same way
        storage.close();
    }
}
```

---

## Complete Application Example

```java
public class CompleteExample {
    private S3ObjectStorage storage;
    
    public void initialize() throws Exception {
        S3Configuration config = new S3Configuration();
        config.setRegion("us-east-1");
        config.setBucket("my-app-bucket");
        config.setAccessKeyId(System.getenv("AWS_ACCESS_KEY_ID"));
        config.setSecretAccessKey(System.getenv("AWS_SECRET_ACCESS_KEY"));
        
        storage = S3ConnectionFactory.createConnection(config);
    }
    
    public void uploadDocument(String name, byte[] contents) throws Exception {
        ChannelMessage message = new ChannelMessage("documents/" + name, contents);
        storage.push(message);
        System.out.println("✓ Uploaded " + name);
    }
    
    public void listDocuments() throws Exception {
        QueryRequest request = new QueryRequest(Map.of("prefix", "documents/"));
        QueryResult result = storage.query(request);
        
        for (Map<String, String> doc : result.records()) {
            System.out.println(doc.get("key"));
        }
    }
    
    public void cleanup() {
        storage.close();
    }
}
```

---

**See [README.md](README.md), [QUICKSTART.md](QUICKSTART.md), and [IMPLEMENTATION_GUIDE.md](IMPLEMENTATION_GUIDE.md) for more information.**
