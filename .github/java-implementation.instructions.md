---
name: java-implementation-guide
description: "Use when: implementing new S3 operations, adding methods to existing classes, creating new S3Object Storage features, or designing new classes"
applyTo: "src/main/java/com/flow/connect/s3/**"
---

# Java Implementation Guide

## Project Conventions

### 1. Package Organization
```
com.flow.connect.s3/
├── FlowConnectApi.java         # Interface (inherited)
├── S3Configuration.java        # Configuration model
├── S3ObjectStorage.java        # Main implementation (10+ operations)
└── S3ConnectionFactory.java    # Factory + singleton + CLI
```

**When adding classes**: Place in `com.flow.connect.s3` package only. No subpackages unless domain grows significantly (e.g., `com.flow.connect.s3.auth`, `com.flow.connect.s3.models`).

### 2. Class Responsibilities

| Class | Purpose | Can Be Modified | Rules |
|-------|---------|-----------------|-------|
| `FlowConnectApi` | Interface contract | Read-only | All methods MUST be implemented by S3ObjectStorage |
| `S3Configuration` | Configuration holder | ✓ Add new config properties | Use POJO pattern with getters/setters; immutable is OK |
| `S3ObjectStorage` | Main S3 client wrapper | ✓ Add new S3 operations | Implement all FlowConnectApi methods; focus on public API |
| `S3ConnectionFactory` | Connection lifecycle mgmt | ✓ Add factory methods | Keep factory methods static; maintain singleton safety |

### 3. Logging Pattern

```java
// At class level
private static final Logger logger = LoggerFactory.getLogger(S3ObjectStorage.class);

// Usage in methods
logger.debug("Diagnostic info with {}: {}", "variable", value);
logger.info("Operation completed successfully");
logger.warn("Warning message", exception);
logger.error("Error message", exception);
```

**Log levels**:
- `DEBUG`: Detailed flow diagnostics (variables, state transitions)
- `INFO`: Important business operations (initialization, major steps)
- `WARN`: Recoverable problems (retryable failures, degraded behavior)
- `ERROR`: Fatal or unrecoverable problems

**Never log**: Credentials, API keys, authentication tokens, sensitive data.

## Common Implementation Patterns

### Pattern 1: Add a New S3 Operation

```java
public void newOperation(String key, Object param) {
    // 1. Validate state
    if (!connected || s3Client == null) {
        throw new RuntimeException("S3 client not initialized");
    }
    
    // 2. Log operation start
    logger.debug("Performing newOperation on key: {}", key);
    
    try {
        // 3. Build AWS request
        NewOperationRequest request = NewOperationRequest.builder()
                .bucket(config.getBucket())
                .key(key)
                .param(param)
                .build();
        
        // 4. Execute
        s3Client.newOperation(request);
        
        // 5. Log success
        logger.info("Operation completed for key: {}", key);
    } catch (SpecificAwsException e) {
        // 6. Handle known exceptions
        logger.debug("Expected exception occurred: {}", e.getMessage());
        return false;  // or handle gracefully
    } catch (Exception e) {
        // 7. Log and wrap unexpected exceptions
        logger.error("Failed to perform operation: {}", key, e);
        throw new RuntimeException("Failed to perform operation: " + key, e);
    }
}
```

**Rules**:
- Check connection state first
- Log operation start at DEBUG level
- Use AWS request builders
- Handle expected exceptions (NoSuchKey) gracefully
- Wrap unexpected exceptions
- Log success at INFO level
- Log errors at ERROR level with exception

### Pattern 2: Add a Configuration Property

```java
public class S3Configuration {
    private String newProperty;
    
    // Getter
    public String getNewProperty() {
        return newProperty;
    }
    
    // Setter
    public void setNewProperty(String newProperty) {
        this.newProperty = newProperty;
    }
    
    // Update toString()
    @Override
    public String toString() {
        return "S3Configuration{" +
                "region='" + region + '\'' +
                ", bucket='" + bucket + '\'' +
                ", newProperty='" + newProperty + '\'' +
                '}';
    }
}
```

