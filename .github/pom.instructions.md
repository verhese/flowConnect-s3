---
name: pom-instructions
description: "Use when: modifying pom.xml, updating dependencies, changing Maven plugins, or managing project versions"
applyTo: "pom.xml"
---

# POM.xml Configuration Guide

## Structure Overview

The `pom.xml` follows this hierarchy:

1. **Project metadata** (groupId, artifactId, version, name, description)
2. **Properties** (version variables for easy management)
3. **Dependencies** (project requirements)
4. **Build plugins** (compilation, testing, deployment)
5. **Repositories** (where to fetch dependencies)

## Sections

### Project Metadata
```xml
<groupId>com.flow.connect</groupId>
<artifactId>flow-connect-s3</artifactId>
<version>0.0.1</version>
<packaging>jar</packaging>
<name>flow-connect-s3</name>
<description>S3 Object Storage Connector Implementation for Flow Connect API</description>
```

**When modifying version**: Only change here; all references use `${project.version}`. Follow semantic versioning: 0.0.x for pre-release.

### Properties Section
All library versions are **centralized** here:

```xml
<properties>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    <maven.compiler.release>25</maven.compiler.release>
    <flow-connect.version>0.0.2</flow-connect.version>
    <aws-java-sdk.version>2.24.0</aws-java-sdk.version>
    <junit.version>5.9.2</junit.version>
    <slf4j.version>2.0.7</slf4j.version>
    <logback.version>1.5.32</logback.version>
</properties>
```

**Best practice**: Always use `${property.name}` instead of hardcoding versions. This makes updates easier and prevents version mismatches.

**When updating a library**: Change the property value once here, not in each \<dependency\> entry.

### Dependencies Section

#### Category: Flow Connect API
```xml
<!-- FlowConnect API -->
<dependency>
    <groupId>com.flow.connect</groupId>
    <artifactId>flow-connect-api</artifactId>
    <version>${flow-connect.version}</version>
</dependency>
```

**Constraint**: Must match the version installed in `~/.m2/repository` or published to GitHub Packages. Check before updating.

#### Category: AWS SDK v2
```xml
<!-- AWS SDK v2 for S3 -->
<dependency>
    <groupId>software.amazon.awssdk</groupId>
    <artifactId>s3</artifactId>
    <version>${aws-java-sdk.version}</version>
</dependency>
```

**Note**: SDK v2 requires Java 8+; using Java 25 is fully compatible.

#### Category: Logging
```xml
<!-- Logging -->
<dependency>
    <groupId>org.slf4j</groupId>
    <artifactId>slf4j-api</artifactId>
    <version>${slf4j.version}</version>
</dependency>
<dependency>
    <groupId>ch.qos.logback</groupId>
    <artifactId>logback-classic</artifactId>
    <version>${logback.version}</version>
</dependency>
```

**Convention**: All projects use SLF4J API (not org.apache.log4j or java.util.logging). Logback is the implementation.

#### Category: Testing
```xml
<!-- Testing -->
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>${junit.version}</version>
    <scope>test</scope>
</dependency>
```

**Scope is critical**: `<scope>test</scope>` ensures JUnit is not included in packaged JAR.

### Build Plugins Section

#### Maven Compiler Plugin (3.13.0)
```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <version>3.13.0</version>
    <configuration>
        <release>${maven.compiler.release}</release>
    </configuration>
</plugin>
```

**Why `<release>` not `<source>/<target>`**: The release property automatically sets both source and target. Cleaner, less error-prone.

#### Maven Surefire Plugin (3.0.0-M9)
```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-surefire-plugin</artifactId>
    <version>3.0.0-M9</version>
</plugin>
```

**What it does**: Runs all `**/*Test.java` files during `mvn test`. Configuration section is minimal because defaults work.

#### GitHub Packages Deployment
No `maven-deploy-plugin` execution is bound to the lifecycle. `mvn install` only installs
into `~/.m2/repository`; publishing uses `<distributionManagement>`:

```xml
<distributionManagement>
    <repository>
        <id>github</id>
        <name>GitHub Packages (flowConnect-s3)</name>
        <url>https://maven.pkg.github.com/verhese/flowConnect-s3</url>
    </repository>
</distributionManagement>
```

**Key detail**: `mvn deploy` publishes to GitHub Packages when the `github` server is authenticated. CI (`.github/workflows/maven.yml`) publishes on version tag pushes; published versions are immutable.

