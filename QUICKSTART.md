# Flow Connect S3 - Quick Start Guide

Get up and running with S3 Object Storage in 10 minutes.

## Prerequisites

- Java 25+
- Maven 3.8.1+
- AWS S3 bucket (or local MinIO instance)
- Access credentials

## Step 1: Add Dependency (2 minutes)

In your `pom.xml`:

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/verhese/*</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.flow.connect</groupId>
    <artifactId>flow-connect-s3</artifactId>
    <version>0.0.3</version>
</dependency>
```

See [README.md](README.md#add-as-maven-dependency) for GitHub Packages authentication.

Then run:
```bash
mvn clean install
```

## Step 2: Create Configuration (2 minutes)

Create an `S3Configuration` object with your credentials:

**For AWS S3:**
```java
import com.flow.connect.s3.S3Configuration;
import com.flow.connect.s3.S3ConnectionFactory;

S3Configuration config = new S3Configuration();
config.setRegion("us-east-1");                    // Your AWS region
config.setBucket("my-bucket");                    // Your bucket name
config.setAccessKeyId("AKIAIOSFODNN7EXAMPLE");   // Your access key
config.setSecretAccessKey("wJalrXUtnFEMI...");   // Your secret key
```

**For Local MinIO:**
```java
S3Configuration config = new S3Configuration();
config.setRegion("minio");
config.setBucket("test-bucket");
config.setEndpoint("http://localhost:9000");
config.setUsePathStyle(true);
config.setAccessKeyId("minioadmin");
config.setSecretAccessKey("minioadmin");
```

## Step 3: Create Connection (2 minutes)

```java
import com.flow.connect.s3.S3ObjectStorage;
import com.flow.connect.s3.S3ConnectionFactory;

// Create connection
S3ObjectStorage storage = S3ConnectionFactory.createConnection(config);

// Optional: Create singleton for app-wide access
S3ObjectStorage singleton = S3ConnectionFactory.createSingleton(config);
```

## Step 4: Upload Objects (2 minutes)

Upload files or data to your bucket:

```java
import com.flow.connect.model.ChannelMessage;
import com.flow.connect.model.OperationResult;
import java.nio.charset.StandardCharsets;

// Upload text
byte[] data = "Hello, S3!".getBytes(StandardCharsets.UTF_8);
ChannelMessage message = new ChannelMessage("greetings.txt", data);

try {
    OperationResult result = storage.push(message);
    System.out.println("Uploaded successfully!");
    System.out.println("Key: " + result.metadata().get("key"));
    System.out.println("ETag: " + result.metadata().get("eTag"));
} catch (ChannelException e) {
    System.err.println("Upload failed: " + e.getMessage());
}
```

## Step 5: Download Objects (2 minutes)

Retrieve objects from your bucket:

```java
import com.flow.connect.model.PullRequest;
import com.flow.connect.model.PullResult;

// Download object
PullRequest request = new PullRequest("greetings.txt", null);

try {
    PullResult result = storage.pull(request);
    if (result.success()) {
        for (ChannelMessage msg : result.messages()) {
            String content = new String(msg.payload(), StandardCharsets.UTF_8);
            System.out.println("Downloaded: " + content);
        }
    }
} catch (ChannelException e) {
    System.err.println("Download failed: " + e.getMessage());
}
```

## Step 6: List Objects (2 minutes)

Query and list objects in your bucket:

```java
import com.flow.connect.model.QueryRequest;
import com.flow.connect.model.QueryResult;
import java.util.Map;

// List all objects
QueryRequest request = new QueryRequest(Map.of("prefix", ""));

try {
    QueryResult result = storage.query(request);
    System.out.println("Total objects: " + result.records().size());
    
    for (Map<String, String> record : result.records()) {
        System.out.println("- " + record.get("key") + " (" + record.get("size") + " bytes)");
    }
} catch (ChannelException e) {
    System.err.println("Query failed: " + e.getMessage());
}
```

## Step 7: Filter Objects (optional - 1 minute)

List objects with a prefix filter:

```java
// List objects starting with "documents/"
QueryRequest request = new QueryRequest(Map.of("prefix", "documents/"));

QueryResult result = storage.query(request);
for (Map<String, String> record : result.records()) {
    System.out.println(record.get("key"));
}
```

## Step 8: Cleanup (1 minute)

Always close your connection when done:

```java
// Close single connection
storage.close();

// Or close singleton (if using singleton pattern)
S3ConnectionFactory.closeSingleton();
```

## Complete Example

```java
import com.flow.connect.s3.*;
import com.flow.connect.model.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class S3Example {
    public static void main(String[] args) {
        try {
            // 1. Configure
            S3Configuration config = new S3Configuration();
            config.setRegion("us-east-1");
            config.setBucket("my-bucket");
            config.setAccessKeyId("YOUR_KEY");
            config.setSecretAccessKey("YOUR_SECRET");
            
            // 2. Connect
            S3ObjectStorage storage = S3ConnectionFactory.createConnection(config);
            
            // 3. Upload
            byte[] data = "Hello, Flow Connect S3!".getBytes(StandardCharsets.UTF_8);
            ChannelMessage message = new ChannelMessage("hello.txt", data);
            OperationResult pushResult = storage.push(message);
            System.out.println("✓ Uploaded: " + pushResult.metadata().get("key"));
            
            // 4. Download
            PullRequest pullReq = new PullRequest("hello.txt", null);
            PullResult pullResult = storage.pull(pullReq);
            String content = new String(pullResult.messages().get(0).payload());
            System.out.println("✓ Downloaded: " + content);
            
            // 5. List
            QueryRequest queryReq = new QueryRequest(Map.of("prefix", ""));
            QueryResult queryResult = storage.query(queryReq);
            System.out.println("✓ Found " + queryResult.records().size() + " objects");
            
            // 6. Cleanup
            storage.close();
            
        } catch (ChannelException e) {
            e.printStackTrace();
        }
    }
}
```

## Tests

Run the project tests to verify everything works:

```bash
mvn clean test
```

Expected output:
```
[INFO] Running com.flow.connect.s3.S3ObjectStorageTest
[INFO] ✓ testCreateS3Configuration
[INFO] ✓ testCreateS3ObjectStorage
[INFO] ✓ testConnectionConfiguration
[INFO] ✓ testPathStyleAddressing
[INFO] ✓ testCustomEndpoint
[INFO] ✓ testSingletonPattern
[INFO] ✓ testFactoryCreation
[INFO] Tests run: 7, Failures: 0, Errors: 0
```

## Troubleshooting

### "Access to codePointCount() is forbidden"
**Solution**: Ensure you're using Java 25+. Check: `java -version`

### "Invalid access key / Secret key is invalid"
**Solution**: Check your AWS/MinIO credentials are correct. Re-create credentials in AWS Console or MinIO web UI.

### "The bucket does not exist"
**Solution**: Verify bucket name in configuration matches actual bucket name exactly (case-sensitive).

### NoSuchKeyException when pulling
**Solution**: The object key doesn't exist. Use query() to list available objects first.

### Connection timeout to MinIO
**Solution**: Ensure MinIO service is running and endpoint URL is accessible:
```bash
# MinIO health check
curl http://localhost:9000/minio/health/live
```

## Next Steps

- **See [EXAMPLES.md](EXAMPLES.md)** for more code examples
- **See [IMPLEMENTATION_GUIDE.md](IMPLEMENTATION_GUIDE.md)** for technical details
- **See [PROJECT_SUMMARY.md](PROJECT_SUMMARY.md)** for architecture overview
- **See [README.md](README.md)** for full documentation

## Environment Variables

Optional: Set credentials as environment variables instead of hardcoding:

```java
String accessKey = System.getenv("AWS_ACCESS_KEY_ID");
String secretKey = System.getenv("AWS_SECRET_ACCESS_KEY");
String bucket = System.getenv("S3_BUCKET");
String region = System.getenv("AWS_REGION");

config.setAccessKeyId(accessKey);
config.setSecretAccessKey(secretKey);
config.setBucket(bucket);
config.setRegion(region);
```

Then set before running:
```bash
set AWS_ACCESS_KEY_ID=AKIA...
set AWS_SECRET_ACCESS_KEY=wJalrXUtnF...
set S3_BUCKET=my-bucket
set AWS_REGION=us-east-1

java -cp target/flow-connect-s3-0.0.1.jar S3Example
```

---

**Estimated Time**: 10 minutes  
**Difficulty**: Beginner  
**Next**: [EXAMPLES.md](EXAMPLES.md)