**Rules**:
- Private field with public getter/setter
- Update `toString()` for debugging
- Use meaningful names: `newProperty`, not `prop` or `p`
- Document what property controls in JavaDoc (optional but recommended)

### Pattern 3: Add a Unit Test

```java
@DisplayName("Should perform operation and return expected result")
@Test
void testNewOperation() {
    // Arrange
    S3Configuration config = new S3Configuration();
    config.setRegion("us-east-1");
    config.setBucket("test-bucket");
    
    S3ObjectStorage storage = new S3ObjectStorage(config);
    
    // Act
    boolean result = storage.newOperation("test-key");
    
    // Assert
    assertTrue(result);
}
```

**Rules** (AAA pattern):
- `@DisplayName`: Describes behavior in plain English
- **Arrange**: Set up test data/mocks
- **Act**: Call the method being tested
- **Assert**: Verify expected outcome
- Test one behavior per method
- Use meaningful assertions with clear messages

### Pattern 4: Add a Factory Method

```java
public static S3ObjectStorage createConfiguredInstance(String region, String bucket) {
    S3Configuration config = new S3Configuration();
    config.setRegion(region);
    config.setBucket(bucket);
    
    S3ObjectStorage storage = new S3ObjectStorage(config);
    storage.initialize();
    
    return storage;
}
```

**Rules**:
- Static method only
- Return configured, initialized instance
- Document parameter requirements
- Let initialization throw if connection fails

## Naming Rules

### Variables and Parameters
```java
// Good
String bucketName;
int objectCount;
S3Configuration config;
List<String> objectKeys;

// Bad
String bn;                    // Unclear abbreviation
int count;                    // Too generic
S3Configuration c;            // Single-letter
List objects;                 // Type not in name
```

### Methods
```java
// Good
void initialize()             // Verb describing action
boolean verifyConnection()    // Verb + noun (action + target)
List<String> listObjects()    // List* for collections
void deleteObject(String key) // Verb + object

// Bad
void init()                   // Too abbreviated
boolean isVerified()          // Passive, doesn't indicate action
List objects()                // Ambiguous
void delete(String k)         // Parameter abbreviated
```

### Constants (if added)
```java
// Good
private static final String DEFAULT_REGION = "us-east-1";
private static final long TIMEOUT_MILLISECONDS = 30000;

// Bad
private static final String DR = "us-east-1";  // Unclear
static final long TIMEOUT = 30000;             // Not all caps, not final
```

## Exception Handling

### AWS-Specific Exceptions
```java
// Expected exceptions → log at DEBUG or lower, return gracefully
try {
    s3Client.headObject(request);
    return true;
} catch (NoSuchKeyException e) {
    logger.debug("Object not found: {}", key);
    return false;
}

// Transient errors → log at WARN, might retry
} catch (SdkServiceException e) {
    if (e.statusCode() >= 500) {
        logger.warn("Server error, might be transient: {}", e.getMessage());
        // Could implement retry logic
    }
}

// Unexpected errors → log at ERROR, wrap and throw
} catch (Exception e) {
    logger.error("Unexpected error during operation: {}", key, e);
    throw new RuntimeException("Operation failed: " + key, e);
}
```

### Custom Exceptions (if added)
```java
// Prefer RuntimeException subclass for unchecked exceptions
public class S3ConnectivityException extends RuntimeException {
    public S3ConnectivityException(String message) {
        super(message);
    }
    
    public S3ConnectivityException(String message, Throwable cause) {
        super(message, cause);
    }
}
```

## Documentation

### Public Methods (JavaDoc)
```java
/**
 * List objects in the S3 bucket with optional prefix filtering.
 *
 * @param prefix Optional prefix to filter objects; null or empty lists all
 * @return List of object keys; empty list if bucket is empty
 * @throws RuntimeException if connection not initialized or operation fails
 */
public List<String> listObjects(String prefix) { ... }
```