#### Maven Assembly Plugin (3.6.0)
```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-assembly-plugin</artifactId>
    <version>3.6.0</version>
    <configuration>
        <archive>
            <manifest>
                <mainClass>com.flow.connect.s3.S3ConnectionFactory</mainClass>
            </manifest>
        </archive>
        <descriptorRefs>
            <descriptorRef>jar-with-dependencies</descriptorRef>
        </descriptorRefs>
    </configuration>
</plugin>
```

**Usage**: `mvn assembly:single` creates `flow-connect-s3-0.0.1-jar-with-dependencies.jar` with all dependencies bundled. Rarely needed; usually just use standard `mvn package`.

### Repositories Section
```xml
<repositories>
    <repository>
        <id>github</id>
        <name>GitHub Packages (verhese)</name>
        <url>https://maven.pkg.github.com/verhese/*</url>
        <releases>
            <enabled>true</enabled>
        </releases>
        <snapshots>
            <enabled>false</enabled>
        </snapshots>
    </repository>
</repositories>
```

**What it does**: Tells Maven where to find `flow-connect-api` (published to GitHub Packages). Credentials come from the `github` server in `settings.xml`; `actions/setup-java` configures it in CI. Locally, plain `mvn install` from the sibling `api` checkout also works because Maven consults `~/.m2/repository` first.

**When modifying**: Only if you need to add a new non-public Maven repository.

## Common Tasks

### Add a New Dependency

1. **Add property** (if new library family):
   ```xml
   <jackson.version>2.15.2</jackson.version>
   ```

2. **Add to \<dependencies\>**:
   ```xml
   <dependency>
       <groupId>com.fasterxml.jackson.core</groupId>
       <artifactId>jackson-databind</artifactId>
       <version>${jackson.version}</version>
   </dependency>
   ```

3. **Verify**: Run `mvn dependency:tree` to check hierarchy.

4. **Test**: Run `mvn clean test` to catch conflicts.

### Update a Dependency Version

1. **Change the property**:
   ```xml
   <!-- FROM -->
   <junit.version>5.9.2</junit.version>
   
   <!-- TO -->
   <junit.version>5.10.0</junit.version>
   ```

2. **Test**: Run `mvn clean test`.

3. **Verify with ecosystem**: Check if same version exists in api/eongw projects for consistency.

### Add a Plugin Execution

If you need to run a plugin at a specific Maven phase:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-plugin-name</artifactId>
    <version>X.Y.Z</version>
    <executions>
        <execution>
            <id>descriptive-id</id>
            <phase>verify</phase>  <!-- Run during 'verify' phase -->
            <goals>
                <goal>goal-name</goal>
            </goals>
        </execution>
    </executions>
</plugin>
```

### Troubleshoot Build Issues

**"Could not find artifact"**: For `flow-connect-api`, run `mvn clean install` in the sibling `api` checkout (installs to `~/.m2/repository`) or authenticate to GitHub Packages via the `github` server in `settings.xml`.

**Java version mismatch**: Verify `<maven.compiler.release>25</maven.compiler.release>`.

**Test failures**: Run `mvn test -X` for detailed debug output.

**Dependency conflicts**: Run `mvn dependency:tree` and look for duplicate different versions of same GroupId:ArtifactId.

## Version Sync Checklist

Before updating a shared dependency, **verify** in other projects:

- **flow-connect-api** (0.1.1): Check if it defines the same dependency
- **flow-connect-eongw** (0.0.3): Check its pom.xml for the same library

Sync these versions across all projects:
- Maven Compiler: 3.13.0
- Maven Surefire: 3.0.0-M9
- JUnit: 5.9.2
- SLF4J: 2.0.7
- Logback: 1.5.32
- Flow Connect API: 0.1.1

## XML Formatting Rules

- **Indentation**: 4 spaces (NOT tabs)
- **Property names**: No spaces, use hyphens: `maven-compiler-release`
- **Version format**: Semantic: `major.minor.patch` (e.g., `2.0.7`)
- **Always quote property references**: `${property.name}` (not ${property name})

## Validation

After editing pom.xml, run:
```bash
mvn validate              # Check POM syntax
mvn help:describe        # Show active properties
mvn dependency:tree      # Show resolved dependency tree
```

If validation fails, it will show the line number and error clearly.
