---
description: "Flow Connect S3 project conventions, build commands, architecture patterns, and development guidelines"
---

# Flow Connect S3 - Copilot Instructions

## Project Overview

**flow-connect-s3** is a Maven-based Java 25 implementation of the S3 Object Storage connector for the Flow Connect API ecosystem. It provides standard connectivity to AWS S3 and S3-compatible services (MinIO, DigitalOcean Spaces, etc.).

- **Group ID**: `com.flow.connect`
- **Artifact ID**: `flow-connect-s3`
- **Version**: `0.0.1`
- **Java**: 25+
- **Build System**: Maven 3.8.1+

## Quick Commands

### Build & Test
```bash
mvn clean compile          # Compile only
mvn clean test            # Compile + test
mvn clean package         # Build JAR
mvn clean install         # Build + install to ~/.m2/repository
mvn clean deploy          # Build + publish to GitHub Packages (requires auth)
```

### Common Tasks
```bash
# Run specific test
mvn test -Dtest=S3ObjectStorageTest

# Skip tests during build
mvn clean package -DskipTests

# View dependency tree
mvn dependency:tree

# Run assembly (fat JAR)
mvn assembly:single
```

## Project Structure

```
s3/
├── .github/
│   └── copilot-instructions.md    (this file)
├── pom.xml                        (Maven configuration)
├── README.md                      (User guide)
├── DEPLOYMENT.md                  (Deployment guide)
├── src/main/java/com/flow/connect/s3/
│   ├── FlowConnectApi.java        (Interface - implements API contract)
│   ├── S3Configuration.java       (Configuration model)
│   ├── S3ObjectStorage.java       (Main implementation)
│   └── S3ConnectionFactory.java   (Factory & singleton pattern)
├── src/main/resources/
│   └── logback.xml               (Logging configuration)
├── src/test/java/com/flow/connect/s3/
│   └── S3ObjectStorageTest.java  (7 unit tests)
└── target/                        (Build output)
```

## Architecture Patterns

### 1. FlowConnectApi Implementation
All implementations follow the **Plugin Pattern** by implementing `FlowConnectApi`:

```java
public class S3ObjectStorage implements FlowConnectApi {
    @Override
    public void initialize() { /* connect */ }
    
    @Override
    public boolean verifyConnection() { /* validate */ }
    
    @Override
    public void close() { /* cleanup */ }
    
    @Override
    public boolean isConnected() { /* status */ }
}
```

**When modifying**: Ensure all interface methods are implemented and maintain the contract semantics.

### 2. Configuration Model Pattern
`S3Configuration` is a mutable POJO that supports fluent API:

```java
S3Configuration config = new S3Configuration();
config.setRegion("us-east-1");
config.setBucket("my-bucket");
config.setEndpoint("http://localhost:9000");
config.setUsePathStyle(true);
```

**When modifying**: Add properties as private fields with getter/setter pairs. Update `toString()` for debugging.

### 3. Factory & Singleton Pattern
`S3ConnectionFactory` manages lifecycle:

```java
// One-off connection
S3ObjectStorage storage = S3ConnectionFactory.createConnection(config);

// Singleton pattern
S3ObjectStorage singleton = S3ConnectionFactory.createSingleton(config);
singleton.close();
S3ConnectionFactory.closeSingleton();
```

**When modifying**: Keep factory methods static. Maintain thread-safe singleton pattern.

### 4. Standard Operations
Key methods in `S3ObjectStorage`:

- `listObjects(prefix)` - List objects with filtering
- `objectExists(key)` - Check if object exists
- `deleteObject(key)` - Delete object
- `getClient()` - Access raw S3Client for advanced ops
- `getConfiguration()` - Access configuration

**When modifying**: Add new operations as public methods. Keep error handling consistent.

## Naming Conventions