### Complex Implementation (Inline Comments)
```java
// Only if the "why" is non-obvious
public void complexMethod() {
    // S3 SDK uses immutable builders; we reassign to avoid long fluent chains
    S3ClientBuilder builder = S3Client.builder();
    
    if (config.getEndpoint() != null) {
        // Must disable virtual-hosted-style when using custom endpoint
        builder.endpointOverride(URI.create(config.getEndpoint()));
    }
}
```

**Rule**: No comments stating the obvious ("increment i", "return value"). Comments explain *why*, not *what*.

## Code Style

### Brace Style
```java
// Method opening brace on same line
public void method() {
    if (condition) {
        // code
    } else {
        // code
    }
}

// NOT
public void method()
{
    // code
}
```

### String Formatting
```java
// Prefer SLF4J placeholders over String.format
logger.debug("Key: {}, Value: {}", key, value);

// Over
logger.debug(String.format("Key: %s, Value: %s", key, value));
```

### Null Checks
```java
// Modern style (Objects.requireNonNull optional but clearer)
if (config == null) {
    throw new IllegalArgumentException("Config cannot be null");
}

// Over
if (config != null) {
    // use config
}
```

## Testing Conventions

### Test Class Location
```
src/test/java/com/flow/connect/s3/
├── S3ObjectStorageTest.java      # Tests for S3ObjectStorage class
├── S3ConfigurationTest.java      # Tests for S3Configuration class
└── S3ConnectionFactoryTest.java  # Tests for factory
```

### Test Method Naming
```
testBehavior_Given_Then()  // Option 1
testWhenConditionThen()    // Option 2
shouldBehaviorWhenCondition()  // Option 3 (recommended)

// Example
shouldReturnTrueWhenObjectExists()
shouldThrowRuntimeExceptionWhenNotConnected()
shouldInitializeClientWithCustomEndpoint()
```

### Running Tests
```bash
# All tests
mvn clean test

# Specific test class
mvn test -Dtest=S3ObjectStorageTest

# Specific test method
mvn test -Dtest=S3ObjectStorageTest#testBehavior
```

## Validation Checklist

Before committing code:

- [ ] Compiles without errors: `mvn clean compile`
- [ ] All tests pass: `mvn clean test`
- [ ] Package builds: `mvn clean package`
- [ ] No unused imports
- [ ] Logger is `private static final`
- [ ] Public methods have JavaDoc
- [ ] Exception handling matches pattern (DEBUG/WARN/ERROR as appropriate)
- [ ] Log messages include context (key, operation, parameter)
- [ ] No credentials or sensitive data in logs
- [ ] Naming follows conventions (camelCase methods, UPPER_CASE constants)
- [ ] Connection state checked before S3 operations
- [ ] New config properties are in S3Configuration
- [ ] New operations are in S3ObjectStorage

## Anti-Patterns to Avoid

❌ **Don't**: Create new classes unnecessarily
✓ **Do**: Add methods to S3ObjectStorage

❌ **Don't**: Use System.out.println for logging
✓ **Do**: Use logger.debug/info/warn/error

❌ **Don't**: Swallow exceptions silently
✓ **Do**: Log at appropriate level and either handle or rethrow

❌ **Don't**: Hardcode AWS config values
✓ **Do**: Use S3Configuration properties

❌ **Don't**: Create utility classes without clear purpose
✓ **Do**: Keep code in domain classes (S3ObjectStorage, S3Configuration)

❌ **Don't**: Log in loops or frequent paths without isDebugEnabled
✓ **Do**: Use logger.debug which is already optimized

❌ **Don't**: Mix configuration logic with operation logic
✓ **Do**: Keep config in S3Configuration, operations in S3ObjectStorage