| Context | Pattern | Examples |
|---------|---------|----------|
| **Package** | `com.flow.connect.{module}` | `com.flow.connect.s3` |
| **Classes** | Domain + **Storage** or **Factory** | `S3ObjectStorage`, `S3ConnectionFactory` |
| **Interfaces** | API contract name | `FlowConnectApi` |
| **Config Classes** | Domain + **Configuration** | `S3Configuration` |
| **Test Classes** | {Class}**Test** | `S3ObjectStorageTest` |
| **Variables** | camelCase | `s3Client`, `bucketName`, `config` |
| **Constants** | UPPER_SNAKE_CASE | `REGION_US_EAST_1` |
| **Methods** | verbNoun (get/set/is/verify/list/create) | `verifyConnection()`, `objectExists()` |

## Dependency Management

### Core Dependencies
All versions sync with ecosystem projects (api, eongw):

```xml
<!-- Flow Connect API (interface contract) -->
<dependency>
    <groupId>com.flow.connect</groupId>
    <artifactId>flow-connect-api</artifactId>
    <version>${flow-connect.version}</version>
</dependency>

<!-- AWS SDK v2 for S3 -->
<dependency>
    <groupId>software.amazon.awssdk</groupId>
    <artifactId>s3</artifactId>
    <version>${aws-java-sdk.version}</version>
</dependency>

<!-- Logging (SLF4J API + Logback) -->
<dependency>
    <groupId>org.slf4j</groupId>
    <artifactId>slf4j-api</artifactId>
    <version>2.0.7</version>
</dependency>
<dependency>
    <groupId>ch.qos.logback</groupId>
    <artifactId>logback-classic</artifactId>
    <version>1.5.32</version>
</dependency>

<!-- Testing -->
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>5.9.2</version>
    <scope>test</scope>
</dependency>
```

**Version Properties** (in pom.xml):
- `maven.compiler.release` = 25
- `flow-connect.version` = 0.0.2
- `aws-java-sdk.version` = 2.24.0
- `junit.version` = 5.9.2
- `slf4j.version` = 2.0.7
- `logback.version` = 1.5.32

**When updating dependencies**: Check pom.xml properties first; keep versions in sync with api & eongw projects.

## Logging

### Configuration
Logging is configured in `src/main/resources/logback.xml` with:
- **Default Level**: INFO
- **Package Level**: DEBUG for `com.flow.connect.s3`
- **Appender**: Console (formatted)

### Usage Pattern
```java
private static final Logger logger = LoggerFactory.getLogger(ClassName.class);

logger.debug("Detailed diagnostic info");     // During development
logger.info("Important operation succeeded");   // Normal flow
logger.warn("Recoverable issue");              // Issues we handle
logger.error("Operation failed", exception);   // Errors we don't handle
```

**When adding logging**: Use appropriate levels; avoid logging credentials or sensitive data.

## Testing

### Test Structure
- **Test Class**: `S3ObjectStorageTest` in `src/test/java/com/flow/connect/s3/`
- **Framework**: JUnit 5 Jupiter API
- **Current Coverage**: 7 unit tests
- **Naming**: `@DisplayName("Readable test description")`

### Test Conventions
```java
@DisplayName("Meaningful description of what behavior is tested")
@Test
void testMethodName() {
    // Arrange
    S3Configuration config = new S3Configuration();
    
    // Act
    S3ObjectStorage storage = new S3ObjectStorage(config);
    
    // Assert
    assertNotNull(storage);
    assertTrue(storage.getClass() != null);
}
```

**When adding tests**: Follow AAA pattern (Arrange-Act-Assert); use descriptive @DisplayName annotations; keep tests independent.

## Deployment

### Local Repository
`mvn clean install` installs the artifact into the standard local Maven repository (`~/.m2/repository`).

`flow-connect-api` resolves from `~/.m2/repository` (run `mvn clean install` in the sibling `api`
checkout after API changes) or from GitHub Packages when authenticated. The old shared file
repository (`C:/sysdata/flow/maven`) is no longer used.

### GitHub Packages
`<distributionManagement>` points to `https://maven.pkg.github.com/verhese/flowConnect-s3`.
CI (`.github/workflows/maven.yml`) builds and tests every push/PR, and publishes when a version
tag is pushed (or on manual dispatch with `publish` enabled). Published versions are immutable.

### Consumer Usage
Consumer POMs declare the repository (`id: github`, `https://maven.pkg.github.com/verhese/*`):

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/verhese/*</url>
    </repository>
</repositories>
```

```xml
<dependency>
    <groupId>com.flow.connect</groupId>
    <artifactId>flow-connect-s3</artifactId>
    <version>0.0.3</version>
</dependency>
```

In GitHub Actions, `actions/setup-java` configures the `github` server with the workflow token
(grant the consuming repository read access to the packages under **Manage Actions access**).
For local builds, add a `github` server with a classic PAT that has `read:packages` to
`~/.m2/settings.xml`.

## Plugin Configuration

### Maven Compiler (3.13.0)
```xml
<release>25</release>  <!-- Single property for source + target -->
```

### Maven Surefire (3.0.0-M9)
Runs all tests matching `**/*Test.java` pattern.

### Maven Assembly (3.6.0)
Creates fat JAR with dependencies:
```bash
mvn assembly:single  # Creates flow-connect-s3-0.0.1-jar-with-dependencies.jar
```

## Error Handling

### Exception Patterns
```java
// Network errors during initialization
try {
    s3Client = builder.build();
} catch (Exception e) {
    logger.error("Failed to initialize S3 connection", e);
    connected = false;
    throw new RuntimeException("Failed to initialize S3 connection", e);
}

// Missing object errors (expected)
try {
    s3Client.headObject(request);
    return true;
} catch (NoSuchKeyException e) {
    logger.debug("Object does not exist: {}", key);
    return false;
} catch (Exception e) {
    logger.warn("Error checking object existence: {}", key, e);
    return false;
}
```

**Convention**: Wrap checked exceptions; log appropriately by level; provide context.

## Common Development Scenarios

### Adding a New S3 Operation

1. **Design**: Write test first (TDD)
   ```java
   @Test
   @DisplayName("Should upload object to S3")
   void testUploadObject() { /* test code */ }
   ```

2. **Implement**: Add public method to `S3ObjectStorage`
   ```java
   public void uploadObject(String key, byte[] data) {
       // Implementation using s3Client
   }
   ```

3. **Log**: Add appropriate logging levels
4. **Test**: Run `mvn clean test`
5. **Deploy**: Run `mvn clean install`

### Updating Dependencies

1. **Change pom.xml** property value
2. **Run** `mvn clean dependency:tree` to verify
3. **Test**: Run `mvn clean test`
4. **Sync**: Check if same version exists in api/eongw projects

### Debugging Connection Issues

1. **Enable DEBUG logging**: Change logback.xml level to DEBUG
2. **Verify configuration**: Check `S3Configuration` toString() output
3. **Check credentials**: Run `S3ConnectionFactory.main()` with args
4. **Review logs**: Look for AWS SDK errors in console output

## Related Projects

- **flow-connect-api** (0.1.1): Pure interface definitions, zero dependencies
- **flow-connect-eongw** (0.0.3): Belgian customs notification gateway (similar deployment pattern)

All projects share:
- Same group ID: `com.flow.connect`
- Same Java version: 25+
- Same logging stack: SLF4J 2.0.7 + Logback 1.5.32
- Same test framework: JUnit 5.9.2
- Same deployment target: GitHub Packages

## Documentation

When making significant changes:
- Update **README.md** for user-facing features
- Update **DEPLOYMENT.md** for build/deployment changes
- Add inline code comments for complex logic
- Keep docstrings on public methods

## File Locations Reference

| Purpose | Location | Notes |
|---------|----------|-------|
| Maven config | `pom.xml` | Versions, dependencies, plugins |
| Main code | `src/main/java/com/flow/connect/s3/` | Production code |
| Tests | `src/test/java/com/flow/connect/s3/` | Unit tests |
| Logging config | `src/main/resources/logback.xml` | Log levels + format |
| User guide | `README.md` | Overview + usage examples |
| Deploy guide | `DEPLOYMENT.md` | Build/install instructions |
| These instructions | `.github/copilot-instructions.md` | Development guidelines |
